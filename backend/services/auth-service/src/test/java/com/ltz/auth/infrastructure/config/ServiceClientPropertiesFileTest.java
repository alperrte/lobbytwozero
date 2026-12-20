package com.ltz.auth.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

/**
 * GERÇEK {@code application.properties} dosyasını Spring ortamına yükleyip servis istemcisi ayarlarını bağlar ve açılış
 * denetimini çalıştırır. Kural testleri (ServiceClientConfigTest) yalnız kodu sınar; bu test dosyadaki kayıtların (GAME-26
 * katılımcıları dahil) gerçekten doğru bağlandığını ve geçerli olduğunu kanıtlar. Gizli anahtarlar yalnız test içinde
 * sahte değerle verilir; hiçbir gerçek değer okunmaz.
 */
class ServiceClientPropertiesFileTest {

    private static final String STRONG = "t".repeat(ServiceClientConfig.MIN_SECRET_LENGTH);
    private static final String[] CLIENTS = {
        "ADMIN", "SOCIAL", "COMMUNITY", "MESSAGING", "LFP", "LIBRARY", "HARDWARE", "GAME", "REVIEW",
        "RECOMMENDATION", "CONTENT", "EVENT"
    };

    /**
     * Tüm sırlar sahte değerle doldurulunca gerçek dosyadaki istemci, hedef ve kapsam kayıtlarının doğru bağlandığını
     * doğrular.
     */
    @Test
    void gercekDosyaGameKimlikDuzeltmeKayitlariyleAcilir() throws IOException {
        Map<String, Object> secrets = new java.util.HashMap<>();
        for (String client : CLIENTS) {
            secrets.put("AUTH_" + client + "_SERVICE_CLIENT_SECRET", STRONG);
        }
        ServiceClientProperties properties = bind(secrets);

        assertThatCode(() -> new ServiceClientConfig(properties)).doesNotThrowAnyException();
        ServiceClientProperties.Client game = properties.clients().get("game-service");
        assertThat(game.enabled()).isTrue();
        assertThat(game.targets()).containsKeys("review-service", "library-service", "community-service",
                "content-service", "event-service", "lfp-service");
        assertThat(game.targets()).doesNotContainKey("performance-service");
        assertThat(properties.clients()).doesNotContainKey("performance-service");
        // Content yalnız Game kararını okur, haber bildirimlerini Notification'a (2026-12-19) ve haber raporlarını Admin'e
        // (2026-12-20) gönderir; başka hedefi yoktur. Admin, haber moderasyon kararını Content'e iletir.
        assertThat(properties.clients().get("content-service").targets())
                .containsOnlyKeys("game-service", "notification-service", "admin-service")
                .containsEntry("game-service", java.util.Set.of("game-identity:decision:read"))
                .containsEntry("notification-service", java.util.Set.of("events:ingest"))
                .containsEntry("admin-service", java.util.Set.of("events:ingest"));
        // Admin, donanım inceleme ve kampanya moderasyon kararlarını da Hardware'e iletir (HW-13/HW-14, 2026-12-20).
        assertThat(properties.clients().get("admin-service").targets())
                .containsOnlyKeys("community-service", "content-service", "hardware-service")
                .containsEntry("content-service", java.util.Set.of("events:ingest"))
                .containsEntry("hardware-service", java.util.Set.of("events:ingest"));
        // Hardware, raporları Admin'e ve kaldırma bildirimlerini Notification'a olay olarak gönderir.
        assertThat(properties.clients().get("hardware-service").targets())
                .containsEntry("admin-service", java.util.Set.of("events:ingest"))
                .containsEntry("notification-service", java.util.Set.of("events:ingest"));
        for (String participant : java.util.List.of("event-service", "lfp-service")) {
            assertThat(properties.clients().get(participant).targets())
                    .containsEntry("game-service", java.util.Set.of("game-identity:decision:read"));
            assertThat(game.targets()).containsEntry(participant,
                    java.util.Set.of("game-identity:prepare", "game-identity:finalize", "game-identity:read"));
        }
        // Event yalnız Game kararını okur ve Notification'a olay gönderir (req-02); başka hedefi yoktur.
        assertThat(properties.clients().get("event-service").targets())
                .containsOnlyKeys("game-service", "notification-service")
                .containsEntry("notification-service", java.util.Set.of("events:ingest"));
        assertThat(properties.clients().get("community-service").targets())
                .containsEntry("notification-service", java.util.Set.of("events:ingest"));
    }

    /** Sırlar boş bırakılınca kayıtların devre dışı kaldığını ve açılışın bozulmadığını doğrular. */
    @Test
    void gizliAnahtarBosKenKayitDevreDisiKalirVeAcilisiBozmaz() throws IOException {
        ServiceClientProperties properties = bind(Map.of());

        assertThatCode(() -> new ServiceClientConfig(properties)).doesNotThrowAnyException();
        assertThat(properties.clients().get("content-service").enabled()).isFalse();
        assertThat(properties.clients().get("event-service").enabled()).isFalse();
    }

    /** Verilen sırlarla application.properties dosyasını yükleyip servis istemcisi ayarlarını bağlar. */
    private static ServiceClientProperties bind(Map<String, Object> secrets) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test-secrets", secrets));
        environment.getPropertySources().addLast(new ResourcePropertySource("classpath:application.properties"));
        return Binder.get(environment).bind("ltz.auth.service-clients", ServiceClientProperties.class)
                .orElseThrow(() -> new IllegalStateException("ltz.auth.service-clients bağlanamadı"));
    }
}
