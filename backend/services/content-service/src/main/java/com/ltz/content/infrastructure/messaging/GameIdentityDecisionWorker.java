package com.ltz.content.infrastructure.messaging;

import com.ltz.content.application.service.GameIdentityDecisionResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Açık kalan (PREPARED) oyun kimliği operasyonları için Game kararını periyodik sorgulayan zamanlayıcı. Game kararı normalde
 * kendisi bildirir; bildirim kaybolursa operasyonun yazma engeli sonsuza kadar kalmasın diye {@link GameIdentityDecisionResolver}
 * kararı Game'den çeker. Kapatmak ({@code ltz.content.game-identity.resolver.enabled=false}) engeli kaldırmaz; yalnız bu
 * kurtarmayı durdurur.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "ltz.content.game-identity.resolver.enabled", havingValue = "true", matchIfMissing = true)
public class GameIdentityDecisionWorker {
	private static final Logger LOG = LoggerFactory.getLogger(GameIdentityDecisionWorker.class);
	private final GameIdentityDecisionResolver resolver;

	public GameIdentityDecisionWorker(GameIdentityDecisionResolver resolver) { this.resolver = resolver; }

	/**
	 * Tek kurtarma turu: önceki tur bittikten 30 sn sonra (varsayılan) çalışır; uygulama açılışından 45 sn sonra başlar ki
	 * Auth ve Game ayağa kalkmış olsun. Tur hata verirse yalnız uyarı yazılır, zamanlayıcı durmaz ve sonraki turda yeniden denenir.
	 */
	@Scheduled(fixedDelayString = "${ltz.content.game-identity.resolver.poll-interval:PT30S}",
			initialDelayString = "${ltz.content.game-identity.resolver.initial-delay:PT45S}")
	void run() {
		try {
			resolver.resolveOpenOperations();
		} catch (RuntimeException _) {
			LOG.warn("Game kimlik karar kurtarma turu tamamlanamadı; sonraki turda yeniden denenecek.");
		}
	}
}
