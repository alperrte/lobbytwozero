package com.ltz.game.infrastructure.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * GAME-26 kimlik taşıma/ayırma koordinasyonu. {@code enabled} varsayılan KAPALIDIR: kapalıyken gerçek REASSIGN/SPLIT yapılmaz ve
 * {@code FOREIGN_REFERENCE_SAFETY_UNVERIFIED} 409 koruması sürer. Açmak, listedeki bütün katılımcıların hazır olduğunun
 * ekip tarafından doğrulanmasını gerektirir (bilinmeyen ya da eksik katılımcı "0 referans" sayılmaz).
 *
 * @param enabled        koordinasyonu açar
 * @param participants   referans katılımcıları (servis adı = token audience); boş liste açılışı reddeder
 * @param urls           katılımcı adı → iç adres; verilmeyen katılımcı {@code http://<ad>:8080} kullanır
 * @param connectTimeout katılımcı çağrıları için bağlantı zaman aşımı
 * @param readTimeout    katılımcı çağrıları için okuma zaman aşımı
 * @param staleAfter     karar verilmemiş açık operasyonun kurtarma işçisince iptal edilmeden önce bekleyeceği süre
 * @param pollInterval   kurtarma/teslim işçisinin tarama aralığı
 * @param leaseTtl       işçi kiralama süresi (çit/fencing ile birlikte)
 * @param maxBackoff     başarısız teslimde bekleme üst sınırı
 * @param batchSize      bir turda işlenecek operasyon sayısı
 * @param worker         kurtarma/teslim işçisini zamanlayıcıya bağlar
 */
@ConfigurationProperties("ltz.game.identity.coordination")
public record GameIdentityCoordinationProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue({"library-service", "review-service", "community-service", "content-service", "event-service", "lfp-service", "performance-service"}) List<String> participants,
        @DefaultValue Map<String, String> urls,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("3s") Duration readTimeout,
        @DefaultValue("PT2M") Duration staleAfter,
        @DefaultValue("PT15S") Duration pollInterval,
        @DefaultValue("PT1M") Duration leaseTtl,
        @DefaultValue("PT10M") Duration maxBackoff,
        @DefaultValue("10") int batchSize,
        @DefaultValue("true") boolean worker) {

    private static final Pattern PARTICIPANT_NAME = Pattern.compile("[a-z][a-z0-9-]{0,63}");

    /** Açık koordinasyonda listede bulunması zorunlu katılımcılar; ek katılımcılar eklenebilir, bunlar çıkarılamaz. */
    static final List<String> REQUIRED_PARTICIPANTS = List.of("library-service", "review-service", "community-service", "content-service",
            "event-service", "lfp-service", "performance-service");

    public GameIdentityCoordinationProperties {
        participants = List.copyOf(participants);
        urls = Map.copyOf(urls);
        if (batchSize < 1 || batchSize > 100) {
            throw new IllegalArgumentException("ltz.game.identity.coordination.batch-size 1–100 olmalıdır.");
        }
        if (enabled && !participants.containsAll(REQUIRED_PARTICIPANTS)) {
            // Eksik katılımcı "sıfır referans" anlamına gelmez; listeden çıkarmak güvenliği sessizce düşürürdü.
            throw new IllegalArgumentException("Koordinasyon açıkken Library, Review, Community, Content, Event, LFP ve Performance katılımcıları zorunludur.");
        }
        for (String participant : participants) {
            if (!PARTICIPANT_NAME.matcher(participant).matches()) {
                throw new IllegalArgumentException("Geçersiz katılımcı adı.");
            }
        }
    }

    /** Katılımcının iç adresi. */
    public String urlOf(String participant) {
        String configured = urls.get(participant);
        return configured == null || configured.isBlank() ? "http://" + participant + ":8080" : configured;
    }
}
