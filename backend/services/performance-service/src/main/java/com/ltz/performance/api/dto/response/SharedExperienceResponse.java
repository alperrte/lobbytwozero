package com.ltz.performance.api.dto.response;

import com.ltz.performance.domain.enums.GraphicsPreset;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceExperienceDiscovery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Keşifte görünen deneyim kartı (oyuncu beyanı). {@code authorId} paylaşanın hesap kimliğidir; ad ve avatar istemcide
 * User Service toplu kartından çözülür (gizli, engelli veya silinmiş hesap kart döndürmez, istemci nötr yedek gösterir).
 * Cihaz, bilgisayar profili ve katalog ürün kimlikleri ile bilgisayar adı yoktur.
 * {@code matchReasons} yalnız çağıran kendi bilgisayarını seçtiyse ve katalog kimlikleri eşleştiyse dolar;
 * değerler {@code SAME_GPU}, {@code SAME_CPU}, {@code SAME_RAM}'dir.
 */
public record SharedExperienceResponse(UUID id, UUID authorId, UUID gameId, String gameTitle, HardwareSummaryResponse hardware,
        String resolution, GraphicsPreset graphicsPreset, double avgFps, String note, Instant publishedAt,
        List<String> matchReasons, boolean mine) {
    public static SharedExperienceResponse from(PerformanceExperienceDiscovery.Row row) {
        var reasons = new ArrayList<String>(3);
        if (row.sameGpu()) reasons.add("SAME_GPU");
        if (row.sameCpu()) reasons.add("SAME_CPU");
        if (row.sameRam()) reasons.add("SAME_RAM");
        return new SharedExperienceResponse(row.id(), row.authorId(), row.gameId(), row.gameTitle(),
                new HardwareSummaryResponse(row.cpuName(), row.gpuName(), row.ramGb()), row.resolution(),
                GraphicsPreset.valueOf(row.graphicsPreset()), row.avgFps(), row.note(), row.publishedAt(),
                List.copyOf(reasons), row.mine());
    }
}
