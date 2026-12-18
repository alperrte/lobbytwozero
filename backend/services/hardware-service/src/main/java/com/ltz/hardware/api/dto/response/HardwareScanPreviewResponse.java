package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tarama önizlemesi; {@code persisted} her zaman false'tur, hiçbir şey kaydedilmez. */
public record HardwareScanPreviewResponse(long profileVersion, int schemaVersion, Instant capturedAt,
        int componentCount, boolean persisted, List<Component> components) {
    /** Taramadaki tek bileşen; {@code componentKey} senkronizasyonda aynı bileşeni yeniden eşleştirmek için kullanılır. */
    public record Component(UUID componentKey, ComponentCategory category, String modelName,
            String brandName, int quantity, SpecificationsResponse specifications) { }
}
