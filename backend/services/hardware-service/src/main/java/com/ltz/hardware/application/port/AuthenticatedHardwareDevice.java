package com.ltz.hardware.application.port;

import java.util.Objects;
import java.util.UUID;

/** Doğrulanmış cihaz kimliği (hesap + cihaz); yalnızca cihaz JWT dönüştürücüsü üretmelidir. */
public record AuthenticatedHardwareDevice(UUID userId, UUID deviceId) {
    public AuthenticatedHardwareDevice { Objects.requireNonNull(userId); Objects.requireNonNull(deviceId); }
}
