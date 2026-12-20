package com.ltz.community.application.service;

import com.ltz.community.application.port.GameIdentityReferences;
import com.ltz.community.domain.exception.GameIdentityException;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository.Scope;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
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
 * <p>
 * Operasyon, Game'in koordinatör olarak başlattığı oyun kimliği birleştirme/bölme işlemidir (REASSIGN/SPLIT); Community bu
 * işlemde katılımcıdır ve {@link #PARTICIPANT} adıyla anılır. Uçlar {@code GameIdentityController} üzerinden yalnız servis
 * token'ıyla çağrılır. Hatalar {@link GameIdentityException} ile (400/404/409/503) döner.
 */
@Service
public class GameIdentityParticipantService {

	/** Bu servisin Game'in katılımcı listesindeki adı; karar yalnız bu adı içeriyorsa uygulanır. */
	public static final String PARTICIPANT = "community-service";
	/** Koordinatörle uzlaşılan sözleşme sürümü; farklı sürüm geçersiz sayılır. */
	public static final int CONTRACT_VERSION = 1;
	static final String PREPARED = "PREPARED";
	static final String REJECTED = "REJECTED";
	static final String COMMITTED = "COMMITTED";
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
		/** Sürüm, tür ve oyun kimlikleri geçerli, kaynak ile hedef farklı olmalıdır; aksi halde 400. */
		void validate() {
			if (contractVersion != CONTRACT_VERSION || kind == null || !KINDS.contains(kind) || sourceGameId == null || targetGameId == null
					|| sourceGameId.equals(targetGameId)) {
				throw new GameIdentityException(400, GameIdentityException.INVALID);
			}
		}

		/** Gövde, kayıtlı operasyonun türü ve oyun çiftiyle aynı mı? Aynı operasyon kimliğinin farklı gövdeyle yeniden kullanımını yakalar. */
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
	 * Operasyonu hazırlar: kaynak ve hedef oyuna bağlı kalıcı iş ilişkisi yoksa PREPARED, varsa REJECTED kaydeder. PREPARED
	 * kayıt, karar gelene kadar bu oyunlara yeni ilişki yazılmasını engeller ({@link GameIdentityGuard}). Aynı operasyon
	 * kimliğiyle yeniden çağrı idempotenttir ve ilk sonucu döner; gövde farklıysa 409. Kilit sırası (operasyon, sonra UUID
	 * sırasıyla iki oyun) tutarlı olduğundan eşzamanlı operasyonlar birbirini kilitlemez (deadlock); kilit bekleme süresi sınırlıdır.
	 */
	@Transactional(timeout = 4)
	public PrepareResult prepare(UUID operationId, Body body) {
		validate(operationId, body);
		operations.limitLockWait();
		operations.lockOperation(operationId);
		var existing = operations.find(operationId);
		if (existing.isPresent()) {
			return replay(existing.get(), body);
		}
		UUID first = body.sourceGameId().compareTo(body.targetGameId()) <= 0 ? body.sourceGameId() : body.targetGameId();
		UUID second = first.equals(body.sourceGameId()) ? body.targetGameId() : body.sourceGameId();
		operations.lockGameExclusive(first);
		operations.lockGameExclusive(second);
		if (operations.hasOpenOperation(body.sourceGameId(), body.targetGameId(), operationId)) {
			operations.insert(operationId, scope(body), REJECTED,
					GameIdentityException.IN_PROGRESS, null, 0, 0);
			return new PrepareResult(REJECTED, GameIdentityException.IN_PROGRESS, 0, 0);
		}
		long source = references.count(body.sourceGameId());
		long target = references.count(body.targetGameId());
		boolean clear = source == 0 && target == 0;
		operations.insert(operationId, scope(body), clear ? PREPARED : REJECTED,
				clear ? null : GameIdentityException.REFERENCES_EXIST, null, source, target);
		return new PrepareResult(clear ? PREPARED : REJECTED, clear ? null : GameIdentityException.REFERENCES_EXIST, source, target);
	}

	/** Gövdeyi kayıt katmanının kapsam kaydına (tür ve oyun çifti) çevirir. */
	private static Scope scope(Body body) {
		return new Scope(body.kind(), body.sourceGameId(), body.targetGameId());
	}

	/** Kayıtlı operasyonun hazırlama sonucunu yeniden verir; gövde farklıysa 409, kayıt karara bağlanmışsa 409 (karar çakışması). */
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
	 * Game'in kesin kararını (COMMITTED/ABORTED) uygular. Karar değeri ve sürümü geçersizse 400; kayıt yoksa yalnız ABORTED
	 * kabul edilir ve terminal kayıt bırakılır; gövde uyuşmazlığı ve çelişen karar 409'dur. Aynı karar tekrarı idempotenttir.
	 *
	 * @param decisionVersion Game'in karar sürümü (en az 1)
	 */
	@Transactional(timeout = 4)
	public FinalState finalizeOperation(UUID operationId, Body body, String decision, int decisionVersion) {
		validate(operationId, body);
		if ((!COMMITTED.equals(decision) && !ABORTED.equals(decision)) || decisionVersion < 1) {
			throw new GameIdentityException(400, GameIdentityException.INVALID);
		}
		operations.limitLockWait();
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

	/** Mevcut kaydın durumuna göre kararı uygular: PREPARED karara bağlanır, REJECTED yalnız iptale, terminal kayıt yalnız aynı karara izin verir. */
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

	/** PREPARED kaydı karara bağlar (engel kalkar); COMMITTED ise aynı transaction'da yeniden üretilebilir önbellekleri temizler. */
	private FinalState decide(Stored stored, String decision, int decisionVersion) {
		operations.decide(stored.operationId(), decision, decisionVersion);
		if (COMMITTED.equals(decision)) {
			references.invalidateDerivedData(stored.sourceGameId(), stored.targetGameId());
		}
		return new FinalState(decision);
	}

	/** Operasyonun kayıtlı durumunu ve referans sayımlarını döndürür; kayıt yoksa 404. */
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

	/** Operasyon kimliği ve gövde dolu ve geçerli olmalıdır; aksi halde 400. */
	private static void validate(UUID operationId, Body body) {
		if (operationId == null || body == null) {
			throw new GameIdentityException(400, GameIdentityException.INVALID);
		}
		body.validate();
	}
}
