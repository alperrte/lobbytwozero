package com.ltz.performance.api.dto.response;

import java.util.List;

/**
 * Oturum örneklerinin sayfalı yanıtı.
 */
public record SamplePageResponse(List<SamplePointResponse> items, int page, int size, boolean hasNext) { }
