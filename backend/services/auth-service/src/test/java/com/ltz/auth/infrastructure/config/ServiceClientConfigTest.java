package com.ltz.auth.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** Servis istemcisi kayıtlarının açılış denetimini sınar: gizli anahtar gücü, kimlik biçimi ve izinli kapsamlar. */
class ServiceClientConfigTest {

    private static final String STRONG_SECRET = "a".repeat(ServiceClientConfig.MIN_SECRET_LENGTH);

    /** Gizli anahtarı boş (devre dışı) istemcinin ve hiç istemci olmamasının açılışı durdurmadığını doğrular. */
    @Test
    void gizliAnahtariBosIstemciDevreDisiOlarakKabulEdilir() {
        assertAccepted("admin", new ServiceClientProperties.Client("", Set.of()));
        assertAccepted("admin", new ServiceClientProperties.Client(null, null));
        ServiceClientProperties empty = new ServiceClientProperties(null);
        assertThatCode(() -> new ServiceClientConfig(empty)).doesNotThrowAnyException();
    }

    /** Güçlü anahtarlı ve geçerli kapsamlı istemcinin kabul edildiğini doğrular. */
    @Test
    void gecerliIstemciAcilir() {
        assertAccepted("admin",
                new ServiceClientProperties.Client(STRONG_SECRET, Set.of("account:read", "account:status:write")));
    }

    /** Kısa gizli anahtarın açılışı durdurduğunu ve hata mesajına anahtarın yazılmadığını doğrular. */
    @Test
    void zayifGizliAnahtarServisiAcmazMesajAnahtariIcermez() {
        String weak = "kisa-anahtar";
        ServiceClientProperties properties =
                properties("admin", new ServiceClientProperties.Client(weak, Set.of("account:read")));

        assertThatThrownBy(() -> new ServiceClientConfig(properties))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("at least")
                .hasMessageNotContaining(weak);
    }

    /** Kapsamsız ya da istemciye verilemeyen kapsam isteyen kaydın reddedildiğini doğrular. */
    @Test
    void kapsamsizVeyaBilinmeyenKapsamliIstemciServisiAcmaz() {
        assertRejected("admin", new ServiceClientProperties.Client(STRONG_SECRET, Set.of()), "scopes");
        // Silme kapsamı yalnız Auth'un kendi çıkış çağrılarındadır; istemciye verilemez.
        assertRejected("admin", new ServiceClientProperties.Client(STRONG_SECRET, Set.of("account:erase")), "scopes");
    }

    /** Biçime uymayan istemci kimliğinin reddedildiğini doğrular. */
    @Test
    void gecersizIstemciKimligiServisiAcmaz() {
        assertRejected("Admin_X", new ServiceClientProperties.Client(STRONG_SECRET, Set.of("account:read")), "client id");
    }

    /** Yalnız hedef kapsamı olan istemcinin açıldığını, hedefsiz ve kapsamsız kaydın reddedildiğini doğrular. */
    @Test
    void yalnizHedefKapsamliIstemciAcilirKapsamiOlmayanHedefAcmaz() {
        assertAccepted("social-service", targets(Map.of("community-service", Set.of("events:ingest"))));
        // Hedefsiz ve kapsamsız istemci anlamsızdır.
        assertRejected("social-service", targets(Map.of()), "needs scopes or targets");
        assertRejected("social-service", targets(Map.of("community-service", Set.of())), "targets.community-service");
    }

    /** Hedefin bilinen başka bir servis, kapsamın da o hedefe ait olması gerektiğini doğrular. */
    @Test
    void hedefKapsamlariBilinenListedenOlmaliVeHedefBaskaServisOlmali() {
        // Auth iç kapsamı başka servise, başka servis kapsamı Auth'a verilemez.
        assertRejected("social-service", targets(Map.of("community-service", Set.of("account:read"))),
                "targets.community-service");
        assertRejected("social-service", targets(Map.of("auth-service", Set.of("events:ingest"))), "targets key");
        assertRejected("social-service", targets(Map.of("ltz-api", Set.of("events:ingest"))), "targets key");
        assertRejected("social-service",
                new ServiceClientProperties.Client(STRONG_SECRET, Set.of("events:ingest"), Map.of()), "scopes");
    }

    /** Hesaba bağlı kapsamın tek başına açılabildiğini, bağsız ya da silme kapsamıyla birleşemediğini doğrular. */
    @Test
    void hesabaBagliKapsamTekBasinaAcilirBagsizKapsamlaKarisamaz() {
        assertAccepted("recommendation-service", targets(Map.of("library-service", Set.of("signals:read"))));
        assertRejected("recommendation-service",
                targets(Map.of("library-service", Set.of("signals:read", "events:ingest"))), "must not mix");
        // Okuma ve silme ayrıdır: istemciye hiçbir hedefte silme kapsamı verilemez.
        assertRejected("recommendation-service", targets(Map.of("library-service", Set.of("account:erase"))),
                "targets.library-service");
    }

    /**
     * Cihaz doğrulama kapsamının bağsız kapsamla karışamadığını, puan özeti gibi bağsız okumaların açılabildiğini
     * doğrular.
     */
    @Test
    void cihazDogrulamaHesabaBagliOlduguIcinBagsizKapsamlaKarisamaz() {
        assertAccepted("hardware-service", targets(Map.of("performance-service", Set.of("devices:verify"))));
        assertRejected("hardware-service",
                targets(Map.of("performance-service", Set.of("devices:verify", "events:ingest"))), "must not mix");
        // Puan özeti okuma kullanıcıya bağlı değildir; tek başına ya da başka bağsız kapsamla açılabilir.
        assertAccepted("game-service", targets(Map.of("review-service", Set.of("rating-summaries:read"))));
        assertAccepted("game-service", targets(Map.of("review-service", Set.of("rating-summaries:read", "game-references:read"),
                "library-service", Set.of("game-references:read"))));
        // Referans kontrolü hesaba bağlı bir kapsamla karışamaz.
        assertRejected("game-service",
                targets(Map.of("library-service", Set.of("game-references:read", "signals:read"))), "must not mix");
    }

    /** Performance okuma izinleri, cihaz doğrulama gibi tek hesaba bağlı kalır. */
    @Test
    void performanceOkumaKapsamlariHesabaBagliKalir() {
        assertAccepted("hardware-service", targets(Map.of("performance-service", Set.of("devices:verify", "summary:read"))));
        assertAccepted("recommendation-service", targets(Map.of("performance-service", Set.of("reference:read"))));
        for (String scope : Set.of("summary:read", "reference:read")) {
            assertRejected("hardware-service", targets(Map.of("performance-service", Set.of(scope, "events:ingest"))),
                    "must not mix");
            assertRejected("hardware-service", targets(Map.of("performance-service", Set.of(scope, "account:erase"))),
                    "targets.performance-service");
        }
    }

    /** REC-13: aday keşfi hesaba bağlıdır; bağsız ya da silme kapsamıyla karışamaz. */
    @Test
    void adayKesfiKapsamiHesabaBagliKalir() {
        assertAccepted("recommendation-service", targets(Map.of("user-service", Set.of("candidates:read"))));
        assertRejected("recommendation-service", targets(Map.of("user-service", Set.of("candidates:read", "events:ingest"))),
                "must not mix");
        assertRejected("recommendation-service", targets(Map.of("user-service", Set.of("candidates:read", "account:erase"))),
                "targets.user-service");
    }


    /** GAME-26: kimlik düzeltme kapsamları hesaba bağlı değildir ve yalnız tanımlı hedeflere açılır. */
    @Test
    void oyunKimlikDuzeltmeKapsamlariKatilimcilarlaAcilir() {
        Set<String> game = Set.of("game-identity:prepare", "game-identity:finalize", "game-identity:read");
        assertAccepted("game-service", targets(Map.of("community-service", game, "content-service", game,
                "library-service", Set.of("game-references:read", "game-identity:prepare", "game-identity:finalize",
                        "game-identity:read"))));
        assertAccepted("content-service", targets(Map.of("game-service", Set.of("game-identity:decision:read"))));
        assertAccepted("event-service", targets(Map.of("game-service", Set.of("game-identity:decision:read"))));
        assertAccepted("lfp-service", targets(Map.of("game-service", Set.of("game-identity:decision:read"))));
        assertAccepted("game-service", targets(Map.of("event-service", game, "lfp-service", game)));
        assertRejected("lfp-service", targets(Map.of("game-service", Set.of("game-identity:decision:read", "account:erase"))),
                "targets.game-service");
        // Silme kapsamı hiçbir hedefte verilemez; bilinmeyen kimlik kapsamı açılmaz.
        assertRejected("content-service", targets(Map.of("game-service", Set.of("game-identity:decision:read", "account:erase"))),
                "targets.game-service");
        assertRejected("game-service", targets(Map.of("library-service", Set.of("game-identity:admin"))),
                "targets.library-service");
    }

    /** Yalnız hedef kapsamlı istemci (Auth'a kapsamı yok). */
    private static ServiceClientProperties.Client targets(Map<String, Set<String>> targets) {
        return new ServiceClientProperties.Client(STRONG_SECRET, Set.of(), targets);
    }

    /** İstemci kaydının açılış denetiminden geçtiğini doğrular. */
    private static void assertAccepted(String id, ServiceClientProperties.Client client) {
        ServiceClientProperties properties = properties(id, client);
        assertThatCode(() -> new ServiceClientConfig(properties)).doesNotThrowAnyException();
    }

    /** İstemci kaydının açılışta verilen mesaj parçasıyla reddedildiğini doğrular. */
    private static void assertRejected(String id, ServiceClientProperties.Client client, String messagePart) {
        ServiceClientProperties properties = properties(id, client);
        assertThatThrownBy(() -> new ServiceClientConfig(properties))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(messagePart);
    }

    /** Tek istemcili ayar nesnesi kurar. */
    private static ServiceClientProperties properties(String id, ServiceClientProperties.Client client) {
        return new ServiceClientProperties(Map.of(id, client));
    }
}
