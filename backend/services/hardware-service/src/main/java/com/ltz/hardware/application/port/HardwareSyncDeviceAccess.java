package com.ltz.hardware.application.port;

/**
 * Senkronizasyon yazma yetkisi ({@code hardware:sync:write}) ve cihaz kimliği kontrolü: cihaz principal'ı,
 * hesabın aktifliği ve cihazın o hesaba ait aktif cihaz olması doğrulanır.
 */
public interface HardwareSyncDeviceAccess {
    String PERMISSION = "hardware:sync:write";
    AuthenticatedHardwareDevice requireDevice();
}
