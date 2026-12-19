package com.ltz.recommendation.application.port;

import com.ltz.recommendation.domain.enums.RecommendationOutcome;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Öneri çalışmalarının kimliksiz analitik ölçümünü yazan port; kullanıcı, hedef veya sinyal bilgisi
 * taşımaz.
 */
public interface RecommendationAnalytics {
    void observe(Observation observation);

    /** Yalnız sunucunun tamamladığı çalışmayı ölçer; kullanıcı/hedef/sinyal içermez. */
    record Observation(UUID runId, String algorithmVersion, Instant occurredAt,
            RecommendationOutcome outcome, int candidateCount, int resultCount, int totalScore) {
        private static final Pattern ALGORITHM_VERSION = Pattern.compile("[a-z][a-z0-9-]{0,31}");

        public Observation {
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(occurredAt, "occurredAt");
            occurredAt = occurredAt.truncatedTo(ChronoUnit.MICROS);
            Objects.requireNonNull(outcome, "outcome");
            if (algorithmVersion == null || !ALGORITHM_VERSION.matcher(algorithmVersion).matches()) {
                throw new IllegalArgumentException("Invalid algorithm version");
            }
            int maxTotalScore = resultCount * RecommendationAlgorithm.SCORE_SCALE;
            if (candidateCount < 0 || candidateCount > 500 || resultCount < 0
                    || resultCount > Math.min(50, candidateCount) || totalScore < resultCount
                    || totalScore > maxTotalScore
                    || (outcome == RecommendationOutcome.GENERATED) != (resultCount > 0)) {
                throw new IllegalArgumentException("Invalid observation counts");
            }
        }
    }
}
