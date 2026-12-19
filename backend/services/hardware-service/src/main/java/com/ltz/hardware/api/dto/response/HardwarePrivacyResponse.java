package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.HardwarePrivacyField;
import com.ltz.hardware.domain.enums.HardwareVisibility;
import java.util.Map;
import java.util.UUID;

/** Profil gizlilik ayarı: genel görünürlük ile alan ve kategori bazlı görünürlük. */
public record HardwarePrivacyResponse(UUID profileId, long profileVersion, HardwareVisibility visibility,
        Map<HardwarePrivacyField, HardwareVisibility> fields,
        Map<ComponentCategory, HardwareVisibility> categories) { }
