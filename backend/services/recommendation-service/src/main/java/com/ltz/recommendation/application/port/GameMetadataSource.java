package com.ltz.recommendation.application.port;

import com.ltz.recommendation.application.port.HardwareAssessmentSource.Requirement;
import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** REC-06/16: aday oyunların sistem gereksinimlerini tek toplu çağrıyla okur (yalnız herkese açık katalog verisi). */
public interface GameMetadataSource {
    /** Game GAME-15 toplu metadata ucunun tek çağrıda kabul ettiği en çok oyun sayısı. */
    int MAX_BATCH_SIZE = 100;

    Batch requirements(Actor actor, List<UUID> gameIds, String platform);

    /** REC-03: puanlanmış oyunların tür kodları (1-100 tekil kimlik, tek çağrı); görünmeyen veya yetişkin oyun haritada yoktur. */
    Map<UUID, List<String>> genres(List<UUID> gameIds);

    /**
     * Kimlik listesini {@link #MAX_BATCH_SIZE}'lık parçalara bölerek {@link #genres} çağırır; sonuçlar birleştirilir.
     * Statik olduğu için kaynak sahte/mock olsa da aynı bölme kuralı çalışır.
     */
    static Map<UUID, List<String>> genresInBatches(GameMetadataSource source, List<UUID> gameIds) {
        Map<UUID, List<String>> found = new HashMap<>();
        for (int from = 0; from < gameIds.size(); from += MAX_BATCH_SIZE) {
            found.putAll(source.genres(List.copyOf(gameIds.subList(from, Math.min(gameIds.size(), from + MAX_BATCH_SIZE)))));
        }
        return found;
    }

    /** byGame: görünür her oyun için (boş olabilir) istenen platformun gereksinimleri; unavailable: görünmeyen oyunlar. */
    record Batch(Map<UUID, List<Requirement>> byGame, Set<UUID> unavailable) {
        public Batch {
            byGame = Map.copyOf(byGame);
            unavailable = Set.copyOf(unavailable);
        }
    }
}
