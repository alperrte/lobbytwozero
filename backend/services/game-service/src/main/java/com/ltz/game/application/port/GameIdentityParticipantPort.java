package com.ltz.game.application.port;

import java.util.UUID;

/**
 * Game → katılımcı (Library, Review, Community, Content) iç çağrıları. Sonuçlar yalnız doğrulanmış yanıtlardan üretilir:
 * zaman aşımı, 5xx, 401/403, eksik ya da bozuk yanıt hiçbir zaman başarı sayılmaz.
 */
public interface GameIdentityParticipantPort {

    /** Çağrının değişmez gövdesi. */
    record Body(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId) { }

    /** Hazırlama sonucu. */
    enum PrepareResult { PREPARED, REJECTED, FAILED }

    /** Hazırlama çağrısı; {@code error} yalnız FAILED/REJECTED için makine okunur kod taşır. */
    record PrepareOutcome(PrepareResult result, String error) {
        public static PrepareOutcome prepared() {
            return new PrepareOutcome(PrepareResult.PREPARED, null);
        }

        public static PrepareOutcome rejected(String error) {
            return new PrepareOutcome(PrepareResult.REJECTED, error);
        }

        public static PrepareOutcome failed(String error) {
            return new PrepareOutcome(PrepareResult.FAILED, error);
        }
    }

    PrepareOutcome prepare(String participant, Body body);

    /**
     * Kesin kararı iletir ({@code decision}: COMMITTED veya ABORTED).
     *
     * @return katılımcı kararı doğrulanmış biçimde onayladıysa true
     */
    boolean finalizeDecision(String participant, Body body, String decision, int decisionVersion);
}
