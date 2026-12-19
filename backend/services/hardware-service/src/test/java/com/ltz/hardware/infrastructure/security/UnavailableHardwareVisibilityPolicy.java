package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.port.HardwareVisibilityPolicy;
import java.util.UUID;

/** Testlerde kullanılan kapalı (hep reddeden) politika; üretim bean'i dış servis istemcisidir. */
public class UnavailableHardwareVisibilityPolicy implements HardwareVisibilityPolicy {
    @Override
    public Decision evaluate(UUID viewerId, UUID ownerId) {
        return new Decision(false, false);
    }
}
