package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealReportReason;
import com.ltz.hardware.domain.enums.DealReportStatus;
import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import com.ltz.hardware.domain.enums.HardwareReviewReportStatus;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HardwareModerationStateTest {
    @Test
    void reviewReportsAreClosedOnlyOnce() {
        var report = new HardwareReviewReport(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                HardwareReviewReportReason.SPAM, null, UUID.randomUUID());
        assertThat(report.getStatus()).isEqualTo(HardwareReviewReportStatus.PENDING);
        report.resolve();
        assertThat(report.getStatus()).isEqualTo(HardwareReviewReportStatus.RESOLVED);
        assertThat(report.getResolvedAt()).isNotNull();
        assertThatThrownBy(report::dismiss).isInstanceOf(HardwareConflictException.class);
    }

    @Test
    void onlyPostReportsAreMarkedAsQueuedAndClosedReportsStayClosed() {
        var postReport = new HardwareDealReport(UUID.randomUUID(), null, UUID.randomUUID(), DealReportReason.SPAM, null);
        var commentReport = new HardwareDealReport(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                DealReportReason.SPAM, null);
        assertThat(postReport.getQueuedAt()).isNotNull();
        assertThat(commentReport.getQueuedAt()).isNull();
        postReport.dismiss();
        assertThat(postReport.getStatus()).isEqualTo(DealReportStatus.DISMISSED);
        assertThatThrownBy(postReport::resolve).isInstanceOf(HardwareConflictException.class);
    }

    @Test
    void moderationHidesAndRestoresOnlyFromTheExpectedState() {
        var post = new HardwareDealPost(UUID.randomUUID(), new HardwareDealPost.Details(DealCategory.OTHER,
                "Deal title", "Deal description", null, null, null, null, null, null));
        assertThatThrownBy(post::restore).isInstanceOf(HardwareConflictException.class);
        post.hide();
        assertThat(post.getStatus()).isEqualTo(DealContentStatus.HIDDEN);
        assertThatThrownBy(post::hide).isInstanceOf(HardwareConflictException.class);
        post.restore();
        assertThat(post.getStatus()).isEqualTo(DealContentStatus.VISIBLE);
        post.delete();
        assertThatThrownBy(post::hide).isInstanceOf(HardwareConflictException.class);
    }
}
