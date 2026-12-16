package com.ltz.lfp.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Game'in kalıcı kesin kararını sorgular. PENDING, 404, ulaşılamama veya bozuk yanıt "karar yok" (boş) demektir; engel
 * kalkmaz.
 */
public interface GameIdentityDecisionPort {
    Optional<GameDecision> decision(UUID operationId);

    /** Yalnız COMMITTED/ABORTED taşıyan, doğrulanmış karar. */
    record GameDecision(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId, List<String> participants,
            String state, int decisionVersion) { }
}
