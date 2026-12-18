package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.DeviceType;
import java.util.Map;
import java.util.UUID;

/** Karşılaştırmada profil özeti: kategori sayıları ile bilinen RAM/depolama kapasitesi (bilinmeyen adetler ayrı). */
public record HardwareProfileComparisonItem(UUID profileId, DeviceType deviceType,
        Map<ComponentCategory, ComponentCountResponse> categories, Capacity ram, Capacity storage) {
    /** Bilinen toplam kapasite (GB) ile kapasitesi bilinmeyen birim sayısı; bilinmeyenler toplama katılmaz. */
    public record Capacity(long knownCapacityGb, long unitsWithoutCapacity) { }
}
