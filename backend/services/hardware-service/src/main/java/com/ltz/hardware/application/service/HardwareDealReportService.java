package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateDealReportRequest;
import com.ltz.hardware.api.dto.response.DealReportResponse;
import com.ltz.hardware.application.mapper.HardwareDealMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.messaging.outbox.HardwareModerationOutbox;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealCommentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gönderi ve yorum raporları. Kullanıcı kendi içeriğini raporlayamaz, aynı içeriği bir kez raporlayabilir
 * (tekrar çakışma) ve yalnız görünür içerik raporlanabilir; yazma hız sınırına tabidir. Gönderi raporu aynı
 * işlemde yönetim servisine gidecek olayı da yazar; yorum raporları yazmaz.
 */
@Service
public class HardwareDealReportService {
    private final HardwareDealReportRepository reports;
    private final HardwareDealCommentRepository comments;
    private final HardwareDealPostService postService;
    private final HardwareDealJdbcRepository jdbc;
    private final HardwareDealMapper mapper;
    private final HardwareReviewWriteRepository writes;
    private final CurrentActor actor;
    private final HardwareModerationOutbox outbox;

    public HardwareDealReportService(HardwareDealReportRepository reports, HardwareDealCommentRepository comments,
            HardwareDealPostService postService, HardwareDealJdbcRepository jdbc, HardwareDealMapper mapper,
            HardwareReviewWriteRepository writes, CurrentActor actor, HardwareModerationOutbox outbox) {
        this.reports = reports;
        this.comments = comments;
        this.postService = postService;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.writes = writes;
        this.actor = actor;
        this.outbox = outbox;
    }

    /** Gönderiyi raporlar: görünür olmalı, yazar kendini raporlayamaz ve aynı kullanıcı aynı gönderiyi bir kez raporlar (tekrar çakışma). */
    @Transactional
    public DealReportResponse reportPost(UUID postId, CreateDealReportRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var post = postService.visiblePost(postId);
        if (viewer.equals(post.getAuthorId())) throw new IllegalArgumentException("Kendi gönderin raporlanamaz");
        if (reports.existsByPostIdAndReporterIdAndCommentIdIsNull(postId, viewer)) throw new HardwareConflictException();
        var report = reports.saveAndFlush(new HardwareDealReport(postId, null, viewer, request.reason(), request.details()));
        outbox.append(HardwareModerationEvent.reported(new HardwareModerationEvent.Reported(report.getId(),
                HardwareModerationTargetType.DEAL_POST, postId, post.getAuthorId(), viewer,
                report.getReason().name(), report.getDetails(), report.getCreatedAt())));
        jdbc.audit(viewer, "REPORT_POST", postId, "USER_DEAL_POST_REPORTED");
        return mapper.toResponse(report);
    }

    /** Yorumu raporlar: gönderi ve yorum görünür olmalı (aksi 404), yazar kendini raporlayamaz, tekrar rapor çakışmadır. */
    @Transactional
    public DealReportResponse reportComment(UUID postId, UUID commentId, CreateDealReportRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        postService.visiblePost(postId);
        var comment = comments.findByIdAndPostId(commentId, postId)
                .filter(c -> c.getStatus() == DealContentStatus.VISIBLE).orElseThrow(HardwareNotFoundException::new);
        if (viewer.equals(comment.getAuthorId())) throw new IllegalArgumentException("Kendi yorumun raporlanamaz");
        if (reports.existsByCommentIdAndReporterId(commentId, viewer)) throw new HardwareConflictException();
        var report = reports.saveAndFlush(new HardwareDealReport(postId, commentId, viewer, request.reason(), request.details()));
        jdbc.audit(viewer, "REPORT_COMMENT", commentId, "USER_DEAL_COMMENT_REPORTED");
        return mapper.toResponse(report);
    }
}
