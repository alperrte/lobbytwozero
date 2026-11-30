package com.ltz.performance.api.dto.response;

import com.ltz.performance.application.port.HardwareSnapshot;

/** Herkese görünen donanım özeti; bilinmeyen alan {@code null}. Kimlik, profil adı veya seri no içermez. */
public record HardwareSummaryResponse(String cpuName, String gpuName, Integer ramGb) {
    public static HardwareSummaryResponse from(HardwareSnapshot snapshot) {
        return new HardwareSummaryResponse(snapshot.cpuName(), snapshot.gpuName(), snapshot.ramGb());
    }
}
