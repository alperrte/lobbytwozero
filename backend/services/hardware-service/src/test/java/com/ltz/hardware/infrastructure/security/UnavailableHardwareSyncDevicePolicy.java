package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.port.HardwareSyncDevicePolicy;
import java.util.UUID;

/** Testlerde kullanılan kapalı (hep reddeden) politika; üretim bean'i dış servis istemcisidir. */
public class UnavailableHardwareSyncDevicePolicy implements HardwareSyncDevicePolicy {
    @Override public boolean isActiveOwnedDevice(UUID userId, UUID deviceId) { return false; }
}
