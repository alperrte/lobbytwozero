package com.ltz.performance.application.service;

import com.ltz.performance.api.dto.response.PerformanceEvidenceResponse;
import com.ltz.performance.domain.entity.MeasurementContext;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceAccountAccessGuard;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceEvidenceRepository;
import com.ltz.performance.infrastructure.persistence.repository.PerformanceEvidenceRepository.Distribution;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Önerilerin (recommendation-service) tükettiği, cihazdan gelen FPS kanıtını üretir: sahibin oyun + donanım profili +
 * ölçüm bağlamı için son oturumlarının dağılımlarını (medyan P10/P90) özetler.
 *
 * <p>Sonuç bir tahmin değil, yalnız geçmiş ölçümün aralığıdır; bu yüzden güven düzeyi hep {@code LOW} ve kaynak
 * "cihaz beyanı"dır (cihaz bağlamı doğrulanmaz). Yetersiz veri {@code INSUFFICIENT_DATA} olarak döner, aralık
 * uydurulmaz.
 */
@Service
public class PerformanceEvidenceService {
    public static final String METHOD = "SESSION_MEDIAN_P10_P90_IQR_1_5_V1";
    /** Yalnız bu penceredeki oturumlar bakılır: eski donanım/sürücü ölçümleri bugünü temsil etmez. */
    private static final Duration LOOKBACK = Duration.ofDays(30);
    /** Tek bir uzun oturumun veya çok sayıda küçük oturumun sonucu tek başına belirlemesini sınırlar. */
    private static final int MAX_SESSIONS = 20;
    /** Medyan, tek bir oturum sapmasına dayanmasın diye en az bu kadar yeterli oturum gerekir. */
    private static final int MIN_ELIGIBLE_SESSIONS = 3;
    /** Bir oturumun yeterli sayılması için aykırılardan arındırılmış en az örnek sayısı. */
    private static final int MIN_INLIERS = 60;
    /** Oturumun yeterli sayılması için ilk ve son örnek arasındaki en az süre (kısa patlamalar temsil etmez). */
    private static final Duration MIN_SPAN = Duration.ofSeconds(60);
    private static final String SCHEMA = "fps-evidence-v1";
    private static final String STATUS_SUFFICIENT = "SUFFICIENT";
    private static final String STATUS_INSUFFICIENT = "INSUFFICIENT_DATA";
    private static final String SOURCE = "AUTHENTICATED_DEVICE";
    private static final String CONTEXT_BASIS = "OWNER_SNAPSHOT_DEVICE_DECLARATION";
    private static final String CONFIDENCE = "LOW";
    private static final List<String> LIMITATIONS = List.of("DEVICE_CONTEXT_NOT_ATTESTED",
            "GAME_BUILD_AND_BACKGROUND_LOAD_UNCONTROLLED", "HISTORICAL_RANGE_NOT_CURRENT_MEASUREMENT",
            "MAX_20_SESSIONS_600_SAMPLES_30_DAYS");
    private final PerformanceEvidenceRepository repository;
    private final PerformanceAccountAccessGuard guard;
    private final Clock clock;

    public PerformanceEvidenceService(PerformanceEvidenceRepository repository, PerformanceAccountAccessGuard guard, Clock clock) {
        this.repository = repository;
        this.guard = guard;
        this.clock = clock;
    }

    /**
     * Kanıt aralığını hesaplar. Hesap silme çiti varsa erişim reddedilir (bkz. {@code PerformanceAccountAccessGuard}). Salt okunur işlemdir;
     * tek bir tutarlı anlık görüntü üzerinden okur.
     *
     * <p>Aralık, uygun oturumların kendi P10 ve P90 değerlerinin medyanıdır: tek oturum tutarsızlığı ya da aykırı bir
     * örnek aralığı kaydırmaz. {@code windowLimited}, 20 oturumdan fazlası olduğunda doğrudur.
     */
    @Transactional(readOnly = true)
    public PerformanceEvidenceResponse evidence(UUID owner, UUID game, UUID profile, MeasurementContext context) {
        guard.requireActive(owner);
        var now = clock.instant();
        var all = repository.distributions(owner, game, profile, context, now.minus(LOOKBACK), now);
        var considered = all.stream().limit(MAX_SESSIONS).toList();
        var eligible = considered.stream().filter(PerformanceEvidenceService::eligible).toList();
        long observed = considered.stream().mapToLong(Distribution::rawCount).sum();
        long used = eligible.stream().mapToLong(Distribution::inlierCount).sum();
        boolean sufficient = eligible.size() >= MIN_ELIGIBLE_SESSIONS;
        return new PerformanceEvidenceResponse(SCHEMA, game, profile, context.hardwareProfileVersion(),
                context.resolution(), context.graphicsPreset(), context.renderingMode(),
                sufficient ? STATUS_SUFFICIENT : STATUS_INSUFFICIENT, SOURCE, CONTEXT_BASIS,
                METHOD, considered.size(), eligible.size(), observed, used, observed - used,
                sufficient ? median(eligible.stream().map(Distribution::p10).toList()) : null,
                sufficient ? median(eligible.stream().map(Distribution::p90).toList()) : null,
                eligible.stream().map(Distribution::firstAt).min(java.time.Instant::compareTo).orElse(null),
                eligible.stream().map(Distribution::lastAt).max(java.time.Instant::compareTo).orElse(null),
                all.size() > MAX_SESSIONS, CONFIDENCE, LIMITATIONS);
    }

    private static boolean eligible(Distribution row) {
        return row.inlierCount() >= MIN_INLIERS && row.firstAt() != null && row.lastAt() != null
                && Duration.between(row.firstAt(), row.lastAt()).compareTo(MIN_SPAN) >= 0;
    }

    /** Çift sayıda değerde iki ortanın ortalaması; tek sayıda ortadaki değer. */
    private static double median(List<Double> values) {
        var sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 0 ? (sorted.get(middle - 1) + sorted.get(middle)) / 2 : sorted.get(middle);
    }
}
