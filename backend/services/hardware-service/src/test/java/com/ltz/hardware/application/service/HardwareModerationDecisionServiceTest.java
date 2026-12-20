package com.ltz.hardware.application.service;

import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealReportReason;
import com.ltz.hardware.domain.enums.DealReportStatus;
import com.ltz.hardware.domain.enums.HardwareInboxOutcome;
import com.ltz.hardware.domain.enums.HardwareModerationAction;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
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
    private final HardwareModerationDecisionService service = new HardwareModerationDecisionService(inbox, reviews,
            mock(HardwareReviewReportRepository.class), posts, dealReports, dealJdbc,
            products, writes, outbox, mock(HardwareReviewMapper.class));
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
}
