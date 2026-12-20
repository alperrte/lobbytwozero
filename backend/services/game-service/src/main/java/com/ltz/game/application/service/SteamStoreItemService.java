package com.ltz.game.application.service;

import com.ltz.game.application.port.GameProvider;
import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.enums.MetadataDataState;
import com.ltz.game.domain.enums.OverridableField;
import com.ltz.game.domain.exception.ProviderException;
import com.ltz.game.infrastructure.persistence.repository.GameExternalReferenceRepository;
import com.ltz.game.infrastructure.persistence.repository.GameFieldOverrideRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tüm ana oyunlar için Steam'in toplu mağaza verisini (100 oyun/istek, resmî Web API) alır: 16:9 başlık görseli, geliştirici, yayıncı ve dil desteği.
 * Tek tek mağaza sayfası sorgusunun (dakikada ~35) yerini alır: 144 bin oyun günler yerine yarım saatte tamamlanır. Kurallar:
 * <ul>
 *   <li>Küçük resim çerçevesi 16:9'dur; Steam başlık görseli IGDB'nin dikey kapağının yerine geçer ({@link GameCoverWriter}; yönetici kapağı ezilmez).</li>
 *   <li>Geliştirici, yayıncı ve dil yalnız BOŞKEN doldurulur; dolu veri, yönetici düzeltmesi ve manuel kilit ezilmez.</li>
 *   <li>Her inceleme {@code STEAM_ITEMS} gözlemiyle işaretlenir (veri geldiyse AVAILABLE, hiç alan yoksa UNKNOWN; 30 gün sonra yeniden bakılır).
 *       Sağlayıcı HATASI işaret yazmaz, tarama duraklar.</li>
 * </ul>
 */
@Service
public class SteamStoreItemService {
    static final int BATCH = 100;
    static final Duration RECHECK = Duration.ofDays(30);
    static final Duration IDLE_INTERVAL = Duration.ofMinutes(30);
    static final String MARKER = "STEAM_ITEMS";
    private static final String PROVIDER_CODE = "STEAM";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SteamStoreItemService.class);

    private final GameProvider provider;
    private final CatalogGameLocker locker;
    private final GameExternalReferenceRepository references;
    private final GameFieldOverrideRepository overrides;
    private final StoreFactsWriter storeFacts;
    private final MetadataProvenanceService provenance;
    private final ProviderRetryPolicy retries;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private Instant pausedUntil;
    private int consecutiveFailures;
    private long updated;
    private long withoutData;

    public SteamStoreItemService(GameProvider provider, CatalogGameLocker locker, GameExternalReferenceRepository references,
            GameFieldOverrideRepository overrides, StoreFactsWriter storeFacts, MetadataProvenanceService provenance,
            ProviderRetryPolicy retries, PlatformTransactionManager transactions, Clock clock) {
        this.provider = provider;
        this.locker = locker;
        this.references = references;
        this.overrides = overrides;
        this.storeFacts = storeFacts;
        this.provenance = provenance;
        this.retries = retries;
        this.transaction = new TransactionTemplate(transactions);
        this.clock = clock;
    }

    /** Yalnız testler için. */
    synchronized void resetForTests() {
        pausedUntil = null;
        consecutiveFailures = 0;
        updated = 0;
        withoutData = 0;
    }

    /** @return bu adımda işlenen oyun sayısı; iş yoksa veya duraklatılmışsa {@code -1} */
    public synchronized int nextBatch() {
        Instant now = clock.instant();
        if (pausedUntil != null && now.isBefore(pausedUntil)) return -1;
        var rows = references.storeItemCandidates(now.minus(RECHECK), BATCH);
        if (rows.isEmpty()) {
            if (updated + withoutData > 0) LOG.info("Steam toplu mağaza öğeleri tamamlandı: doldurulan={} veri-olmayan={}", updated, withoutData);
            updated = 0;
            withoutData = 0;
            pausedUntil = now.plus(IDLE_INTERVAL);
            return -1;
        }
        Map<String, GameProvider.StoreItem> found;
        try {
            found = provider.storeItems(rows.stream().map(row -> row.getExternalId()).toList());
        } catch (ProviderException error) {
            pause(error, now);
            return -1;
        }
        consecutiveFailures = 0;
        return Objects.requireNonNullElse(transaction.execute(status -> apply(rows, found)), -1);
    }

    private int apply(List<GameExternalReferenceRepository.ClassificationRow> rows, Map<String, GameProvider.StoreItem> found) {
        Map<UUID, Game> loaded = locker.lockAndLoad(PROVIDER_CODE, rows);
        int processed = 0;
        for (var row : rows) {
            Game game = loaded.get(row.getGameId());
            if (!CatalogGameLocker.isActiveExternalMainGame(game)) continue;
            GameProvider.StoreItem item = found.get(row.getExternalId());
            boolean changed = item != null && merge(game, item);
            provenance.recordObservation(game, MARKER, PROVIDER_CODE, item == null ? MetadataDataState.UNKNOWN : MetadataDataState.AVAILABLE, false);
            if (changed) {
                game.setUpdatedAt(clock.instant());
                updated++;
            } else if (item == null) {
                withoutData++;
            }
            processed++;
        }
        return processed;
    }

    private boolean merge(Game game, GameProvider.StoreItem item) {
        Set<OverridableField> locked = EnumSet.noneOf(OverridableField.class);
        overrides.findByGameIdOrderByFieldAsc(game.getId()).forEach(override -> locked.add(override.getField()));
        return storeFacts.apply(game, new StoreFactsWriter.Facts(PROVIDER_CODE, item.headerImageUrl(), item.developers(), item.publishers(),
                item.languages()), locked);
    }

    private void pause(ProviderException error, Instant now) {
        consecutiveFailures = Math.min(consecutiveFailures + 1, 6);
        pausedUntil = now.plus(retries.scanPause(error, consecutiveFailures));
        LOG.warn("Steam toplu mağaza öğeleri duraklatıldı: kod={} ardışıkHata={} devam={}", error.code(), consecutiveFailures, pausedUntil);
    }
}
