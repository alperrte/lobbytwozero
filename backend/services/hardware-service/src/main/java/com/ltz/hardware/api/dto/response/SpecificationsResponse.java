package com.ltz.hardware.api.dto.response;

/** Bileşen/ürünün teknik özellikleri; bilinmeyen alanlar null'dır. */
public record SpecificationsResponse(Integer capacityGb, Integer clockMhz, Integer coreCount,
        Integer powerWatts, String memoryType, String socket, String interfaceType, String formFactor) { }
