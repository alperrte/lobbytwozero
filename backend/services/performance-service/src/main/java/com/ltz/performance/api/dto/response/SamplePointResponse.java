package com.ltz.performance.api.dto.response;

import java.time.Instant;

/**
 * Tek telemetri örneği: metrik, birim, yakalanma anı ve değer.
 */
public record SamplePointResponse(String metric, String unit, Instant capturedAt, double value) { }
