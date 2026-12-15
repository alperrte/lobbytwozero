package com.ltz.lfp.application.service;

import com.ltz.lfp.application.port.GameIdentityDecisionPort;
import com.ltz.lfp.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.lfp.domain.exception.GameIdentityException;
import com.ltz.lfp.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Kurtarma: finalize mesajı ulaşmadan açık kalan operasyonların kararını Game'den sorar. Yalnız Game'in KALICI kesin
 * kararı (COMMITTED/ABORTED) uygulanır; PENDING, 404, ulaşılamama veya gövde uyuşmazlığında engel tutulur. Süre dolması
 * engeli kaldırmaz.
 */
@Component
public class GameIdentityDecisionResolver {
    private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionResolver.class);

    private final GameIdentityParticipantService participant;
    private final GameIdentityDecisionPort game;
    private final Duration grace;
    private final int batch;
    private final Clock clock = Clock.systemUTC();

    public GameIdentityDecisionResolver(GameIdentityParticipantService participant, GameIdentityDecisionPort game,
            @Value("${ltz.lfp.game-identity.resolver.grace:PT60S}") Duration grace,
            @Value("${ltz.lfp.game-identity.resolver.batch-size:20}") int batch) {
        this.participant = participant;
        this.game = game;
        this.grace = grace;
        this.batch = batch;
    }

    /** @return kesin karar uygulanan operasyon sayısı */
    public int resolveOpenOperations() {
        int resolved = 0;
        for (Stored open : participant.openOlderThan(clock.instant().minus(grace), batch)) {
            var decision = game.decision(open.operationId());
            if (decision.isPresent() && apply(open, decision.get())) resolved++;
        }
        return resolved;
    }

    /** Karar yerel kayıtla uyuşuyorsa uygular; uyuşmazsa ya da hata olursa engel kalır. */
    private boolean apply(Stored open, GameDecision decision) {
        var body = new GameIdentityParticipantService.Body(GameIdentityParticipantService.CONTRACT_VERSION,
                decision.kind(), decision.sourceGameId(), decision.targetGameId());
        if (!open.operationId().equals(decision.operationId()) || !body.matches(open)
                || !decision.participants().contains(GameIdentityParticipantService.PARTICIPANT)) {
            LOG.warn("Game kimlik kararı yerel operasyonla uyuşmuyor; engel korunuyor.");
            return false;
        }
        try {
            participant.finalizeOperation(open.operationId(), body, decision.state(), decision.decisionVersion());
            return true;
        } catch (GameIdentityException | org.springframework.dao.DataAccessException _) {
            LOG.warn("Game kimlik kararı uygulanamadı; engel korunuyor.");
            return false;
        }
    }
}
