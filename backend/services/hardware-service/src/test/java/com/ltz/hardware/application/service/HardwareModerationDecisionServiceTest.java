package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.response.ReviewProductSummary;
import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealReportReason;
import com.ltz.hardware.domain.enums.DealReportStatus;
import com.ltz.hardware.domain.enums.HardwareInboxOutcome;
import com.ltz.hardware.domain.enums.HardwareModerationAction;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.domain.enums.HardwareReviewModerationAction;
import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import com.ltz.hardware.domain.enums.HardwareReviewReportStatus;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareProductInactiveException;
import com.ltz.hardware.infrastructure.messaging.inbox.HardwareModerationInbox;
import com.ltz.hardware.infrastructure.messaging.outbox.HardwareModerationOutbox;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealPostRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewReportRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HardwareModerationDecisionServiceTest {
    private final HardwareModerationInbox inbox = mock(HardwareModerationInbox.class);
    private final HardwareReviewRepository reviews = mock(HardwareReviewRepository.class);
    private final HardwareDealPostRepository posts = mock(HardwareDealPostRepository.class);
    private final HardwareDealReportRepository dealReports = mock(HardwareDealReportRepository.class);
    private final HardwareDealJdbcRepository dealJdbc = mock(HardwareDealJdbcRepository.class);
    private final HardwareReviewWriteRepository writes = mock(HardwareReviewWriteRepository.class);
    private final HardwareModerationOutbox outbox = mock(HardwareModerationOutbox.class);
    private final HardwareProductRepository products = mock(HardwareProductRepository.class);
    private final HardwareReviewReportRepository reviewReports = mock(HardwareReviewReportRepository.class);
    private final HardwareReviewMapper mapper = mock(HardwareReviewMapper.class);
    private final HardwareModerationDecisionService service = new HardwareModerationDecisionService(inbox, reviews,
            reviewReports, posts, dealReports, dealJdbc, products, writes, outbox, mapper);
    private final UUID eventId = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();

    private HardwareModerationEvent.ActionTaken decision(HardwareModerationTargetType type,
            HardwareModerationAction action) {
        return new HardwareModerationEvent.ActionTaken(type, target, action, Instant.now());
    }

    private void firstDelivery() {
        when(inbox.register(eventId, HardwareModerationEventType.ACTION_TAKEN, "admin-service")).thenReturn(true);
    }

    @Test
    void redeliveredDecisionsChangeNothing() {
        assertThat(service.apply(eventId,
                decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.HIDE)))
                .isEqualTo(HardwareInboxOutcome.DUPLICATE);
        verifyNoInteractions(reviews, posts, writes, outbox, dealJdbc);
    }

    @Test
    void decisionsForMissingTargetsAreAcceptedWithoutSideEffects() {
        firstDelivery();
        when(reviews.findForModeration(target)).thenReturn(Optional.<HardwareReview>empty());
        assertThat(service.apply(eventId,
                decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.HIDE)))
                .isEqualTo(HardwareInboxOutcome.PROCESSED);
        verifyNoInteractions(writes, outbox);
    }

    @Test
    void hidingADealResolvesPendingReportsAndQueuesTheRemovalNotice() {
        firstDelivery();
        var post = mock(HardwareDealPost.class);
        when(post.getId()).thenReturn(target);
        when(post.getStatus()).thenReturn(DealContentStatus.VISIBLE);
        when(post.getAuthorId()).thenReturn(UUID.randomUUID());
        when(post.getTitle()).thenReturn("Deal title");
        when(posts.findById(target)).thenReturn(Optional.of(post));
        var report = new HardwareDealReport(target, null, UUID.randomUUID(), DealReportReason.SPAM, null);
        when(dealReports.findAllByPostIdAndCommentIdIsNullAndStatus(target, DealReportStatus.PENDING))
                .thenReturn(List.of(report));
        service.apply(eventId, decision(HardwareModerationTargetType.DEAL_POST, HardwareModerationAction.HIDE));
        verify(post).hide();
        verify(outbox).append(any());
        verify(dealJdbc).audit(any(), eq("MODERATE_HIDE_POST"), eq(target), anyString());
        assertThat(report.getStatus()).isEqualTo(DealReportStatus.REVIEWED);
    }

    @Test
    void restoringADeletedDealIsIgnored() {
        firstDelivery();
        var post = mock(HardwareDealPost.class);
        when(post.getStatus()).thenReturn(DealContentStatus.DELETED);
        when(posts.findById(target)).thenReturn(Optional.of(post));
        service.apply(eventId, decision(HardwareModerationTargetType.DEAL_POST, HardwareModerationAction.RESTORE));
        verify(post, never()).restore();
        verify(dealJdbc, never()).audit(any(), anyString(), any(), anyString());
    }

    @Test
    void restoringAReviewOfAnInactiveProductIsAPermanentRejection() {
        firstDelivery();
        var review = mock(HardwareReview.class);
        var productId = UUID.randomUUID();
        when(review.getStatus()).thenReturn(HardwareReviewStatus.HIDDEN);
        when(review.getProductId()).thenReturn(productId);
        when(reviews.findForModeration(target)).thenReturn(Optional.of(review));
        when(products.findActiveForSelection(productId)).thenReturn(Optional.empty());
        // Geçici 409 yerine kalıcı ret: admin-service yeniden denemez.
        assertThatThrownBy(() -> service.apply(eventId,
                decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.RESTORE)))
                .isInstanceOf(HardwareProductInactiveException.class);
        verify(review, never()).moderate(any());
        verifyNoInteractions(writes, outbox);
    }

    private HardwareReview review(HardwareReviewStatus status) {
        var review = mock(HardwareReview.class);
        when(review.getId()).thenReturn(target);
        when(review.getStatus()).thenReturn(status);
        when(review.getProductId()).thenReturn(UUID.randomUUID());
        when(review.getUserId()).thenReturn(UUID.randomUUID());
        when(reviews.findForModeration(target)).thenReturn(Optional.of(review));
        return review;
    }

    private HardwareReviewReport pendingReviewReport() {
        return new HardwareReviewReport(UUID.randomUUID(), target, UUID.randomUUID(), HardwareReviewReportReason.SPAM,
                null, UUID.randomUUID());
    }

    /** Görünür inceleme gizlenir, bekleyen raporlar sonuçlanır ve yazar için kaldırma olayı yazılır. */
    @Test
    void hidingAVisibleReviewResolvesReportsAndQueuesTheRemovalNotice() {
        firstDelivery();
        var review = review(HardwareReviewStatus.VISIBLE);
        var productId = review.getProductId();
        var product = mock(HardwareProduct.class);
        when(product.getId()).thenReturn(productId);
        when(products.findById(productId)).thenReturn(Optional.of(product));
        when(mapper.productSummary(product)).thenReturn(new ReviewProductSummary("RTX 4070", "NVIDIA", null));
        var report = pendingReviewReport();
        when(reviewReports.findAllByReviewIdAndStatus(target, HardwareReviewReportStatus.PENDING))
                .thenReturn(List.of(report));

        assertThat(service.apply(eventId,
                decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.HIDE)))
                .isEqualTo(HardwareInboxOutcome.PROCESSED);

        verify(review).moderate(HardwareReviewModerationAction.HIDE);
        verify(outbox).append(any());
        verify(writes).append(any(), eq("HIDE_REVIEW"), eq(target), anyString());
        assertThat(report.getStatus()).isEqualTo(HardwareReviewReportStatus.RESOLVED);
    }

    /** Zaten gizli incelemede yalnız raporlar sonuçlanır; ikinci kaldırma bildirimi yazılmaz. */
    @Test
    void hidingAnAlreadyHiddenReviewOnlyResolvesReports() {
        firstDelivery();
        var review = review(HardwareReviewStatus.HIDDEN);
        var report = pendingReviewReport();
        when(reviewReports.findAllByReviewIdAndStatus(target, HardwareReviewReportStatus.PENDING))
                .thenReturn(List.of(report));

        service.apply(eventId, decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.HIDE));

        verify(review, never()).moderate(any());
        verify(outbox, never()).append(any());
        verify(writes).append(any(), eq("HIDE_REVIEW"), eq(target), anyString());
        assertThat(report.getStatus()).isEqualTo(HardwareReviewReportStatus.RESOLVED);
    }

    /** Aktif ürünün gizli incelemesi geri açılır ve denetim kaydı yazılır. */
    @Test
    void restoringAHiddenReviewOfAnActiveProductReopensIt() {
        firstDelivery();
        var review = review(HardwareReviewStatus.HIDDEN);
        when(products.findActiveForSelection(review.getProductId())).thenReturn(Optional.of(mock(HardwareProduct.class)));

        service.apply(eventId, decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.RESTORE));

        verify(review).moderate(HardwareReviewModerationAction.RESTORE);
        verify(writes).append(any(), eq("RESTORE_REVIEW"), eq(target), anyString());
    }

    /** Görünür incelemeye gelen geri yükleme kararı hiçbir şeyi değiştirmez. */
    @Test
    void restoringAVisibleReviewIsIgnored() {
        firstDelivery();
        var review = review(HardwareReviewStatus.VISIBLE);

        service.apply(eventId, decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.RESTORE));

        verify(review, never()).moderate(any());
        verifyNoInteractions(writes, products);
    }

    /** Reddetme, karar anına kadar gelmiş bekleyen raporları kapatır; inceleme yayında kalır. */
    @Test
    void dismissingReviewReportsKeepsTheReviewVisible() {
        firstDelivery();
        var review = review(HardwareReviewStatus.VISIBLE);
        var report = pendingReviewReport();
        when(reviewReports.findAllByReviewIdAndStatusAndCreatedAtLessThanEqual(eq(target),
                eq(HardwareReviewReportStatus.PENDING), any())).thenReturn(List.of(report));

        service.apply(eventId, decision(HardwareModerationTargetType.HARDWARE_REVIEW, HardwareModerationAction.DISMISS));

        verify(review, never()).moderate(any());
        verifyNoInteractions(outbox);
        verify(writes).append(any(), eq("DISMISS_REPORTS"), eq(target), anyString());
        assertThat(report.getStatus()).isEqualTo(HardwareReviewReportStatus.DISMISSED);
    }

    /** Gizli kampanya gönderisi geri açılır ve denetim kaydı yazılır. */
    @Test
    void restoringAHiddenDealReopensIt() {
        firstDelivery();
        var post = mock(HardwareDealPost.class);
        when(post.getId()).thenReturn(target);
        when(post.getStatus()).thenReturn(DealContentStatus.HIDDEN);
        when(posts.findById(target)).thenReturn(Optional.of(post));

        service.apply(eventId, decision(HardwareModerationTargetType.DEAL_POST, HardwareModerationAction.RESTORE));

        verify(post).restore();
        verify(dealJdbc).audit(any(), eq("MODERATE_RESTORE_POST"), eq(target), anyString());
    }

    /** Kampanya raporlarının reddi gönderiye dokunmaz ve bildirim üretmez. */
    @Test
    void dismissingDealReportsKeepsThePostVisible() {
        firstDelivery();
        var post = mock(HardwareDealPost.class);
        when(post.getId()).thenReturn(target);
        when(post.getStatus()).thenReturn(DealContentStatus.VISIBLE);
        when(posts.findById(target)).thenReturn(Optional.of(post));
        var report = new HardwareDealReport(target, null, UUID.randomUUID(), DealReportReason.SPAM, null);
        when(dealReports.findAllByPostIdAndCommentIdIsNullAndStatusAndCreatedAtLessThanEqual(eq(target),
                eq(DealReportStatus.PENDING), any())).thenReturn(List.of(report));

        service.apply(eventId, decision(HardwareModerationTargetType.DEAL_POST, HardwareModerationAction.DISMISS));

        verify(post, never()).hide();
        verifyNoInteractions(outbox);
        verify(dealJdbc).audit(any(), eq("MODERATE_DISMISS_REPORTS"), eq(target), anyString());
        assertThat(report.getStatus()).isEqualTo(DealReportStatus.DISMISSED);
    }
}
