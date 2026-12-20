package com.ltz.content.application.service;

import com.ltz.content.application.port.GameIdentityReferences;
import com.ltz.content.domain.exception.GameIdentityException;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository.Scope;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GAME-26 katılımcı tarafı (Game koordinatör): hazırlama + yazma engeli, kesin karar ve durum sorgusu.
 * <p>
 * Hazırlama; operasyon kilidi, ardından oyun kilitleri (UUID sırasıyla, özel) alır, referansları sayar ve sonucu aynı transaction'da
 * kalıcı yazar. Yeni referans yazan yollar aynı oyun kilidini paylaşımlı alıp {@link GameIdentityGuard} ile açık operasyona bakar;
 * böylece "sayım sonrası yeni yazım" ya sayımda görülür ya da engellenir. Kayıtlar (mezar taşı dahil) otomatik silinmez.
 *
 * <p>Fail-closed: bu serviste hata olursa ya da Game'den karar gelmezse engel kalkmaz. Hazırlanmış (PREPARED) operasyon,
 * yalnız Game'in kesin kararıyla (COMMITTED/ABORTED) kapanır; süre dolması tek başına engeli kaldırmaz.
 */
@Service
public class GameIdentityParticipantService {
	/** Bu servisin Game koordinatöründeki katılımcı adı; karar yanıtındaki katılımcı listesinde aranır. */
	public static final String PARTICIPANT = "content-service";
	/** Desteklenen operasyon sözleşmesi sürümü; farklı sürüm geçersiz sayılır. */
	public static final int CONTRACT_VERSION = 1;
	/** Hazırlama başarılı: referans yok, oyun yazma engeliyle korunuyor (kesin kararı bekliyor). */
	static final String PREPARED = "PREPARED";
	/** Hazırlama reddedildi: referans var ya da başka açık operasyon çakışıyor; engel konmaz. */
	static final String REJECTED = "REJECTED";
	/** Game kesin kararı: işlem uygulandı. */
	static final String COMMITTED = "COMMITTED";
	/** Game kesin kararı: işlem iptal edildi. */
	static final String ABORTED = "ABORTED";
	private static final Set<String> KINDS = Set.of("REASSIGN", "SPLIT");

	private final GameIdentityOperationRepository operations;
	private final GameIdentityReferences references;

	public GameIdentityParticipantService(GameIdentityOperationRepository operations, GameIdentityReferences references) {
		this.operations = operations;
		this.references = references;
	}

	/** Değişmez operasyon gövdesi. */
	public record Body(int contractVersion, String kind, UUID sourceGameId, UUID targetGameId) {
		/** Sürüm, tür ve oyun kimlikleri geçerli olmalı; kaynak ile hedef aynı oyun olamaz (400). */
		void validate() {
			if (contractVersion != CONTRACT_VERSION || kind == null || !KINDS.contains(kind) || sourceGameId == null
					|| targetGameId == null || sourceGameId.equals(targetGameId)) {
				throw new GameIdentityException(400, GameIdentityException.INVALID);
			}
		}

		/** Gövde, kayıtlı operasyonla aynı tür ve oyun çiftini taşıyor mu (aynı kimlikle farklı gövde çakışmadır). */
		boolean matches(Stored stored) {
			return kind.equals(stored.kind()) && sourceGameId.equals(stored.sourceGameId()) && targetGameId.equals(stored.targetGameId());
		}
	}

	/** Hazırlama sonucu: PREPARED (200) veya REJECTED (409; {@code rejectReason} ProblemDetail kodudur). */
	public record PrepareResult(String state, String rejectReason, long sourceReferences, long targetReferences) {
		public boolean prepared() { return PREPARED.equals(state); }
	}

	/** Kesin karar sonrası terminal durum (COMMITTED/ABORTED). */
	public record FinalState(String state) { }

	/** Durum sorgusu: gövde, durum ve kayıtlı referans toplamları. */
	public record Status(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId, String state, Integer decisionVersion,
			long sourceReferences, long targetReferences) { }

	/**
	 * Hazırlama aşaması (Game koordinatörünün ilk çağrısı): kilitleri alır, referansları sayar ve sonucu kalıcı yazar.
	 * Aynı operasyon kimliğiyle tekrar çağrı kayıtlı sonucu döndürür (idempotent). Bütün adımlar tek kısa transaction'dadır
	 * ({@code timeout = 4}); kilit beklemesi sınırlı olduğundan çakışmada süresiz asılı kalmaz.
	 *
	 * @throws GameIdentityException gövde geçersizse (400), aynı kimlik farklı gövdeyle gelirse ya da karar zaten
	 *         verilmişse (409)
	 */
	@Transactional(timeout = 4)
	public PrepareResult prepare(UUID operationId, Body body) {
		validate(operationId, body);
		operations.limitLockWait();
		// Aynı operasyon kimliğinin eşzamanlı hazırlama istekleri sıraya girer; ikinci istek kayıtlı sonucu görür.
		operations.lockOperation(operationId);
		var existing = operations.find(operationId);
		if (existing.isPresent()) {
			return replay(existing.get(), body);
		}
		// Oyun kilitleri her zaman UUID sırasıyla alınır: iki operasyon aynı iki oyunu ters sırayla kilitleyip kilitlenmesin.
		UUID first = body.sourceGameId().compareTo(body.targetGameId()) <= 0 ? body.sourceGameId() : body.targetGameId();
		UUID second = first.equals(body.sourceGameId()) ? body.targetGameId() : body.sourceGameId();
		operations.lockGameExclusive(first);
		operations.lockGameExclusive(second);
		// Aynı oyunlara dokunan başka açık operasyon varsa bu hazırlama reddedilir ve engel koymaz.
		if (operations.hasOpenOperation(body.sourceGameId(), body.targetGameId(), operationId)) {
			operations.insert(operationId, scope(body), REJECTED,
					GameIdentityException.IN_PROGRESS, null, 0, 0);
			return new PrepareResult(REJECTED, GameIdentityException.IN_PROGRESS, 0, 0);
		}
		// Sayım, özel oyun kilidi altındadır: yeni ilişki yazan yollar paylaşımlı kilitte bekler, sayımı kaçıramaz.
		long source = references.count(body.sourceGameId());
		long target = references.count(body.targetGameId());
		boolean clear = source == 0 && target == 0;
		operations.insert(operationId, scope(body), clear ? PREPARED : REJECTED,
				clear ? null : GameIdentityException.REFERENCES_EXIST, null, source, target);
		return new PrepareResult(clear ? PREPARED : REJECTED, clear ? null : GameIdentityException.REFERENCES_EXIST, source, target);
	}

	private static Scope scope(Body body) {
		return new Scope(body.kind(), body.sourceGameId(), body.targetGameId());
	}

	/**
	 * Aynı operasyon kimliğiyle gelen hazırlamaya kayıtlı sonucu döndürür. Gövde farklıysa çakışmadır (409). Kayıt zaten
	 * COMMITTED/ABORTED ise geç gelen hazırlama kararı değiştiremez.
	 */
	private static PrepareResult replay(Stored stored, Body body) {
		if (!body.matches(stored)) {
			throw new GameIdentityException(409, GameIdentityException.OPERATION_CONFLICT);
		}
		return switch (stored.state()) {
			case PREPARED -> new PrepareResult(PREPARED, null, stored.sourceReferences(), stored.targetReferences());
			case REJECTED -> new PrepareResult(REJECTED, stored.rejectReason(), stored.sourceReferences(), stored.targetReferences());
			// Geç gelen hazırlama terminal kaydı değiştiremez ve yeniden engel koyamaz.
			default -> throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
		};
	}

	/**
	 * Game'in kesin kararını (COMMITTED/ABORTED) uygular; hem Game'in finalize çağrısı hem kurtarma işçisi
	 * ({@link GameIdentityDecisionResolver}) buradan geçer. Aynı karar tekrarlanırsa etkisizdir (idempotent); çelişen karar
	 * 409'dur. COMMITTED ise yeniden üretilebilir önbellekler aynı transaction'da geçersizleşir.
	 *
	 * @throws GameIdentityException gövde ya da karar geçersizse (400), kayıtlı gövde farklıysa ya da karar çelişirse (409)
	 */
	@Transactional(timeout = 4)
	public FinalState finalizeOperation(UUID operationId, Body body, String decision, int decisionVersion) {
		validate(operationId, body);
		if ((!COMMITTED.equals(decision) && !ABORTED.equals(decision)) || decisionVersion < 1) {
			throw new GameIdentityException(400, GameIdentityException.INVALID);
		}
		operations.limitLockWait();
		// Hazırlama ile aynı operasyon kilidi: hazırlama ve karar birbirini sıraya sokar.
		operations.lockOperation(operationId);
		var existing = operations.find(operationId);
		if (existing.isEmpty()) {
			return tombstone(operationId, body, decision, decisionVersion);
		}
		Stored stored = existing.get();
		if (!body.matches(stored)) {
			throw new GameIdentityException(409, GameIdentityException.OPERATION_CONFLICT);
		}
		return transition(stored, decision, decisionVersion);
	}

	/** Hazırlama hiç ulaşmamış olabilir: iptal terminal kayıt bırakır ki gecikmiş hazırlama engel kuramasın. */
	private FinalState tombstone(UUID operationId, Body body, String decision, int decisionVersion) {
		if (!ABORTED.equals(decision)) {
			throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
		}
		operations.insert(operationId, scope(body), ABORTED, null, decisionVersion, 0, 0);
		return new FinalState(ABORTED);
	}

	/**
	 * Kayıtlı duruma göre kararı uygular: PREPARED kesin karara bağlanır; REJECTED yalnız iptali kabul eder (engel zaten
	 * yoktur); terminal kayıt yalnız aynı kararı tekrarlar.
	 */
	private FinalState transition(Stored stored, String decision, int decisionVersion) {
		if (PREPARED.equals(stored.state())) {
			return decide(stored, decision, decisionVersion);
		}
		boolean terminal = COMMITTED.equals(stored.state()) || ABORTED.equals(stored.state());
		// Reddeden katılımcıda engel yoktur; yalnız iptal kabul edilir. Terminal kayıt yalnız aynı kararı tekrarlar.
		if (terminal ? !stored.state().equals(decision) : !ABORTED.equals(decision)) {
			throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
		}
		if (terminal) {
			return new FinalState(stored.state());
		}
		operations.decide(stored.operationId(), ABORTED, decisionVersion);
		return new FinalState(ABORTED);
	}

	/** Hazırlanmış operasyonu kesin karara bağlar (engeli kaldırır); COMMITTED'da türetilmiş veriler geçersizleşir. */
	private FinalState decide(Stored stored, String decision, int decisionVersion) {
		operations.decide(stored.operationId(), decision, decisionVersion);
		if (COMMITTED.equals(decision)) {
			references.invalidateDerivedData(stored.sourceGameId(), stored.targetGameId());
		}
		return new FinalState(decision);
	}

	/** Operasyonun kayıtlı durumunu döndürür; kayıt yoksa 404. Salt okunur, kilit almaz. */
	@Transactional(readOnly = true, timeout = 4)
	public Status status(UUID operationId) {
		Objects.requireNonNull(operationId);
		Stored stored = operations.find(operationId).orElseThrow(() -> new GameIdentityException(404, GameIdentityException.NOT_FOUND));
		return new Status(stored.operationId(), stored.kind(), stored.sourceGameId(), stored.targetGameId(), stored.state(),
				stored.decisionVersion(), stored.sourceReferences(), stored.targetReferences());
	}

	/** Kurtarma işçisi için: belirli süredir kararsız duran açık operasyonlar. */
	@Transactional(readOnly = true, timeout = 4)
	public List<Stored> openOlderThan(Instant threshold, int limit) { return operations.findOpenOlderThan(threshold, limit); }

	private static void validate(UUID operationId, Body body) {
		if (operationId == null || body == null) {
			throw new GameIdentityException(400, GameIdentityException.INVALID);
		}
		body.validate();
	}
}
