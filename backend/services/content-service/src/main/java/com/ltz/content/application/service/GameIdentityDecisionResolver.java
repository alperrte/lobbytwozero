package com.ltz.content.application.service;

import com.ltz.content.application.port.GameIdentityDecisionPort;
import com.ltz.content.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.content.domain.exception.GameIdentityException;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * Kurtarma: finalize mesajı ulaşmadan açık kalan operasyonların kararını Game'den sorar. Yalnız Game'in KALICI kesin kararı
 * (COMMITTED/ABORTED) uygulanır; PENDING, 404, ulaşılamama veya gövde uyuşmazlığında engel tutulur. Süre dolması engeli kaldırmaz.
 */
@Component
public class GameIdentityDecisionResolver {
	private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionResolver.class);

	private final GameIdentityParticipantService participant;
	private final GameIdentityDecisionPort game;
	/** Operasyonun kararsız kalması için beklenen asgari süre; bundan yeni operasyonlara Game'in kendi finalize'ı beklenir. */
	private final Duration grace;
	/** Bir çalıştırmada en çok kaç açık operasyon sorgulanır. */
	private final int batch;
	private final Clock clock = Clock.systemUTC();

	public GameIdentityDecisionResolver(GameIdentityParticipantService participant, GameIdentityDecisionPort game,
			@Value("${ltz.content.game-identity.resolver.grace:PT60S}") Duration grace,
			@Value("${ltz.content.game-identity.resolver.batch-size:20}") int batch) {
		this.participant = participant;
		this.game = game;
		this.grace = grace;
		this.batch = batch;
	}

	/**
	 * Açık kalmış operasyonları tarar ve Game'den kesin kararı alınanları uygular. Karar alınamayan (yok, PENDING,
	 * ulaşılamıyor) operasyon olduğu gibi bırakılır; engel bir sonraki turda yeniden denenir.
	 *
	 * @return kesin karar uygulanan operasyon sayısı
	 */
	public int resolveOpenOperations() {
		int resolved = 0;
		for (Stored open : participant.openOlderThan(clock.instant().minus(grace), batch)) {
			var decision = game.decision(open.operationId());
			if (decision.isPresent() && apply(open, decision.get())) {
				resolved++;
			}
		}
		return resolved;
	}

	/**
	 * Game kararını yerel operasyona uygular. Karar, yerel kayıtla (operasyon kimliği, tür ve oyun çifti) ve bu servisin
	 * katılımcı olmasıyla eşleşmiyorsa güvenilmez sayılır ve engel korunur (fail-closed). Uygulama hatasında da engel kalır.
	 *
	 * @return karar uygulandıysa {@code true}; uyuşmazlık ya da hata varsa {@code false}
	 */
	private boolean apply(Stored open, GameDecision decision) {
		var body = new GameIdentityParticipantService.Body(GameIdentityParticipantService.CONTRACT_VERSION, decision.kind(),
				decision.sourceGameId(), decision.targetGameId());
		if (!open.operationId().equals(decision.operationId()) || !body.matches(open)
				|| !decision.participants().contains(GameIdentityParticipantService.PARTICIPANT)) {
			LOG.warn("Game kimlik kararı yerel operasyonla uyuşmuyor; engel korunuyor.");
			return false;
		}
		try {
			participant.finalizeOperation(open.operationId(), body, decision.state(), decision.decisionVersion());
			return true;
		} catch (GameIdentityException | DataAccessException _) {
			LOG.warn("Game kimlik kararı uygulanamadı; engel korunuyor.");
			return false;
		}
	}
}
