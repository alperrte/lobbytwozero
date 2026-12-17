package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.CaseColor;
import com.ltz.hardware.domain.enums.DeviceType;
import java.time.Instant;
import java.util.UUID;

/** Bilgisayar profili; {@code version} iyimser kilit içindir. */
public record HardwareProfileResponse(UUID id, String name, DeviceType deviceType, CaseColor caseColor,
                                      String source, long version, Instant createdAt, Instant updatedAt) { }
