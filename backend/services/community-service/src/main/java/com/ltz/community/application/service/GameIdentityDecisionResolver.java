package com.ltz.community.application.service;

import com.ltz.community.application.port.GameIdentityDecisionPort;
import com.ltz.community.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.community.domain.exception.GameIdentityException;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
import java.time.Clock;
import java.time.Duration;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
	private final Duration grace;
	private final int batch;
	private final Clock clock = Clock.systemUTC();

	public GameIdentityDecisionResolver(GameIdentityParticipantService participant, GameIdentityDecisionPort game,
			@Value("${ltz.community.game-identity.resolver.grace:PT60S}") Duration grace,
			@Value("${ltz.community.game-identity.resolver.batch-size:20}") int batch) {
		this.participant = participant;
		this.game = game;
		this.grace = grace;
		this.batch = batch;
	}

	/**
	 * Bekleme süresinden ({@code grace}) uzun süredir PREPARED kalan en çok {@code batch} operasyon için Game'e karar sorar
	 * ve kesin karar varsa uygular. Karar yoksa ya da yerel kayıtla uyuşmuyorsa operasyon açık kalır.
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
	 * Game'in kararını yerel operasyona uygular. Operasyon kimliği, gövde ve katılımcı listesi (bu servis listede olmalı)
	 * tutmuyorsa ya da uygulama hata verirse karar kullanılmaz ve engel korunur.
	 *
	 * @return karar uygulandıysa true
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
