package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComparisonOverall;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.List;
import java.util.UUID;

/** Ölçüt bazlı içgörüler; tek bir genel kazanan, puan veya FPS alanı bilerek yoktur. Metni frontend üretir. */
public record ComparisonInsightsResponse(ComponentCategory category, List<UUID> productIds, ComparisonOverall overall,
        List<CriterionInsight> criteria) { }
