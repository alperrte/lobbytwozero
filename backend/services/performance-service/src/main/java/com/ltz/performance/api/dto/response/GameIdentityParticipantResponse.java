package com.ltz.performance.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

/**
 * Hazırlama, kesin karar ve durum yanıtı. Performance oyuna bağlı kayıtlarını sayamaz ve saymaz (kullanıcı kararı); sözleşmenin
 * gerektirdiği {@code references} alanı bu yüzden her iki oyun için sabit 0'dır ve "referans yok" anlamına GELMEZ, "denetlenmedi"
 * anlamına gelir.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GameIdentityParticipantResponse(int contractVersion, UUID operationId, String participant, String state,
        List<Reference> references, String kind, UUID sourceGameId, UUID targetGameId, Integer decisionVersion) {
    public record Reference(UUID gameId, long count) { }
}
