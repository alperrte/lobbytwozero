package com.ltz.auth.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.ltz.auth.IntegrationTestSupport;
import com.ltz.auth.infrastructure.security.JwtSigningKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * Servisler arası olay girişi: servis istemcileri yalnız kendilerine tanımlı (hedef, kapsam) çiftleri için token alır.
 * Kimseye varsayılan imtiyaz yoktur; hedef servise bağlı token Auth'un iç uçlarında geçmez.
 */
class ServiceAudienceTokenTest extends IntegrationTestSupport {

    @Autowired
    private JwtSigningKey signingKey;

    /** Social, community için yalnız olay girişi kapsamlı, hedefe bağlı kısa ömürlü token alır. */
    @Test
    void socialCommunityIcinOlayGirisiTokeniAlirKapsamHedefeBaglidir() throws Exception {
        String body = tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "community-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("events:ingest"))
                .andReturn().getResponse().getContentAsString();

        SignedJWT jwt = SignedJWT.parse(JsonPath.read(body, "$.accessToken"));
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(jwt.getHeader().getType().getType()).isEqualTo("svc+jwt");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(signingKey.keyId());
        assertThat(claims.getAudience()).containsExactly("community-service");
        assertThat(claims.getSubject()).isEqualTo("svc:social-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("events:ingest");
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime()).isEqualTo(60_000L);
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");
    }

    /** Community, admin ve notification için; admin de community için token alır. */
    @Test
    void communityAdminVeNotificationIcinAdminCommunityIcinTokenAlir() throws Exception {
        assertThat(audienceOf(tokenRequest("community-service", COMMUNITY_CLIENT_SECRET, "admin-service")))
                .containsExactly("admin-service");
        assertThat(audienceOf(tokenRequest("community-service", COMMUNITY_CLIENT_SECRET, "notification-service")))
                .containsExactly("notification-service");
        assertThat(audienceOf(tokenRequest("admin-service", ADMIN_CLIENT_SECRET, "community-service")))
                .containsExactly("community-service");
    }

    /** Event yalnız notification için olay girişi token'ı alır. */
    @Test
    void eventNotificationIcinYalnizOlayGirisiTokeniAlir() throws Exception {
        String body = tokenRequest("event-service", EVENT_CLIENT_SECRET, "notification-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("events:ingest"))
                .andReturn().getResponse().getContentAsString();

        SignedJWT jwt = SignedJWT.parse(JsonPath.read(body, "$.accessToken"));
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(jwt.getHeader().getType().getType()).isEqualTo("svc+jwt");
        assertThat(claims.getAudience()).containsExactly("notification-service");
        assertThat(claims.getSubject()).isEqualTo("svc:event-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("events:ingest");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");

        // Event'e başka hedef açılmadı; tanımsız servis Notification token'ı alamaz; başkasının anahtarı geçmez.
        tokenRequest("event-service", EVENT_CLIENT_SECRET, "community-service").andExpect(status().isForbidden());
        tokenRequest("event-service", EVENT_CLIENT_SECRET, "auth-service").andExpect(status().isForbidden());
        tokenRequest("event-service", EVENT_CLIENT_SECRET, null).andExpect(status().isForbidden());
        tokenRequest("lfp-service", LFP_CLIENT_SECRET, "notification-service").andExpect(status().isForbidden());
        tokenRequest("event-service", CONTENT_CLIENT_SECRET, "notification-service").andExpect(status().isUnauthorized());
    }

    /** Haber bildirimleri (2026-12-19): content-service Notification'a yalnız olay girişi kapsamıyla erişir; başka hedef açılmadı. */
    @Test
    void contentNotificationIcinYalnizOlayGirisiTokeniAlir() throws Exception {
        String body = tokenRequest("content-service", CONTENT_CLIENT_SECRET, "notification-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("events:ingest"))
                .andReturn().getResponse().getContentAsString();

        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("notification-service");
        assertThat(claims.getSubject()).isEqualTo("svc:content-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("events:ingest");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");

        tokenRequest("content-service", CONTENT_CLIENT_SECRET, "community-service").andExpect(status().isForbidden());
        // Haber raporları (2026-12-20): Admin'e yalnız olay girişi; Admin de Content'e yalnız olay girişiyle karar iletir.
        tokenRequest("content-service", CONTENT_CLIENT_SECRET, "admin-service").andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("events:ingest"));
        tokenRequest("admin-service", ADMIN_CLIENT_SECRET, "content-service").andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("events:ingest"));
        tokenRequest("content-service", CONTENT_CLIENT_SECRET, "auth-service").andExpect(status().isForbidden());
        tokenRequest("content-service", EVENT_CLIENT_SECRET, "notification-service").andExpect(status().isUnauthorized());
    }

    /** Messaging ve LFP yalnız social için engel sorgusu token'ı alır. */
    @Test
    void messagingVeLfpYalnizSocialIcinEngelSorgusuTokeniAlir() throws Exception {
        String body = tokenRequest("messaging-service", MESSAGING_CLIENT_SECRET, "social-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("blocks:check"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("social-service");
        assertThat(claims.getSubject()).isEqualTo("svc:messaging-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("blocks:check");
        assertThat(audienceOf(tokenRequest("lfp-service", LFP_CLIENT_SECRET, "social-service")))
                .containsExactly("social-service");

        // Kapsam yalnız o hedefe bağlıdır: başka hedef, Auth ve olay girişi verilmez.
        tokenRequest("messaging-service", MESSAGING_CLIENT_SECRET, "community-service").andExpect(status().isForbidden());
        tokenRequest("lfp-service", LFP_CLIENT_SECRET, "notification-service").andExpect(status().isForbidden());
        tokenRequest("lfp-service", LFP_CLIENT_SECRET, "auth-service").andExpect(status().isForbidden());
        tokenRequest("messaging-service", MESSAGING_CLIENT_SECRET, null).andExpect(status().isForbidden());
        // Social kendisine engel sorgusu token'ı alamaz; başkasının anahtarı da geçmez.
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "social-service").andExpect(status().isForbidden());
        tokenRequest("lfp-service", MESSAGING_CLIENT_SECRET, "social-service").andExpect(status().isUnauthorized());
    }

    /** user-service'e hangi istemcinin hangi kapsamla gidebileceğini doğrular. */
    @Test
    void userServiceIcinGizlilikKarariVeOzetOlayiTokenleriIzinListesinedir() throws Exception {
        // REQ-04: hangi istemci user-service'e hangi kapsamla gidebilir. Kullanıcı bağı (account_id) hiçbirinde yok.
        for (Object[] pair : new Object[][] {
                {"social-service", SOCIAL_CLIENT_SECRET, "events:ingest privacy:read users:status:read"},
                {"library-service", LIBRARY_CLIENT_SECRET, "events:ingest privacy:read"},
                {"hardware-service", HARDWARE_CLIENT_SECRET, "privacy:read"},
                {"review-service", REVIEW_CLIENT_SECRET, "events:ingest"},
                {"messaging-service", MESSAGING_CLIENT_SECRET, "users:status:read"}}) {
            String body = tokenRequest((String) pair[0], (String) pair[1], "user-service")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value(pair[2]))
                    .andReturn().getResponse().getContentAsString();
            JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
            assertThat(claims.getAudience()).containsExactly("user-service");
            assertThat(claims.getSubject()).isEqualTo("svc:" + pair[0]);
            assertThat(claims.getStringClaim("scope")).isEqualTo(pair[2]);
            assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");
        }

        // Kapsam hedefe ve çifte bağlıdır: review gizlilik kararı alamaz, hardware olay yazamaz.
        tokenRequest("library-service", LIBRARY_CLIENT_SECRET, "social-service").andExpect(status().isForbidden());
        tokenRequest("library-service", LIBRARY_CLIENT_SECRET, null).andExpect(status().isForbidden());
        tokenRequest("review-service", REVIEW_CLIENT_SECRET, "social-service").andExpect(status().isForbidden());
        tokenRequest("hardware-service", HARDWARE_CLIENT_SECRET, "community-service").andExpect(status().isForbidden());
        // User kimseyi çağırmaz: istemcisi yoktur, kimlik bilgisi tanınmaz.
        tokenRequest("user-service", LIBRARY_CLIENT_SECRET, "social-service").andExpect(status().isUnauthorized());
        // Başkalarının yetkisi genişlemedi: messaging yalnız blocks:check alır.
        tokenRequest("messaging-service", MESSAGING_CLIENT_SECRET, "social-service")
                .andExpect(jsonPath("$.scope").value("blocks:check"));
        // users:status:read yalnız messaging ve social'a verilir: library, hardware ve review alamaz; lfp user-service'e hiç token alamaz.
        for (Object[] other : new Object[][] {{"library-service", LIBRARY_CLIENT_SECRET},
                {"hardware-service", HARDWARE_CLIENT_SECRET}, {"review-service", REVIEW_CLIENT_SECRET}}) {
            String body = tokenRequest((String) other[0], (String) other[1], "user-service")
                    .andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<String>read(body, "$.scope")).doesNotContain("users:status:read");
        }
        tokenRequest("lfp-service", LFP_CLIENT_SECRET, "user-service").andExpect(status().isForbidden());
        tokenRequest("messaging-service", MESSAGING_CLIENT_SECRET, "community-service").andExpect(status().isForbidden());
    }

    /** Mail yalnız auth için iletişim bilgisi okuma token'ı alır; diğer hedefler yasaktır. */
    @Test
    void mailServiceYalnizAuthIcinIletisimOkumaTokeniAlirDigerHedeflerYasak() throws Exception {
        String body = tokenRequest("mail-service", MAIL_CLIENT_SECRET, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("account:contact:read")).andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("auth-service");
        assertThat(claims.getSubject()).isEqualTo("svc:mail-service");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");
        tokenRequest("mail-service", MAIL_CLIENT_SECRET, "user-service").andExpect(status().isForbidden());
        tokenRequest("mail-service", MAIL_CLIENT_SECRET, "mail-service").andExpect(status().isForbidden());
        // Başka istemci Auth kapsamında contact alamaz.
        assertThat(JsonPath.<String>read(tokenRequest("admin-service", ADMIN_CLIENT_SECRET, null)
                .andReturn().getResponse().getContentAsString(), "$.scope")).doesNotContain("contact");
    }

    /** mail:notify kapsamı yalnız tanımlı istemcilere verilir; tanımsız istemci 403 alır. */
    @Test
    void mailNotifyHedefiTanimliIstemciAudMailServiceTokeniAlirTanimsizIstemci403() throws Exception {
        String body = tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "mail-service").andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("mail:notify")).andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("mail-service");
        assertThat(claims.getSubject()).isEqualTo("svc:social-service");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");
        tokenRequest("library-service", LIBRARY_CLIENT_SECRET, "mail-service").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SERVICE_AUDIENCE_FORBIDDEN"));
    }

    /** Game, review için yalnız tanımlı okuma ve kimlik kapsamlarını alır; token kullanıcı bağı taşımaz. */
    @Test
    void gameYalnizReviewIcinPuanOzetiOkumaTokeniAlirKullaniciBagiTasimaz() throws Exception {
        String body = tokenRequest("game-service", GAME_CLIENT_SECRET, "review-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("game-identity:finalize game-identity:prepare game-identity:read game-references:read rating-summaries:read"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("review-service");
        assertThat(claims.getSubject()).isEqualTo("svc:game-service");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");

        // Yalnız okuma: Game ne olay yazabilir ne de başka hedefe token alabilir.
        tokenRequest("game-service", GAME_CLIENT_SECRET, "admin-service").andExpect(status().isForbidden());
        tokenRequest("game-service", GAME_CLIENT_SECRET, "user-service").andExpect(status().isForbidden());
        tokenRequest("game-service", GAME_CLIENT_SECRET, null).andExpect(status().isForbidden());
        // Review'a yalnız bu çift açık: user-service'e giden review istemcisi özet okuma kapsamı alamaz.
        tokenRequest("review-service", REVIEW_CLIENT_SECRET, "review-service").andExpect(status().isForbidden());
    }

    /** Game, library için token alır; diğer istemcilerin yetkisi genişlemez. */
    @Test
    void gameLibraryIcinYalnizReferansKontroluTokeniAlirDigerIstemcilerAlamaz() throws Exception {
        String body = tokenRequest("game-service", GAME_CLIENT_SECRET, "library-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("game-identity:finalize game-identity:prepare game-identity:read game-references:read"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("library-service");
        assertThat(claims.getSubject()).isEqualTo("svc:game-service");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");

        // Başkalarının yetkisi genişlemedi: kapsam yalnız game-service'e tanımlıdır.
        tokenRequest("review-service", REVIEW_CLIENT_SECRET, "library-service").andExpect(status().isForbidden());
        tokenRequest("recommendation-service", RECOMMENDATION_CLIENT_SECRET, "review-service").andExpect(status().isForbidden());
    }

    /** Game altı katılımcıya kimlik kapsamlı token alır; katılımcılar Game'den yalnız karar okur. */
    @Test
    void gameAltiKatilimciyaKimlikKapsamlariylaTokenAlirKatilimcilarYalnizKararOkur() throws Exception {
        for (String participant : new String[] {"library-service", "review-service", "community-service", "content-service",
                "event-service", "lfp-service"}) {
            String body = tokenRequest("game-service", GAME_CLIENT_SECRET, participant).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
            assertThat(claims.getAudience()).containsExactly(participant);
            assertThat(claims.getSubject()).isEqualTo("svc:game-service");
            assertThat(claims.getStringClaim("scope")).contains("game-identity:prepare", "game-identity:finalize",
                    "game-identity:read").doesNotContain("decision");
            assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr", "account_id");
        }
        Object[][] participants = {{"library-service", LIBRARY_CLIENT_SECRET}, {"review-service", REVIEW_CLIENT_SECRET},
                {"event-service", EVENT_CLIENT_SECRET}, {"lfp-service", LFP_CLIENT_SECRET}, {"content-service", CONTENT_CLIENT_SECRET},
                {"community-service", COMMUNITY_CLIENT_SECRET}};
        for (Object[] participant : participants) {
            String client = (String) participant[0];
            String secret = (String) participant[1];
            String body = tokenRequest(client, secret, "game-service").andExpect(status().isOk())
                    .andExpect(jsonPath("$.scope").value("game-identity:decision:read")).andReturn().getResponse().getContentAsString();
            JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
            assertThat(claims.getAudience()).containsExactly("game-service");
            assertThat(claims.getSubject()).isEqualTo("svc:" + client);
            // Katılımcılar birbirine ve Game dışına kimlik kapsamı alamaz.
            tokenRequest(client, secret, client).andExpect(status().isForbidden());
            tokenRequest(client, secret, "event-service".equals(client) ? "lfp-service" : "event-service").andExpect(status().isForbidden());
        }
        // Başkasının anahtarı geçmez; Performance için istemci tanımı yoktur.
        tokenRequest("event-service", LFP_CLIENT_SECRET, "game-service").andExpect(status().isUnauthorized());
        tokenRequest("performance-service", GAME_CLIENT_SECRET, "game-service").andExpect(status().isUnauthorized());
    }

    /** Hardware, performance cihaz doğrulama token'ını yalnız aktif tek hesaba bağlı alır. */
    @Test
    void hardwarePerformanceIcinCihazDogrulamaTokeniniYalnizAktifTekHesabaBagliAlir() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        String body = postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"hardware-service\",\"clientSecret\":\"%s\",\"audience\":\"performance-service\",\"accountId\":\"%s\"}"
                        .formatted(HARDWARE_CLIENT_SECRET, account))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("devices:verify summary:read"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("performance-service");
        assertThat(claims.getSubject()).isEqualTo("svc:hardware-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("devices:verify summary:read");
        assertThat(claims.getStringClaim("account_id")).isEqualTo(account.toString());
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr");

        // Hesapsız istek, olmayan hesap ve askıdaki hesap reddedilir; user-service'e giden token hesaba bağlı değildir.
        tokenRequest("hardware-service", HARDWARE_CLIENT_SECRET, "performance-service")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
        postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"hardware-service\",\"clientSecret\":\"%s\",\"audience\":\"performance-service\",\"accountId\":\"%s\"}"
                        .formatted(HARDWARE_CLIENT_SECRET, UUID.randomUUID()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
        tokenRequest("hardware-service", HARDWARE_CLIENT_SECRET, "user-service").andExpect(status().isOk());
        // Başka istemciler Performance'a cihaz doğrulama için token alamaz.
        tokenRequest("library-service", LIBRARY_CLIENT_SECRET, "performance-service").andExpect(status().isForbidden());
        // GAME-26: Performance kapsam dışıdır; Game'in Performance hedefi ve Performance istemcisi yoktur.
        tokenRequest("game-service", GAME_CLIENT_SECRET, "performance-service").andExpect(status().isForbidden());
    }

    /** Recommendation sinyal token'ını yalnız aktif tek hesaba bağlı alır. */
    @Test
    void recommendationYalnizAktifTekHesabaBagliSinyalTokeniAlir() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        String body = boundTokenRequest(account.toString())
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("signals:read"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("library-service");
        assertThat(claims.getSubject()).isEqualTo("svc:recommendation-service");
        assertThat(claims.getStringClaim("account_id")).isEqualTo(account.toString());
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime()).isEqualTo(60_000L);
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr");

        // Hesapsız istek, olmayan hesap, bozuk kimlik ve hesaba bağlı olmayan hedefe hesap eklemek reddedilir.
        tokenRequest("recommendation-service", RECOMMENDATION_CLIENT_SECRET, "library-service")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
        boundTokenRequest(UUID.randomUUID().toString())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
        boundTokenRequest("hesap-degil").andExpect(status().isBadRequest());
        postJson("/internal/v1/service-tokens", "{\"clientId\":\"social-service\",\"clientSecret\":\"%s\",\"audience\":\"community-service\",\"accountId\":\"%s\"}"
                .formatted(SOCIAL_CLIENT_SECRET, account))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
        // user-service hedefi (aday keşfi) hesaba bağlıdır: hesapsız istek reddedilir.
        tokenRequest("recommendation-service", RECOMMENDATION_CLIENT_SECRET, "user-service")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
    }


    /** Recommendation aday keşfi token'ını tek hesaba bağlı alır. */
    @Test
    void recommendationAdayKesfiTokeniniTekHesabaBagliAlir() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        String body = postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"recommendation-service\",\"clientSecret\":\"%s\",\"audience\":\"user-service\",\"accountId\":\"%s\"}"
                        .formatted(RECOMMENDATION_CLIENT_SECRET, account))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("candidates:read"))
                .andReturn().getResponse().getContentAsString();
        JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
        assertThat(claims.getAudience()).containsExactly("user-service");
        assertThat(claims.getSubject()).isEqualTo("svc:recommendation-service");
        assertThat(claims.getStringClaim("account_id")).isEqualTo(account.toString());
        assertThat(claims.getStringClaim("scope")).isEqualTo("candidates:read");
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr");
        // Hesap yoksa token verilmez; başka istemci (hardware) aday kapsamı alamaz, user-service'e yalnız bağsız privacy:read alır.
        postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"recommendation-service\",\"clientSecret\":\"%s\",\"audience\":\"user-service\",\"accountId\":\"%s\"}"
                        .formatted(RECOMMENDATION_CLIENT_SECRET, UUID.randomUUID()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
        postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"hardware-service\",\"clientSecret\":\"%s\",\"audience\":\"user-service\",\"accountId\":\"%s\"}"
                        .formatted(HARDWARE_CLIENT_SECRET, account))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
    }

    /** Recommendation performans referansını tek hesaba bağlı token'la okur. */
    @Test
    void recommendationPerformanceReferansiniTekHesabaBagliOkur() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        String body = performanceTokenRequest("recommendation-service", RECOMMENDATION_CLIENT_SECRET, account.toString())
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("reference:read"))
                .andReturn().getResponse().getContentAsString();
        SignedJWT token = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken"));
        JWTClaimsSet claims = token.getJWTClaimsSet();
        assertThat(token.getHeader().getType().getType()).isEqualTo("svc+jwt");
        assertThat(token.getHeader().getKeyID()).isEqualTo(signingKey.keyId());
        assertThat(claims.getAudience()).containsExactly("performance-service");
        assertThat(claims.getSubject()).isEqualTo("svc:recommendation-service");
        assertThat(claims.getStringClaim("account_id")).isEqualTo(account.toString());
        assertThat(claims.getStringClaim("scope")).isEqualTo("reference:read");
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getNotBeforeTime()).isNotNull();
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime()).isEqualTo(60_000L);
        assertThat(claims.getClaims()).doesNotContainKeys("roles", "sid", "ver", "amr");
    }

    /** Performans okumasında eksik veya geçersiz hesap ve pasif hesap reddedilir. */
    @Test
    void performanceOkumaKapsamlariEksikGecersizVePasifHesabiReddeder() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        for (String client : List.of("hardware-service", "recommendation-service")) {
            String secret = "hardware-service".equals(client) ? HARDWARE_CLIENT_SECRET : RECOMMENDATION_CLIENT_SECRET;
            tokenRequest(client, secret, "performance-service").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("SERVICE_ACCOUNT_BINDING_INVALID"));
            performanceTokenRequest(client, secret, "not-a-uuid").andExpect(status().isBadRequest());
            performanceTokenRequest(client, secret, UUID.randomUUID().toString()).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
            for (String state : List.of("SUSPENDED", "BANNED", "DISABLED")) {
                jdbc.update("update accounts set status = ? where id = ?", state, account);
                performanceTokenRequest(client, secret, account.toString()).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
            }
        }
    }

    /** Performans okuma izni başka istemciye veya yanlış anahtara verilmez. */
    @Test
    void performanceOkumaIzinleriBaskaIstemciyeVeyaYanlisAnahtaraVerilmez() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        performanceTokenRequest("library-service", LIBRARY_CLIENT_SECRET, account.toString())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_AUDIENCE_FORBIDDEN"));
        // Game'in Performance hedefi yoktur (GAME-26 kapsamı dışı); hesap bağlamak da hedef vermez.
        performanceTokenRequest("game-service", GAME_CLIENT_SECRET, account.toString())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_AUDIENCE_FORBIDDEN"));
        performanceTokenRequest("hardware-service", RECOMMENDATION_CLIENT_SECRET, account.toString())
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CLIENT"));
        performanceTokenRequest("recommendation-service", HARDWARE_CLIENT_SECRET, account.toString())
                .andExpect(status().isUnauthorized());
    }

    /** Askıdaki hesap için sinyal token'ı verilmez. */
    @Test
    void askidakiHesapIcinSinyalTokeniVerilmez() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        jdbc.update("update accounts set status = 'SUSPENDED' where id = ?", account);

        boundTokenRequest(account.toString())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_TARGET_ACCOUNT_UNAVAILABLE"));
    }

    /** İzin listesinde olmayan hedef reddedilir; auth kapsamları sızmaz. */
    @Test
    void izinListesindeOlmayanHedefReddedilirAuthKapsamiSizmaz() throws Exception {
        // social'ın olay yazabildiği hedefler arasında notification vardır (SOC-13); listede olmayan hedef reddedilir.
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "notification-service")
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("events:ingest"));
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "game-service")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SERVICE_AUDIENCE_FORBIDDEN"));
        // Auth'un iç kapsamları yalnız admin-service'te; hedefli istemciler Auth için token alamaz (audience verilmese de).
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "auth-service").andExpect(status().isForbidden());
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, null).andExpect(status().isForbidden());
        tokenRequest("community-service", COMMUNITY_CLIENT_SECRET, "auth-service").andExpect(status().isForbidden());
        // Başka istemcinin gizli anahtarı kimlik doğrulamasında düşer, hedef bilgisi sızmaz.
        tokenRequest("social-service", COMMUNITY_CLIENT_SECRET, "community-service").andExpect(status().isUnauthorized());
        tokenRequest("social-service", "yanlis-anahtar-yanlis-anahtar-yanlis-anahtar", "notification-service")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CLIENT"));
    }

    /** Hedef verilmezse admin eskisi gibi auth için token alır. */
    @Test
    void audienceVerilmezseAdminAuthIcinTokenAlmayaDevamEder() throws Exception {
        assertThat(audienceOf(tokenRequest("admin-service", ADMIN_CLIENT_SECRET, null))).containsExactly("auth-service");
        tokenRequest("admin-service", ADMIN_CLIENT_SECRET, "auth-service").andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("account:read account:role:write account:status:write"));
    }

    /** Geçersiz hedef adı biçimi reddedilir. */
    @Test
    void gecersizAudienceBicimiReddedilir() throws Exception {
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "Community;DROP").andExpect(status().isBadRequest());
        tokenRequest("social-service", SOCIAL_CLIENT_SECRET, "a".repeat(33)).andExpect(status().isBadRequest());
    }

    /** Başka hedefe bağlı token auth'un iç uçlarında geçmez. */
    @Test
    void hedefServiseBagliTokenAuthIcUclarindaGecmez() throws Exception {
        String body = tokenRequest("admin-service", ADMIN_CLIENT_SECRET, "community-service")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + JsonPath.read(body, "$.accessToken");
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        mockMvc.perform(get("/internal/v1/accounts/" + account).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized());
    }

    /** Servis token'larında yaş doğrulama iddiası bulunmaz. */
    @Test
    void servisTokenlarindaYasIddiasiYoktur() throws Exception {
        UUID account = accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        jdbc.update("insert into account_age_verifications (account_id, verified_at, method) "
                + "values (?, now(), 'SELF_DECLARED')", account);

        String plain = performanceTokenRequest("recommendation-service", RECOMMENDATION_CLIENT_SECRET,
                account.toString()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bound = boundTokenRequest(account.toString()).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        for (String body : new String[] {plain, bound}) {
            JWTClaimsSet claims = SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet();
            assertThat(claims.getClaims()).doesNotContainKey("adult_verified");
        }
    }

    /** Yanıttaki token'ın hedef (audience) listesini döner. */
    private List<String> audienceOf(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return SignedJWT.parse(JsonPath.<String>read(body, "$.accessToken")).getJWTClaimsSet().getAudience();
    }

    /** Recommendation'ın library hedefli, hesaba bağlı token isteğini yapar. */
    private ResultActions boundTokenRequest(String accountId) throws Exception {
        return postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"recommendation-service\",\"clientSecret\":\"%s\",\"audience\":\"library-service\",\"accountId\":\"%s\"}"
                        .formatted(RECOMMENDATION_CLIENT_SECRET, accountId));
    }

    /** Performance hedefli, hesaba bağlı token isteği yapar. */
    private ResultActions performanceTokenRequest(String clientId, String secret, String accountId) throws Exception {
        return postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"%s\",\"clientSecret\":\"%s\",\"audience\":\"performance-service\",\"accountId\":\"%s\"}"
                        .formatted(clientId, secret, accountId));
    }

    /** İsteğe bağlı hedefle servis token'ı ister. */
    private ResultActions tokenRequest(String clientId, String secret, String audience) throws Exception {
        String audienceField = audience == null ? "" : ",\"audience\":\"%s\"".formatted(audience);
        return postJson("/internal/v1/service-tokens",
                "{\"clientId\":\"%s\",\"clientSecret\":\"%s\"%s}".formatted(clientId, secret, audienceField));
    }
}
