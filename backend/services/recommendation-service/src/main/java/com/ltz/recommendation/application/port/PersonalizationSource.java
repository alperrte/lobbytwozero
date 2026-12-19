package com.ltz.recommendation.application.port;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Kişiselleştirme kaynağı portu: rıza denetimi ve filtreye uyan aday oyunlar. Filters küçük harfe
 * normalize edilen katalog kodlarını taşır.
 */
public interface PersonalizationSource {
    void requireConsent(Actor actor);
    List<Match> candidates(Actor actor, Filters filters);

    record Actor(UUID accountId, String bearer) {
        @Override public String toString() { return "Actor[credentials=REDACTED]"; }
    }
    record Filters(String genre, String platform, int size) {
        /** Filtre metinlerinin (tür/platform kodu) en çok karakter sayısı. */
        public static final int MAX_TEXT_LENGTH = 64;
        /** İstenebilecek en çok öneri sayısı. */
        public static final int MAX_SIZE = 50;

        public Filters {
            if (size < 1 || size > MAX_SIZE || isInvalidText(genre) || isInvalidText(platform)) {
                throw new IllegalArgumentException("Invalid recommendation filters");
            }
            // Katalog (Game term) ve User tercih kodları küçük harftir; "RPG" gibi bir istek büyük/küçük harf
            // yüzünden sessizce boş sonuç döndürmesin diye sınırda normalize edilir.
            genre = genre == null ? null : genre.toLowerCase(Locale.ROOT);
            platform = platform == null ? null : platform.toLowerCase(Locale.ROOT);
        }

        /** Boş, çok uzun veya kontrol karakteri içeren filtre metnini geçersiz sayar (null geçerlidir: filtre yok). */
        public static boolean isInvalidText(String value) {
            return value != null && (value.isBlank() || value.length() > MAX_TEXT_LENGTH
                    || value.chars().anyMatch(Character::isISOControl));
        }
    }
    record Match(UUID gameId, int affinity, List<String> matchedGenres) {
        public Match {
            matchedGenres = List.copyOf(matchedGenres);
            if (gameId == null || affinity < 1 || affinity > RecommendationAlgorithm.SCORE_SCALE || matchedGenres.size() > 10) {
                throw new IllegalArgumentException("Invalid catalog match");
            }
        }
    }
}
