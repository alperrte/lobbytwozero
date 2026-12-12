package com.ltz.performance.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

/**
 * Hazırlama, kesin karar ve durum yanıtı. Performance oyuna bağlı kayıtlarını saymaz (Hamza kararı, Alper onayı BEKLİYOR); sözleşmenin
 * gerektirdiği {@code references} alanı bu yüzden her iki oyun için sabit 0'dır. DİKKAT: Game bu 0'ı "referans yok" olarak kabul eder
 * ({@code GameIdentityParticipantClient.validPrepared} yalnız {@code count == 0} yanıtını geçerli sayar); yani Performance verisi
 * denetlenmeden taşıma onaylanır. "Denetlenmedi" ayrımı Game'de yoktur.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GameIdentityParticipantResponse(int contractVersion, UUID operationId, String participant, String state,
        List<Reference> references, String kind, UUID sourceGameId, UUID targetGameId, Integer decisionVersion) {
    public record Reference(UUID gameId, long count) { }
}
