package com.ltz.hardware.application.service;

import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealReportStatus;
import com.ltz.hardware.domain.enums.HardwareInboxOutcome;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.enums.HardwareReviewModerationAction;
import com.ltz.hardware.domain.enums.HardwareReviewReportStatus;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareProductInactiveException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.messaging.inbox.HardwareModerationInbox;
import com.ltz.hardware.infrastructure.messaging.outbox.HardwareModerationOutbox;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealPostRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yönetim servisinin moderasyon kararlarını uygular. Inbox kaydı, içerik ve rapor durumları, denetim kaydı ve
 * {@code ContentRemoved} olayı aynı işlemdedir. Hedef yoksa veya karar zaten uygulanmışsa işlem başarılı
 * sayılır. Denetim kaydında karar veren kişi bilinmediğinden yönetim servisini temsil eden sabit kimlik yazılır.
 */
@Service
@RequiredArgsConstructor
public class HardwareModerationDecisionService {
    /** {@code svc:admin-service} adından türetilen sabit denetim kimliği; bir kullanıcı hesabı değildir. */
    private static final UUID ADMIN_ACTOR = UUID.nameUUIDFromBytes(
            ("svc:" + HardwareModerationEvent.ADMIN_PRODUCER).getBytes(StandardCharsets.UTF_8));
    private static final String ADMIN_REASON = "ADMIN_DECISION";
    private static final String HIDE_REVIEW_AUDIT = "HIDE_REVIEW";
    private static final String RESTORE_REVIEW_AUDIT = "RESTORE_REVIEW";
    private static final String DISMISS_REVIEW_AUDIT = "DISMISS_REPORTS";
    private static final String HIDE_POST_AUDIT = "MODERATE_HIDE_POST";
    private static final String RESTORE_POST_AUDIT = "MODERATE_RESTORE_POST";
    private static final String DISMISS_POST_AUDIT = "MODERATE_DISMISS_REPORTS";

    private final HardwareModerationInbox inbox;
    private final HardwareReviewRepository reviews;
    private final HardwareReviewReportRepository reviewReports;
    private final HardwareDealPostRepository posts;
    private final HardwareDealReportRepository dealReports;
    private final HardwareDealJdbcRepository dealJdbc;
    private final HardwareProductRepository products;
    private final HardwareReviewWriteRepository writes;
    private final HardwareModerationOutbox outbox;
    private final HardwareReviewMapper mapper;

    /** Aynı olay kimliği ikinci kez gelirse hiçbir şey değiştirmeden DUPLICATE döner. */
    @Transactional
    public HardwareInboxOutcome apply(UUID eventId, HardwareModerationEvent.ActionTaken decision) {
        if (!inbox.register(eventId, HardwareModerationEventType.ACTION_TAKEN, HardwareModerationEvent.ADMIN_PRODUCER)) {
            return HardwareInboxOutcome.DUPLICATE;
        }
        if (decision.targetType() == HardwareModerationTargetType.HARDWARE_REVIEW) {
            reviews.findForModeration(decision.targetId()).ifPresent(review -> applyToReview(eventId, review, decision));
        } else {
            dealJdbc.lockPost(decision.targetId());
            posts.findById(decision.targetId()).ifPresent(post -> applyToPost(eventId, post, decision));
        }
        return HardwareInboxOutcome.PROCESSED;
    }

    /**
     * Gizlenen incelemenin bekleyen raporlarını sonuçlandırır ve yazara bildirim olayını yazar; çağıranın
     * işlemi içinde çalışır. Dönen değer {@code ContentRemoved} olay kimliğidir.
     */
    public UUID reviewHidden(HardwareReview review, UUID decisionId) {
        resolveReviewReports(review.getId());
        var product = products.findById(review.getProductId()).orElseThrow(HardwareNotFoundException::new);
        var event = HardwareModerationEvent.removed(decisionId, new HardwareModerationEvent.ReviewRemoved(
                HardwareModerationTargetType.HARDWARE_REVIEW, review.getId(), review.getUserId(), product.getId(),
                mapper.productSummary(product).displayName()));
        outbox.append(event);
        return event.eventId();
    }

    private void applyToReview(UUID eventId, HardwareReview review, HardwareModerationEvent.ActionTaken decision) {
        switch (decision.action()) {
            case HIDE -> {
                if (review.getStatus() == HardwareReviewStatus.VISIBLE) {
                    review.moderate(HardwareReviewModerationAction.HIDE);
                    reviewHidden(review, eventId);
                } else {
                    resolveReviewReports(review.getId());
                }
                writes.append(ADMIN_ACTOR, HIDE_REVIEW_AUDIT, review.getId(), ADMIN_REASON);
            }
            case RESTORE -> {
                if (review.getStatus() != HardwareReviewStatus.HIDDEN) return;
                // Doğrudan uçtaki kural: pasif ürünün incelemesi geri açılmaz. Bu kalıcı bir red olduğu için 422
                // döner; admin kararı yeniden denemez, FAILED yapıp nedeni gösterir. Transaction geri alındığından
                // inbox kaydı da kalmaz.
                products.findActiveForSelection(review.getProductId())
                        .orElseThrow(HardwareProductInactiveException::new);
                review.moderate(HardwareReviewModerationAction.RESTORE);
                writes.append(ADMIN_ACTOR, RESTORE_REVIEW_AUDIT, review.getId(), ADMIN_REASON);
            }
            case DISMISS -> {
                reviewReports.findAllByReviewIdAndStatusAndCreatedAtLessThanEqual(review.getId(),
                        HardwareReviewReportStatus.PENDING, decision.decidedAt()).forEach(HardwareReviewReport::dismiss);
                writes.append(ADMIN_ACTOR, DISMISS_REVIEW_AUDIT, review.getId(), ADMIN_REASON);
            }
        }
    }

    private void applyToPost(UUID eventId, HardwareDealPost post, HardwareModerationEvent.ActionTaken decision) {
        switch (decision.action()) {
            case HIDE -> {
                if (post.getStatus() == DealContentStatus.VISIBLE) {
                    post.hide();
                    outbox.append(HardwareModerationEvent.removed(eventId, new HardwareModerationEvent.DealRemoved(
                            HardwareModerationTargetType.DEAL_POST, post.getId(), post.getAuthorId(), post.getTitle())));
                }
                dealReports.findAllByPostIdAndCommentIdIsNullAndStatus(post.getId(), DealReportStatus.PENDING)
                        .forEach(HardwareDealReport::resolve);
                dealJdbc.audit(ADMIN_ACTOR, HIDE_POST_AUDIT, post.getId(), ADMIN_REASON);
            }
            case RESTORE -> {
                if (post.getStatus() != DealContentStatus.HIDDEN) return;
                post.restore();
                dealJdbc.audit(ADMIN_ACTOR, RESTORE_POST_AUDIT, post.getId(), ADMIN_REASON);
            }
            case DISMISS -> {
                dealReports.findAllByPostIdAndCommentIdIsNullAndStatusAndCreatedAtLessThanEqual(post.getId(),
                        DealReportStatus.PENDING, decision.decidedAt()).forEach(HardwareDealReport::dismiss);
                dealJdbc.audit(ADMIN_ACTOR, DISMISS_POST_AUDIT, post.getId(), ADMIN_REASON);
            }
        }
    }

    private void resolveReviewReports(UUID reviewId) {
        reviewReports.findAllByReviewIdAndStatus(reviewId, HardwareReviewReportStatus.PENDING)
                .forEach(HardwareReviewReport::resolve);
    }
}
