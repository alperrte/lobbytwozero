package com.ltz.community.infrastructure.messaging;

import com.ltz.community.application.service.GameIdentityDecisionResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Açık kalan kimlik operasyonları için Game kararını periyodik sorgular. Kapatmak engeli kaldırmaz; yalnız kurtarmayı durdurur. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "ltz.community.game-identity.resolver.enabled", havingValue = "true", matchIfMissing = true)
public class GameIdentityDecisionWorker {
	private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionWorker.class);
	private final GameIdentityDecisionResolver resolver;

	public GameIdentityDecisionWorker(GameIdentityDecisionResolver resolver) { this.resolver = resolver; }

	/** Bir kurtarma turu; hata ya da ulaşılamama tur sonunda loglanır, zamanlayıcıyı durdurmaz. */
	@Scheduled(fixedDelayString = "${ltz.community.game-identity.resolver.poll-interval:PT30S}",
			initialDelayString = "${ltz.community.game-identity.resolver.initial-delay:PT45S}")
	void run() {
		try {
			resolver.resolveOpenOperations();
		} catch (RuntimeException _) {
			LOG.warn("Game kimlik karar kurtarma turu tamamlanamadı; sonraki turda yeniden denenecek.");
		}
	}
}
