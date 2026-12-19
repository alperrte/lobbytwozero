package com.ltz.hardware.application.port;

import com.ltz.hardware.api.dto.response.HardwarePerformanceSummaryResponse;
import java.util.UUID;

/**
 * Performance servisinden profilin oturum özetini okur. Bozuk veya ulaşılamayan yanıt asla
 * boş özet gibi gösterilmez.
 */
public interface PerformanceSummaryReader {
    HardwarePerformanceSummaryResponse read(UUID accountId, UUID hardwareProfileId);
}
