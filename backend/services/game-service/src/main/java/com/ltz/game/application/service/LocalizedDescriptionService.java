package com.ltz.game.application.service;

import com.ltz.game.application.port.GameProvider;
import com.ltz.game.domain.entity.Game;
import com.ltz.game.domain.entity.GameLocalizedDescription;
import com.ltz.game.domain.enums.MetadataDataState;
import com.ltz.game.domain.exception.ProviderException;
import com.ltz.game.infrastructure.persistence.repository.GameExternalReferenceRepository;
import com.ltz.game.infrastructure.persistence.repository.GameLocalizedDescriptionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ana oyunların kısa mağaza açıklamasını yapılandırılmış ek dillerde (varsayılan yalnız {@code tr}) sağlayıcıdan alıp
 * {@code game_localized_descriptions} tablosuna yazar. Kesin kurallar:
 * <ul>
 *   <li>Çeviri yoktur; harici çeviri hizmeti çağrılmaz. Yalnız sağlayıcının o dilde GERÇEKTEN verdiği metin saklanır.</li>
 *   <li>Sağlayıcı o dilde metin yoksa İngilizceye düşer. Bu yüzden aynı oyun İngilizce de sorulur ve metin İngilizceden FARKLI olmalıdır; ayrıca
 *       metin o dile özgü kanıt taşımalıdır ({@link DescriptionLanguage}). Aksi halde satır YAZILMAZ (İngilizce metin yanlışlıkla Türkçe sayılmaz).</li>
 *   <li>{@code games.description} (varsayılan/İngilizce) ve yönetici verisi hiç değiştirilmez; (oyun, dil) için tek satır vardır (var olan güncellenir).</li>
 *   <li>Yapılandırılmamış dil için istek atılmaz. Her inceleme {@code STEAM_DESC_<DİL>} gözlemiyle işaretlenir (30 gün sonra yeniden bakılır);
 *       sağlayıcı HATASI işaret yazmaz, tarama duraklar.</li>
 * </ul>
 */
@Service
public class LocalizedDescriptionService {
    static final int BATCH = 100;
    static final Duration RECHECK = Duration.ofDays(30);
    static final Duration IDLE_INTERVAL = Duration.ofMinutes(30);
    static final String DEFAULT_LANGUAGE = "en";
    private static final String PROVIDER_CODE = "STEAM";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(LocalizedDescriptionService.class);

    private final GameProvider provider;
    private final CatalogGameLocker locker;
    private final GameExternalReferenceRepository references;
    private final GameLocalizedDescriptionRepository descriptions;
    private final MetadataProvenanceService provenance;
    private final ProviderRetryPolicy retries;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final List<String> languages;
    private Instant pausedUntil;
    private int consecutiveFailures;
    private long stored;
    private long fallback;

    public LocalizedDescriptionService(GameProvider provider, CatalogGameLocker locker, GameExternalReferenceRepository references,
            GameLocalizedDescriptionRepository descriptions, MetadataProvenanceService provenance,
            ProviderRetryPolicy retries, PlatformTransactionManager transactions, Clock clock,
            @Value("${ltz.game.localized-descriptions.languages:tr}") String languages) {
        this.provider = provider;
        this.locker = locker;
        this.references = references;
        this.descriptions = descriptions;
        this.provenance = provenance;
        this.retries = retries;
        this.transaction = new TransactionTemplate(transactions);
        this.clock = clock;
        // Yalnız dil denetimi tanımlı diller (şimdilik tr) işlenir; İngilizce varsayılandır ve tabloya yazılmaz.
        this.languages = Arrays.stream(languages.split(",")).map(code -> code.strip().toLowerCase(Locale.ROOT))
                .filter(code -> !code.isEmpty() && !DEFAULT_LANGUAGE.equals(code) && DescriptionLanguage.supports(code)).distinct().toList();
    }

    /** Yalnız testler için. */
    synchronized void resetForTests() {
        pausedUntil = null;
        consecutiveFailures = 0;
        stored = 0;
        fallback = 0;
    }

    static String marker(String language) { return "STEAM_DESC_" + language.toUpperCase(Locale.ROOT); }

    /** @return bu adımda işlenen oyun sayısı; iş yoksa, dil yapılandırılmamışsa veya duraklatılmışsa {@code -1} */
    public synchronized int nextBatch() {
        Instant now = clock.instant();
        if (pausedUntil != null && now.isBefore(pausedUntil)) return -1;
        for (String language : languages) {
            int processed = batchFor(language, now);
            if (processed >= 0) return processed;
            if (pausedUntil != null && now.isBefore(pausedUntil)) return -1;
        }
        pausedUntil = now.plus(IDLE_INTERVAL);
        return -1;
    }

    private int batchFor(String language, Instant now) {
        var rows = references.localizedDescriptionCandidates(marker(language), now.minus(RECHECK), BATCH);
        if (rows.isEmpty()) {
            if (stored + fallback > 0) LOG.info("Yerelleştirilmiş açıklama ({}) tamamlandı: kaydedilen={} İngilizce-fallback/yok={}", language, stored, fallback);
            stored = 0;
            fallback = 0;
            return -1;
        }
        List<String> ids = rows.stream().map(row -> row.getExternalId()).toList();
        Map<String, String> english;
        Map<String, String> localized;
        try {
            english = provider.shortDescriptions(ids, DEFAULT_LANGUAGE);
            localized = provider.shortDescriptions(ids, language);
        } catch (ProviderException error) {
            pause(error, now);
            return -1;
        }
        consecutiveFailures = 0;
        return Objects.requireNonNullElse(transaction.execute(status -> apply(rows, language, english, localized, now)), -1);
    }

    private int apply(List<GameExternalReferenceRepository.ClassificationRow> rows, String language, Map<String, String> english,
            Map<String, String> localized, Instant now) {
        Map<UUID, Game> loaded = locker.lockAndLoad(PROVIDER_CODE, rows);
        Map<UUID, GameLocalizedDescription> existing = descriptions.findByGamesAndLanguage(loaded.keySet(), language).stream()
                .collect(Collectors.toMap(row -> row.getGame().getId(), Function.identity()));
        int processed = 0;
        for (var row : rows) {
            Game game = loaded.get(row.getGameId());
            if (!CatalogGameLocker.isActiveExternalMainGame(game)) continue;
            String text = localized.get(row.getExternalId());
            String base = english.get(row.getExternalId());
            // İngilizce metin yoksa ayrım yapılamaz (fallback ile gerçek metin ayırt edilemez): kaydedilmez.
            boolean real = text != null && base != null && !text.equals(base) && DescriptionLanguage.accepts(language, text);
            if (real) {
                GameLocalizedDescription entry = existing.get(game.getId());
                if (entry == null) {
                    entry = new GameLocalizedDescription();
                    entry.setGame(game);
                    entry.setLanguage(language);
                }
                entry.setDescription(text);
                entry.setSource(PROVIDER_CODE);
                entry.setFetchedAt(now);
                descriptions.save(entry);
                stored++;
            } else {
                fallback++;
            }
            provenance.recordObservation(game, marker(language), PROVIDER_CODE, real ? MetadataDataState.AVAILABLE : MetadataDataState.EMPTY, false);
            processed++;
        }
        return processed;
    }

    private void pause(ProviderException error, Instant now) {
        consecutiveFailures = Math.min(consecutiveFailures + 1, 6);
        pausedUntil = now.plus(retries.scanPause(error, consecutiveFailures));
        LOG.warn("Yerelleştirilmiş açıklama duraklatıldı: kod={} ardışıkHata={} devam={}", error.code(), consecutiveFailures, pausedUntil);
    }
}
