package com.ltz.performance.application.service;

import com.ltz.performance.api.dto.request.ExperiencePublishRequest;
import com.ltz.performance.api.dto.request.ExperienceUpdateRequest;
import com.ltz.performance.api.dto.response.ExperiencePageResponse;
import com.ltz.performance.api.dto.response.ExperiencePreviewResponse;
import com.ltz.performance.api.dto.response.HardwareSummaryResponse;
import com.ltz.performance.api.dto.response.MyExperienceResponse;
import com.ltz.performance.api.dto.response.SharedExperienceResponse;
import com.ltz.performance.application.port.AuthorDirectory;
import com.ltz.performance.application.port.GameCatalog;
import com.ltz.performance.application.port.HardwareProfileDirectory;
import com.ltz.performance.application.port.HardwareSnapshot;
import com.ltz.performance.domain.entity.PerformanceExperience;
import com.ltz.performance.domain.enums.GraphicsPreset;
import com.ltz.performance.domain.exception.PerformanceConflictException;
import com.ltz.performance.domain.exception.PerformanceNotFoundException;
import com.ltz.performance.domain.exception.PerformanceUnprocessableException;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceAccountAccessGuard;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceExperienceDiscovery;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceExperienceRepository;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceWriteLimits;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Oyuncu deneyimi paylaşımı. Yalnız açık onayla yayımlanan kayıtlar keşfe girer; mevcut özel oturum ve raporlar
 * hiç okunmaz veya taşınmaz. Oyun (Game) ve donanım özeti (Hardware, çağıranın Bearer'ı ile sahiplik doğrulanarak)
 * veritabanı işleminin dışında alınır; donanım özeti yayın anında dondurulur. Keşifte yazar kimliği yalnız User'ın
 * izleyiciye kartını döndürdüğü yazarlar için verilir ({@link AuthorDirectory}).
 */
@Service
public class PerformanceExperienceService {
    /** Keşif filtreleri ve sayfalama; null filtre "hepsi" demektir. */
    public record DiscoveryFilter(UUID gameId, UUID hardwareProfileId, String resolution, GraphicsPreset graphicsPreset,
            boolean similarOnly, int page, int size) { }

    /** Hesap başına saklanan en çok deneyim; hesap silme fonksiyonuyla aynı turda temizlenir. */
    public static final int MAX_STORED_EXPERIENCES = 200;
    public static final int MAX_PAGE_SIZE = 50;
    /** Hesap deneyim sınırı dolduğunda dönen çakışma kodu. */
    public static final String EXPERIENCE_LIMIT_REACHED = "EXPERIENCE_LIMIT_REACHED";

    /** {@code created} yeni kayıt (201), aksi halde aynı isteğin tekrarı (200) demektir. */
    public record PublishResult(MyExperienceResponse experience, boolean created) { }

    private final PerformanceExperienceRepository experiences;
    private final PerformanceExperienceDiscovery discovery;
    private final GameCatalog games;
    private final HardwareProfileDirectory hardware;
    private final AuthorDirectory authors;
    private final PerformanceAccountAccessGuard guard;
    private final PerformanceWriteLimits limits;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public PerformanceExperienceService(PerformanceExperienceRepository experiences,
            PerformanceExperienceDiscovery discovery, GameCatalog games, HardwareProfileDirectory hardware,
            AuthorDirectory authors, PerformanceAccountAccessGuard guard, PerformanceWriteLimits limits, TransactionTemplate transaction,
            Clock clock) {
        this.experiences = experiences;
        this.discovery = discovery;
        this.games = games;
        this.hardware = hardware;
        this.authors = authors;
        this.guard = guard;
        this.limits = limits;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Yayından önce görünecek donanım özeti; hiçbir şey kaydedilmez. */
    public ExperiencePreviewResponse preview(String authorization, UUID hardwareProfileId) {
        var snapshot = ownedSnapshot(authorization, hardwareProfileId);
        return new ExperiencePreviewResponse(HardwareSummaryResponse.from(snapshot), !snapshot.isEmpty());
    }

    /**
     * İdempotent yayın: aynı (kullanıcı, clientRequestId) tekrarında mevcut kayıt döner, ikinci kayıt oluşmaz.
     * Aynı kimlikle farklı içerik 409'dur. Hesap kilidi eşzamanlı tekrarları sıraya dizer.
     */
    public PublishResult publish(UUID userId, String authorization, ExperiencePublishRequest request, String peer) {
        limits.session(userId, peer);
        if (!Boolean.TRUE.equals(request.consent())) {
            throw new PerformanceUnprocessableException(PerformanceUnprocessableException.EXPERIENCE_CONSENT_REQUIRED);
        }
        var game = games.find(request.gameId())
                .orElseThrow(() -> new PerformanceUnprocessableException(PerformanceUnprocessableException.GAME_NOT_FOUND));
        var snapshot = ownedSnapshot(authorization, request.hardwareProfileId());
        if (snapshot.isEmpty()) {
            throw new PerformanceUnprocessableException(PerformanceUnprocessableException.HARDWARE_SUMMARY_EMPTY);
        }
        var values = request.toValues();
        try {
            return transaction.execute(_ -> {
                guard.requireActive(userId);
                var existing = experiences.findByUserIdAndClientRequestId(userId, request.clientRequestId()).orElse(null);
                if (existing != null) return replay(existing, request, values);
                if (experiences.countByUserId(userId) >= MAX_STORED_EXPERIENCES) {
                    throw new PerformanceConflictException(EXPERIENCE_LIMIT_REACHED);
                }
                var saved = experiences.saveAndFlush(PerformanceExperience.publish(
                        new PerformanceExperience.Origin(userId, request.clientRequestId(), game.gameId(), game.title(),
                                request.hardwareProfileId()),
                        snapshot, values, clock.instant()));
                return new PublishResult(MyExperienceResponse.from(saved), true);
            });
        } catch (DataIntegrityViolationException _) {
            // Kilit dışı çok nadir yarış: aynı istek kimliği az önce yazıldı; sonucu tekrar olarak döndür.
            return transaction.execute(_ -> {
                var existing = experiences.findByUserIdAndClientRequestId(userId, request.clientRequestId())
                        .orElseThrow(() -> new PerformanceConflictException(
                                PerformanceConflictException.IDEMPOTENCY_KEY_REUSED));
                return replay(existing, request, values);
            });
        }
    }

    @Transactional(readOnly = true)
    public List<MyExperienceResponse> mine(UUID userId) {
        guard.requireActive(userId);
        return experiences.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(MyExperienceResponse::from).toList();
    }

    /** Yayın durumunu değiştirmeden ölçüm değerlerini ve notu günceller; donanım özeti dondurulmuştur. */
    public MyExperienceResponse update(UUID userId, UUID id, ExperienceUpdateRequest request, String peer) {
        limits.session(userId, peer);
        var values = request.toValues();
        return transaction.execute(_ -> {
            guard.requireActive(userId);
            var experience = experiences.findByIdAndUserId(id, userId).orElseThrow(PerformanceNotFoundException::new);
            if (experience.replace(values, clock.instant())) experience = experiences.saveAndFlush(experience);
            return MyExperienceResponse.from(experience);
        });
    }

    /** Yayından kaldırır; kayıt sahibinde kalır, keşiften hemen çıkar. Tekrar çağrı idempotenttir. */
    public MyExperienceResponse unpublish(UUID userId, UUID id, String peer) {
        limits.session(userId, peer);
        return transaction.execute(_ -> {
            guard.requireActive(userId);
            var experience = experiences.findByIdAndUserId(id, userId).orElseThrow(PerformanceNotFoundException::new);
            if (experience.unpublish(clock.instant())) experience = experiences.saveAndFlush(experience);
            return MyExperienceResponse.from(experience);
        });
    }

    /** Yeni açık onayla tekrar yayımlar; donanım özeti ilk yayındaki haliyle kalır. */
    public MyExperienceResponse republish(UUID userId, UUID id, boolean consent, String peer) {
        limits.session(userId, peer);
        if (!consent) {
            throw new PerformanceUnprocessableException(PerformanceUnprocessableException.EXPERIENCE_CONSENT_REQUIRED);
        }
        return transaction.execute(_ -> {
            guard.requireActive(userId);
            var experience = experiences.findByIdAndUserId(id, userId).orElseThrow(PerformanceNotFoundException::new);
            if (experience.republish(clock.instant())) experience = experiences.saveAndFlush(experience);
            return MyExperienceResponse.from(experience);
        });
    }

    public void delete(UUID userId, UUID id, String peer) {
        limits.session(userId, peer);
        transaction.executeWithoutResult(_ -> {
            guard.requireActive(userId);
            if (experiences.deleteOwned(id, userId) == 0) throw new PerformanceNotFoundException();
        });
    }

    /**
     * Bir oyunun yayımlanmış deneyimleri. {@code hardwareProfileId} verilirse çağıranın kendi bilgisayarına
     * benzerler öne alınır (katalog CPU/GPU kimliği, RAM miktarı); verilmezse benzerlik hesaplanmaz. Başkasının
     * deneyiminde {@code authorId}, User kartı izleyiciye dönmüyorsa (engel, yasak, silinme) ya da User'a
     * ulaşılamıyorsa {@code null} olur; karar DB işleminin dışında, sayfa başına tek toplu istekle alınır.
     */
    public ExperiencePageResponse discover(UUID userId, String authorization, DiscoveryFilter filter) {
        int page = filter.page();
        int size = filter.size();
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Invalid page");
        if (filter.similarOnly() && filter.hardwareProfileId() == null) {
            throw new IllegalArgumentException("similarOnly needs a computer");
        }
        var own = filter.hardwareProfileId() == null ? null : ownedSnapshot(authorization, filter.hardwareProfileId());
        var query = new PerformanceExperienceDiscovery.Query(filter.gameId(), filter.resolution(),
                filter.graphicsPreset() == null ? null : filter.graphicsPreset().name(), filter.similarOnly(), page, size);
        var result = transaction.execute(_ -> {
            guard.requireActive(userId);
            return discovery.find(userId, query, own);
        });
        long seen = (long) page * size + result.items().size();
        var others = result.items().stream().filter(row -> !row.mine())
                .map(PerformanceExperienceDiscovery.Row::authorId).toList();
        var visible = authors.visibleAuthors(authorization, others);
        var cards = result.items().stream().map(row -> SharedExperienceResponse.from(row, visible)).toList();
        return new ExperiencePageResponse(cards, page, size, seen < result.total(), result.total());
    }

    private HardwareSnapshot ownedSnapshot(String authorization, UUID hardwareProfileId) {
        return hardware.ownedSnapshot(authorization, hardwareProfileId).orElseThrow(() ->
                new PerformanceUnprocessableException(PerformanceUnprocessableException.HARDWARE_PROFILE_NOT_FOUND));
    }

    private static PublishResult replay(PerformanceExperience existing, ExperiencePublishRequest request,
            PerformanceExperience.Values values) {
        boolean same = existing.getGameId().equals(request.gameId())
                && existing.getHardwareProfileId().equals(request.hardwareProfileId())
                && existing.values().equals(values);
        if (!same) throw new PerformanceConflictException(PerformanceConflictException.IDEMPOTENCY_KEY_REUSED);
        return new PublishResult(MyExperienceResponse.from(existing), false);
    }
}
