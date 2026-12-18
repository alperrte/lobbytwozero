package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DeviceType;
import java.util.List;
import java.util.UUID;

/** Toplu profil okumasının sonucu: her profil için sürüm, cihaz türü ve istenen bileşen sayfası. */
public record HardwareBatchResponse(List<Profile> profiles) {
    /** Tek profilin sürümü, cihaz türü ve istenen bileşen sayfası. */
    public record Profile(UUID profileId, long profileVersion, DeviceType deviceType,
            List<HardwareComponentResponse> components, Page page) { }
    /** Profilin bileşen sayfası; {@code nextPage} yalnız sonraki sayfa varsa doludur. */
    public record Page(int number, int size, long totalElements, long totalPages,
            boolean hasNext, Integer nextPage) { }
}
