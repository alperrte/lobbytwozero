package com.ltz.performance.api.dto.response;

import com.ltz.performance.domain.enums.GraphicsPreset;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceExperienceDiscovery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Keşifte görünen deneyim kartı (oyuncu beyanı). {@code authorId} paylaşanın hesap kimliğidir; ad ve avatar istemcide
 * User Service toplu kartından çözülür. User'ın izleyiciye kart döndürmediği yazarda (olmayan, yasaklı, devre dışı,
 * engelli) ve User'a ulaşılamadığında {@code authorId} {@code null} döner; istemci nötr yedek gösterir.
 * Cihaz, bilgisayar profili ve katalog ürün kimlikleri ile bilgisayar adı yoktur.
 * {@code matchReasons} yalnız çağıran kendi bilgisayarını seçtiyse ve katalog kimlikleri eşleştiyse dolar;
 * değerler {@code SAME_GPU}, {@code SAME_CPU}, {@code SAME_RAM}'dir.
 */
public record SharedExperienceResponse(UUID id, UUID authorId, UUID gameId, String gameTitle, HardwareSummaryResponse hardware,
        String resolution, GraphicsPreset graphicsPreset, double avgFps, String note, Instant publishedAt,
        List<String> matchReasons, boolean mine) {
    /** Kendi deneyiminde kimlik her zaman verilir; başkasınınki yalnız {@code visibleAuthors} içindeyse. */
    public static SharedExperienceResponse from(PerformanceExperienceDiscovery.Row row, Set<UUID> visibleAuthors) {
        var reasons = new ArrayList<String>(3);
        if (row.sameGpu()) reasons.add("SAME_GPU");
        if (row.sameCpu()) reasons.add("SAME_CPU");
        if (row.sameRam()) reasons.add("SAME_RAM");
        UUID authorId = row.mine() || visibleAuthors.contains(row.authorId()) ? row.authorId() : null;
        return new SharedExperienceResponse(row.id(), authorId, row.gameId(), row.gameTitle(),
                new HardwareSummaryResponse(row.cpuName(), row.gpuName(), row.ramGb()), row.resolution(),
                GraphicsPreset.valueOf(row.graphicsPreset()), row.avgFps(), row.note(), row.publishedAt(),
                List.copyOf(reasons), row.mine());
    }
}
