package com.ltz.community.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import com.ltz.community.domain.enums.ReportStatus;
import com.ltz.community.domain.enums.ReportTarget;

/** Moderasyon kuyruğu filtresi. Varsayılan: açık (OPEN) raporlar, tüm içerik türleri, ilk sayfa, 20 kayıt. */
public record AdminReportQueueRequest(
		ReportStatus status,
		ReportTarget targetType,
		@Min(0) @Max(1000) Integer page,
		@Min(1) @Max(50) Integer size) {
}
