package com.ltz.hardware.application.mapper;

import com.ltz.hardware.domain.entity.HardwareReviewReport;
import com.ltz.hardware.domain.enums.HardwareReviewReportReason;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class HardwareReviewReportMapperTest {
    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {"SENT,SENT,NOT_VERIFIED", "PENDING,PENDING,NOT_DELIVERED",
        "FAILED,FAILED,NOT_VERIFIED", "UNROUTED,UNROUTED,NOT_DELIVERED", "null,NOT_AVAILABLE,NOT_VERIFIED"})
    void deliveryStatusKeepsItsOriginalMeaning(String stored, String outbox, String delivery) {
        var report = new HardwareReviewReport(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                HardwareReviewReportReason.SPAM, null, UUID.randomUUID());
        var response = HardwareReviewReportMapper.toResponse(report, stored);
        assertThat(response.outboxStatus()).isEqualTo(outbox);
        assertThat(response.deliveryStatus()).isEqualTo(delivery);
    }
}
