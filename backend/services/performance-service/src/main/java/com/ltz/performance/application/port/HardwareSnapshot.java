package com.ltz.performance.application.port;

import java.util.UUID;

/**
 * Hardware HW-17 yanıtından çıkarılan, herkese açılabilecek donanım özeti. Profil adı, seri numarası ve diğer
 * bileşenler taşınmaz. Alanlar bilinmiyorsa {@code null} kalır (uydurulmaz).
 */
public record HardwareSnapshot(UUID cpuProductId, String cpuName, UUID gpuProductId, String gpuName, Integer ramGb) {
    public boolean isEmpty() { return cpuName == null && gpuName == null && ramGb == null; }
}
