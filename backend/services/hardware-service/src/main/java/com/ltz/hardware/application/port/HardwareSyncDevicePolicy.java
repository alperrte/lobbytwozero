package com.ltz.hardware.application.port;

import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import java.util.UUID;
import org.slf4j.LoggerFactory;

/**
 * Cihazın hesaba ait ve aktif olduğuna Performance servisi karar verir. Karar önbelleğe alınmaz; her izin
 * verme ve uygulama isteğinde taze sorulur.
 */
public interface HardwareSyncDevicePolicy {
    /** Performance servisine hesaba bağlı servis token'ı ile sorar. */
    boolean isActiveOwnedDevice(UUID userId, UUID deviceId);

    /** Sağlayıcı hatası cihazı reddeder; cihazın varlığı sızmasın diye yanıt 404 kalır. */
    static void requireActiveOwnedDevice(HardwareSyncDevicePolicy policy, UUID userId, UUID deviceId) {
        boolean allowed;
        try {
            allowed = policy.isActiveOwnedDevice(userId, deviceId);
        } catch (RuntimeException exception) {
            LoggerFactory.getLogger(HardwareSyncDevicePolicy.class)
                    .warn("Cihaz doğrulaması alınamadı, cihaz reddedildi: {}", exception.getClass().getSimpleName());
            allowed = false;
        }
        if (!allowed) throw new HardwareNotFoundException();
    }
}
