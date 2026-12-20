package com.ltz.game.infrastructure.config;

import com.ltz.game.application.service.GameDetailBulkService;
import com.ltz.game.application.service.EmptyDescriptionService;
import com.ltz.game.application.service.LocalizedDescriptionService;
import com.ltz.game.application.service.SteamReleaseStatusService;
import com.ltz.game.application.service.SteamStoreItemService;
import com.ltz.game.application.service.SteamStoreEnrichmentService;
import com.ltz.game.application.service.SteamTypeClassificationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Katalog kayıtlarının eksik detay alanlarını (kapak, geliştirici, yayıncı, dil) tamamlayan arka plan işleri. Katalog zamanlayıcısıyla
 * aynı anahtarla açılır ({@code game.catalog.sync.enabled}); ayrı iş parçacıklarında çalışır, böylece Steam aktarımı ve IGDB
 * sınıflandırması bu işlerin bekleme sürelerinden etkilenmez.
 * <ul>
 *   <li>Toplu detay: IGDB'den 100 oyunluk partiler (tek kayıt yoluna göre ~100 kat hızlı);</li>
 *   <li>Mağaza tamamlama: IGDB'nin bırakıp gittiği boşlukları Steam mağaza verisiyle doldurur (aralıklı, tek AppID).</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "game.catalog.sync.enabled", havingValue = "true")
@EnableScheduling
public class CatalogEnrichmentSchedulingConfiguration {
    /** Tur başına en çok bu kadar toplu detay adımı. */
    static final int BULK_DETAIL_STEPS = 3;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CatalogEnrichmentSchedulingConfiguration.class);

    private final GameDetailBulkService bulk;
    private final SteamStoreEnrichmentService store;
    private final SteamStoreItemService headers;
    private final LocalizedDescriptionService localized;
    private final EmptyDescriptionService emptyDescriptions;
    private final SteamReleaseStatusService releaseStatus;
    private final SteamTypeClassificationService steamTypes;

    public CatalogEnrichmentSchedulingConfiguration(GameDetailBulkService bulk, SteamStoreEnrichmentService store, SteamStoreItemService headers,
            LocalizedDescriptionService localized, EmptyDescriptionService emptyDescriptions, SteamReleaseStatusService releaseStatus,
            SteamTypeClassificationService steamTypes) {
        this.steamTypes = steamTypes;
        this.bulk = bulk;
        this.store = store;
        this.headers = headers;
        this.localized = localized;
        this.emptyDescriptions = emptyDescriptions;
        this.releaseStatus = releaseStatus;
    }

    /** Steam çıkış durumu (erken erişim, ücretsiz, yakında): 100 oyun/istek; her oyun kademesinin aralığında yeniden sorulur, kararlı durumda boş turdur. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.release-status.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.release-status.initial-delay}")
    public void steamReleaseStatus() {
        guarded(releaseStatus::nextBatch, "Çıkış durumu partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** Steam tür yedeği (type=0 ana oyun, type=4 DLC): IGDB'yi beklemeden, 100 kayıt/istek; kararlı durumda boş tur. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.steam-types.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.steam-types.initial-delay}")
    public void steamTypeClassification() {
        guarded(steamTypes::nextBatch, "Steam tür partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** Açıklaması boş oyunlar için Steam İngilizce kısa açıklama yedeği; kararlı durumda boş tur. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.empty-descriptions.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.empty-descriptions.initial-delay}")
    public void emptyDescriptions() {
        guarded(emptyDescriptions::nextBatch, "Boş açıklama partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** Yerelleştirilmiş açıklamalar (yapılandırılmış ek diller; varsayılan yalnız tr): iki dilli toplu istek, kararlı durumda boş tur. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.localized-descriptions.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.localized-descriptions.initial-delay}")
    public void localizedDescriptions() {
        guarded(localized::nextBatch, "Yerelleştirilmiş açıklama partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** Steam toplu mağaza öğeleri (başlık görseli, geliştirici, yayıncı, dil): 100 oyun/istek; kararlı durumda boş turdur. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.store-items.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.store-items.initial-delay}")
    public void steamStoreItems() {
        guarded(headers::nextBatch, "Mağaza öğesi partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** Önce detayı hiç alınmamış oyunlar (ilk alım), sonra alınmış oyunların kademeli periyodik yenilemesi (sıcak oyunlar kısa aralıkla). */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.bulk-details.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.bulk-details.initial-delay}")
    public void bulkDetails() {
        guarded(() -> {
                for (int step = 0; step < BULK_DETAIL_STEPS && bulk.bootstrapNextBatch() >= 0; step++) {
                    // -1: iş yok / duraklatıldı.
                }
                for (int step = 0; step < BULK_DETAIL_STEPS && bulk.refreshNextBatch() >= 0; step++) {
                    // -1: yenilenecek oyun yok / duraklatıldı.
                }
        }, "Toplu detay partisi eşzamanlı değişiklik nedeniyle geri alındı; sonraki turda yeniden denenecek.");
    }

    /** İstemci istekleri kendi içinde aralıklar (varsayılan 1,7 sn); bu yöntem her çağrıda en çok bir AppID işler. */
    @Scheduled(fixedDelayString = "${ltz.game.catalog.enrichment.store-enrichment.interval}",
            initialDelayString = "${ltz.game.catalog.enrichment.store-enrichment.initial-delay}")
    public void storeEnrichment() {
        guarded(store::enrichNext, "Mağaza tamamlama kaydı eşzamanlı değişiklik nedeniyle atlandı; sonraki turda yeniden denenecek.");
    }

    /**
     * Bir turu çalıştırır. Eşzamanlı değişiklik veya kilit çakışması (ör. deadlock kurbanı) turu düşürmez, uyarıyla atlanır ve
     * sonraki turda yeniden denenir. Diğer hatalar gizlenmez, çağırana yayılır.
     */
    private static void guarded(Runnable round, String conflictMessage) {
        try {
            round.run();
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException | org.springframework.dao.CannotAcquireLockException _) {
            LOG.warn(conflictMessage);
        }
    }
}
