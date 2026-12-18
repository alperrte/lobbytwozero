package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComparisonInsightStatus;
import com.ltz.hardware.domain.enums.ComparisonPreference;
import java.util.List;
import java.util.UUID;

/**
 * Tek ölçüt sonucu. {@code leaderProductIds} yalnız status LEADER iken doludur; {@code missingProductIds}
 * güvenilir değeri olmayan ürünlerdir. {@code unit} birimsiz ölçütlerde null'dır.
 */
public record CriterionInsight(String criterion, String unit, ComparisonPreference preference,
        ComparisonInsightStatus status, List<UUID> leaderProductIds, List<UUID> missingProductIds,
        List<ProductValue> values) { }
