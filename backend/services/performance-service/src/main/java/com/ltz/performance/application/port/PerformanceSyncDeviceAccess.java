package com.ltz.performance.application.port;

/**
 * Cihaz token'ıyla gelen senkronizasyon çağrısının kimliğini ve yetkisini uygulama katmanına soyutlar. Cihaz token'ı yalnız
 * senkronizasyon yazma izni taşır; kullanıcı uçlarında geçmez.
 */
public interface PerformanceSyncDeviceAccess {
    String PERMISSION = "performance:sync:write";
    String AUDIENCE = "performance-service";

    AuthenticatedPerformanceDevice requireDevice();
}
