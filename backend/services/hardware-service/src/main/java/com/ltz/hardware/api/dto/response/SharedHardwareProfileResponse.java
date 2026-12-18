package com.ltz.hardware.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ltz.hardware.domain.enums.DeviceType;
import java.util.List;
import java.util.UUID;

/** Başkasına gösterilen profil görünümü; gizli alanlar ve kategoriler JSON'dan çıkarılır (NON_NULL). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SharedHardwareProfileResponse(UUID profileId, String name, DeviceType deviceType,
        List<SharedHardwareComponentResponse> components, Page page) {
    /** Paylaşılan bileşen sayfasının konumu ve toplamları. */
    public record Page(int number, int size, long totalElements, int totalPages) { }
}
