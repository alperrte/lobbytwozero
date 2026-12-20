package com.ltz.game.application.service;

import com.ltz.game.application.port.StoreDetailSource;
import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.enums.MetadataDataState;
import com.ltz.game.domain.enums.OverridableField;
import com.ltz.game.domain.exception.ProviderException;
import com.ltz.game.infrastructure.persistence.repository.GameExternalReferenceRepository;
import com.ltz.game.infrastructure.persistence.repository.GameFieldOverrideRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * IGDB'nin vermediği veya eksik bıraktığı alanları Steam mağaza sayfasının herkese açık verisiyle tamamlar: başlık görseli (kapak),
 * geliştirici, yayıncı ve dil desteği. Yalnız BOŞ alanlar doldurulur; yönetici verisi, manuel kilitler ve mevcut doluluk ezilmez
 * (tek istisna: Steam başlık görseli IGDB kapağının yerine geçer, bkz. {@link GameCoverWriter}). Her çağrı tek AppID işler ve Steam'in
 * hız sınırına uygun aralıklıdır (istemci uygular). Her inceleme {@code STEAM_STORE} gözlemiyle işaretlenir (30 gün sonra yeniden
 * bakılır); sağlayıcı HATASI işaret yazmaz, tarama duraklar. Öncelik: editör seçimi, sonra yayımlanmış oyunlar (yeni önce).
 */
@Service
public class SteamStoreEnrichmentService {
    static final Duration RECHECK = Duration.ofDays(30);
    static final Duration IDLE_INTERVAL = Duration.ofMinutes(30);
    static final int QUEUE_SIZE = 100;
    static final String MARKER = "STEAM_STORE";
    private static final String PROVIDER_CODE = "STEAM";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SteamStoreEnrichmentService.class);

    private final StoreDetailSource store;
    private final CatalogGameLocker locker;
    private final GameExternalReferenceRepository references;
    private final GameFieldOverrideRepository overrides;
    private final StoreFactsWriter storeFacts;
    private final MetadataProvenanceService provenance;
    private final ProviderRetryPolicy retries;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final ArrayDeque<GameExternalReferenceRepository.ClassificationRow> queue = new ArrayDeque<>();
    private Instant pausedUntil;
    private int consecutiveFailures;
    private long enriched;
    private long empty;

    public SteamStoreEnrichmentService(StoreDetailSource store, CatalogGameLocker locker, GameExternalReferenceRepository references,
            GameFieldOverrideRepository overrides, StoreFactsWriter storeFacts, MetadataProvenanceService provenance,
            ProviderRetryPolicy retries, PlatformTransactionManager transactions, Clock clock) {
        this.store = store;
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
        queue.clear();
        pausedUntil = null;
        consecutiveFailures = 0;
        enriched = 0;
        empty = 0;
    }

    /**
     * Bir AppID için mağaza verisini alır ve boş alanları doldurur.
     *
     * @return 1 işlendi; iş yoksa veya duraklatılmışsa {@code -1}
     */
    public synchronized int enrichNext() {
        Instant now = clock.instant();
        if (pausedUntil != null && now.isBefore(pausedUntil)) return -1;
        if (queue.isEmpty()) {
            queue.addAll(references.storeEnrichmentCandidates(now.minus(RECHECK), QUEUE_SIZE));
            if (queue.isEmpty()) {
                if (enriched + empty > 0) LOG.info("Steam mağaza tamamlama bitti: doldurulan={} veri-yok={}", enriched, empty);
                enriched = 0;
                empty = 0;
                pausedUntil = now.plus(IDLE_INTERVAL);
                return -1;
            }
        }
        var row = queue.peekFirst();
        Optional<StoreDetailSource.StoreDetails> details;
        try {
            details = store.details(row.getExternalId());
        } catch (ProviderException error) {
            if (ProviderException.INVALID_PROVIDER_REQUEST.equals(error.code())) {
                queue.pollFirst();
                return 0;
            }
            pause(error, now);
            return -1;
        }
        queue.pollFirst();
        consecutiveFailures = 0;
        transaction.executeWithoutResult(status -> apply(row, details, now));
        return 1;
    }

    private void apply(GameExternalReferenceRepository.ClassificationRow row, Optional<StoreDetailSource.StoreDetails> details, Instant now) {
        Game game = locker.lockAndLoad(PROVIDER_CODE, List.of(row)).get(row.getGameId());
        if (!CatalogGameLocker.isActiveExternalMainGame(game)) return;
        Set<OverridableField> locked = EnumSet.noneOf(OverridableField.class);
        overrides.findByGameIdOrderByFieldAsc(game.getId()).forEach(override -> locked.add(override.getField()));
        boolean changed = details.isPresent() && storeFacts.apply(game, facts(details.get()), locked);
        provenance.recordObservation(game, MARKER, store.source(), observationState(details.isPresent(), changed), false);
        if (changed) {
            game.setUpdatedAt(now);
            enriched++;
        } else {
            empty++;
        }
    }

    private StoreFactsWriter.Facts facts(StoreDetailSource.StoreDetails details) {
        return new StoreFactsWriter.Facts(store.source(), details.headerImageUrl(), details.developers(), details.publishers(), details.languages());
    }

    private static MetadataDataState observationState(boolean detailsFound, boolean changed) {
        if (!detailsFound) return MetadataDataState.UNKNOWN;
        return changed ? MetadataDataState.AVAILABLE : MetadataDataState.EMPTY;
    }

    private void pause(ProviderException error, Instant now) {
        consecutiveFailures = Math.min(consecutiveFailures + 1, 6);
        pausedUntil = now.plus(retries.scanPause(error, consecutiveFailures));
        LOG.warn("Steam mağaza tamamlama duraklatıldı: kod={} ardışıkHata={} devam={}", error.code(), consecutiveFailures, pausedUntil);
    }
}
