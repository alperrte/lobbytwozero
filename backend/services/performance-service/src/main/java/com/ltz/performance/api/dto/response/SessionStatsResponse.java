package com.ltz.performance.api.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * Bir oturumun metrik bazında istatistikleri (örnek sayısı ve metrik özetleri).
 */
public record SessionStatsResponse(UUID sessionId, long sampleCount, List<MetricStatsResponse> metrics) { }
