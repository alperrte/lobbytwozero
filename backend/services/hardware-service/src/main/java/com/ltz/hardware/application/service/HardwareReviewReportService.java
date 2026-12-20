package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateHardwareReviewReportRequest;
import com.ltz.hardware.api.dto.response.HardwareReviewReportResponse;
import com.ltz.hardware.application.mapper.HardwareReviewReportMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.messaging.outbox.HardwareModerationOutbox;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yorum raporu oluşturma ve raporlayanın kendi raporunu okuması. Yorum kilitlenir; kullanıcı kendi yorumunu
 * raporlayamaz, yorum VISIBLE olmalı ve rapor eden kişi yazar kitlesi kararına göre görebilmelidir (aksi 404).
 * Aynı yorum bir kullanıcı tarafından bir kez raporlanır. Rapor, denetim kaydı ve outbox olayı aynı işlemde yazılır.
 */
@Service
public class HardwareReviewReportService {
    private final HardwareReviewRepository reviews;
    private final HardwareProductRepository products;
    private final HardwareReviewReportRepository reports;
    private final CurrentActor actor;
    private final HardwareReviewService reviewService;
    private final HardwareReviewWriteRepository writes;
    private final HardwareModerationOutbox outbox;

    public HardwareReviewReportService(HardwareReviewRepository reviews, HardwareProductRepository products,
            HardwareReviewReportRepository reports, CurrentActor actor, HardwareReviewService reviewService,
            HardwareReviewWriteRepository writes, HardwareModerationOutbox outbox) {
        this.reviews = reviews;
        this.products = products;
        this.reports = reports;
        this.actor = actor;
        this.reviewService = reviewService;
        this.writes = writes;
        this.outbox = outbox;
    }

    /**
     * Yorumu raporlar. Rapor kimliği önceden üretilir; böylece outbox olayı rapor satırı yazılmadan o kimliğe başvurabilir
     * ve ikisi aynı işlemde kesinleşir. Aynı kullanıcının aynı yorumu ikinci kez raporlaması çakışmadır.
     */
    @Transactional
    public HardwareReviewReportResponse create(UUID reviewId, CreateHardwareReviewReportRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var review = reviews.findForUpdate(reviewId).orElseThrow(HardwareNotFoundException::new);
        if (viewer.equals(review.getUserId())) throw new IllegalArgumentException("Kendi yorumunuzu raporlayamazsınız");
        if (review.getStatus() != HardwareReviewStatus.VISIBLE
                || !reviewService.decision(viewer, Set.of(review.getUserId())).permits(viewer, review.getUserId())) {
            throw new HardwareNotFoundException();
        }
        products.findActiveForSelection(review.getProductId()).orElseThrow(HardwareNotFoundException::new);
        if (reports.existsByReviewIdAndReporterId(reviewId, viewer)) throw new HardwareConflictException();
        var reportId = UUID.randomUUID();
        var report = new HardwareReviewReport(reportId, reviewId, viewer, request.reason(), request.details(),
                HardwareModerationEvent.reportedEventId(reportId));
        // Olay, rapor satırındaki bağlantıdan (FK) önce yazılmalıdır.
        outbox.append(HardwareModerationEvent.reported(new HardwareModerationEvent.Reported(reportId,
                HardwareModerationTargetType.HARDWARE_REVIEW, reviewId, review.getUserId(), viewer,
                report.getReason().name(), report.getDetails(), report.getCreatedAt())));
        report = reports.saveAndFlush(report);
        writes.append(viewer, "REPORT_REVIEW", reviewId, "USER_CONTENT_REPORTED");
        return HardwareReviewReportMapper.toResponse(report, HardwareReviewReportMapper.PENDING);
    }

    /** Raporu yalnız raporlayan okur (başkasının raporu 404); teslim durumu outbox'tan türetilir. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareReviewReportResponse get(UUID id) {
        var report = reports.findByIdAndReporterId(id, actor.requireUserId()).orElseThrow(HardwareNotFoundException::new);
        var ids = report.getOutboxEventId() == null ? List.<UUID>of() : List.of(report.getOutboxEventId());
        return HardwareReviewReportMapper.fromStatuses(report, outbox.statuses(ids));
    }
}
