package com.ltz.performance.api.dto.response;

import java.util.List;

/**
 * Yayımlanmış deneyimlerin sayfalı keşif yanıtı.
 */
public record ExperiencePageResponse(List<SharedExperienceResponse> items, int page, int size, boolean hasNext,
        long totalElements) { }
