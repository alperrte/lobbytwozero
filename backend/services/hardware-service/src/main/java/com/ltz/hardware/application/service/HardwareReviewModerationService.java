package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.ModerateHardwareReviewRequest;
import com.ltz.hardware.api.dto.response.HardwareReviewModerationDetailResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewModerationResponse;
import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.application.mapper.HardwareReviewReportMapper;
import com.ltz.hardware.application.port.HardwareReviewModerationAccess;
import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.enums.HardwareReviewModerationAction;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.messaging.outbox.HardwareModerationOutbox;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moderatörün yorum raporlarını incelemesi ve HIDE/RESTORE uygulaması. Moderatör yetkisi zorunludur ve yazma
 * hız sınırı 60/dk'dır (kullanıcılara 20/dk). RESTORE için ürün hâlâ aktif olmalıdır. Denetim kaydı ve
 * outbox olayları aynı işlemde yazılır; olaylar henüz teslim edilmediği için yanıt {@code NOT_DELIVERED} döner.
 */
@Service
public class HardwareReviewModerationService {
    /** Moderatör gerekçesinin denetim kaydına yazılan en büyük uzunluğu (karakter). */
    private static final int REASON_MAX_LENGTH = 500;

    private final HardwareReviewRepository reviews;
    private final HardwareReviewReportRepository reports;
    private final HardwareReviewModerationAccess access;
    private final HardwareReviewWriteRepository writes;
    private final HardwareModerationOutbox outbox;
    private final HardwareReviewMapper mapper;
    private final HardwareProductRepository products;
    private final HardwareModerationDecisionService decisions;

    public HardwareReviewModerationService(HardwareReviewRepository reviews, HardwareReviewReportRepository reports,
            HardwareReviewModerationAccess access, HardwareReviewWriteRepository writes,
            HardwareModerationOutbox outbox, HardwareReviewMapper mapper, HardwareProductRepository products,
            HardwareModerationDecisionService decisions) {
        this.reviews = reviews;
        this.reports = reports;
        this.access = access;
        this.writes = writes;
        this.outbox = outbox;
        this.mapper = mapper;
        this.products = products;
        this.decisions = decisions;
    }

    /** Yorumu, ürününü ve raporlarını (teslim durumlarıyla) tek anlık görüntüde döner; yalnız moderatör erişir. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareReviewModerationDetailResponse detail(UUID reviewId, int page, int size) {
        var viewer = access.requireModeratorId();
        var review = reviews.findById(reviewId).orElseThrow(HardwareNotFoundException::new);
        var rows = reports.findAllByReviewId(reviewId, PageRequest.of(page, size, Sort.by("createdAt", "id")));
        var statuses = outbox.statuses(rows.stream().map(r -> r.getOutboxEventId()).filter(Objects::nonNull).toList());
        var product = products.findById(review.getProductId()).map(mapper::productSummary).orElse(null);
        return new HardwareReviewModerationDetailResponse(mapper.toModerationResponse(review, viewer, product),
                rows.stream().map(r -> HardwareReviewReportMapper.toModerationReport(r, statuses)).toList(),
                page, size, rows.getTotalElements(), rows.getTotalPages());
    }

    /**
     * HIDE/RESTORE uygular. Sıra: moderatör ve 60/dk sınırı, yorumu kilitle, sürümü doğrula, RESTORE'da ürün aktif olmalı,
     * durumu değiştir, denetim kaydı ve outbox olayları. Hepsi tek işlemdedir. Karar yönetim servisine
     * bildirilir; HIDE ayrıca raporları sonuçlandırır ve yazara kaldırma bildirimi üretir. Yanıttaki
     * {@code noticeEventId} HIDE'da kaldırma, RESTORE'da karar olayının kimliğidir.
     */
    @Transactional
    public HardwareReviewModerationResponse apply(UUID reviewId, ModerateHardwareReviewRequest request, String peer) {
        var moderator = access.requireModeratorId();
        writes.limit(moderator, peer, true);
        var review = reviews.findForUpdate(reviewId).orElseThrow(HardwareNotFoundException::new);
        review.requireVersion(request.reviewVersion());
        var reason = CatalogText.clean(request.reason(), REASON_MAX_LENGTH);
        if (request.action() == HardwareReviewModerationAction.RESTORE) {
            products.findActiveForSelection(review.getProductId()).orElseThrow(HardwareNotFoundException::new);
        }
        review.moderate(request.action());
        reviews.flush();
        var auditId = writes.append(moderator, request.action().name() + "_REVIEW", reviewId, reason);
        var applied = HardwareModerationEvent.decisionApplied(auditId, new HardwareModerationEvent.DecisionApplied(
                HardwareModerationTargetType.HARDWARE_REVIEW, reviewId, request.action(), Instant.now()));
        outbox.append(applied);
        var noticeEventId = request.action() == HardwareReviewModerationAction.HIDE
                ? decisions.reviewHidden(review, auditId) : applied.eventId();
        return new HardwareReviewModerationResponse(mapper.toModerationResponse(review, moderator), noticeEventId,
                HardwareReviewReportMapper.NOT_DELIVERED);
    }
}
