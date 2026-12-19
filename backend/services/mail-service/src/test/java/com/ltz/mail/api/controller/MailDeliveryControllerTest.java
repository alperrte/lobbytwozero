package com.ltz.mail.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.mail.IntegrationTestSupport;
import com.ltz.mail.domain.enums.SecurityNotificationType;
import com.nimbusds.jwt.JWTClaimsSet;

import jakarta.servlet.http.Cookie;

/** Auth'un kullandığı gönderim uçlarının entegrasyon testleri: kuyruğa yazma, idempotency, doğrulama ve güvenlik. */
class MailDeliveryControllerTest extends IntegrationTestSupport {

    private static final String EMAIL = "kerem@example.com";

    /** Verilen yola JSON gövdeli POST atar; yetki başlığı {@code null} ise eklenmez. */
    private ResultActions postJson(String path, String authorization, String body) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return mockMvc.perform(request);
    }

    /** Sabit adres ve kodla doğrulama kodu isteği atar. */
    private ResultActions postCode(UUID account, UUID key, String authorization) throws Exception {
        return postJson(InternalApiPaths.VERIFICATION_CODES, authorization, verificationBody(key, account, EMAIL, "123456"));
    }

    /** Kod isteği kuyruğa şifreli yazılır, adres maskelenir, kod kayıtta düz görünmez. */
    @Test
    void verificationCodeIsQueuedEncryptedAndMasked() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();

        postCode(account, key, bearer(account, MAIL_SEND_SCOPE)).andExpect(status().isAccepted());

        Map<String, Object> row = messageByKey(key);
        assertThat(row).containsEntry("status", "PENDING").containsEntry("type", "EMAIL_VERIFICATION")
                .containsEntry("recipient_email", EMAIL).containsEntry("recipient_masked", "k***@e***.com")
                .containsEntry("recipient_user_id", account).containsEntry("attempts", 0);
        assertThat(row.get("locale")).isNull();
        byte[] payload = (byte[]) row.get("payload_encrypted");
        assertThat(new String(payload, StandardCharsets.ISO_8859_1)).doesNotContain("123456");
        assertThat((String) row.get("request_hash")).hasSize(64).doesNotContain("123456");
    }

    /** İstekte dil verilirse kayda yazılır. */
    @Test
    void localeIsStoredWhenGiven() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();
        String body = verificationBody(key, account, EMAIL, "654321").replace("}", ",\"locale\":\"en\"}");

        postJson(InternalApiPaths.VERIFICATION_CODES, bearer(account, MAIL_SEND_SCOPE), body)
                .andExpect(status().isAccepted());

        assertThat(messageByKey(key)).containsEntry("locale", "en");
    }

    /** Parola sıfırlama ve hesap silme onayı bağlantıları doğru türle kuyruğa girer. */
    @Test
    void passwordResetAndDeletionLinksAreQueued() throws Exception {
        UUID account = newAccount();
        UUID resetKey = UUID.randomUUID();
        UUID deletionKey = UUID.randomUUID();

        postJson(InternalApiPaths.PASSWORD_RESETS, bearer(account, MAIL_SEND_SCOPE),
                resetBody(resetKey, account, EMAIL, RESET_LINK)).andExpect(status().isAccepted());
        String deletion = resetBody(deletionKey, account, EMAIL, RESET_LINK).replace("resetLink", "confirmationLink");
        postJson(InternalApiPaths.ACCOUNT_DELETIONS, bearer(account, MAIL_SEND_SCOPE), deletion)
                .andExpect(status().isAccepted());

        assertThat(messageByKey(resetKey)).containsEntry("type", "PASSWORD_RESET_LINK");
        assertThat(messageByKey(deletionKey)).containsEntry("type", "ACCOUNT_DELETION_CONFIRMATION");
    }

    /** Her güvenlik bildirimi türü kabul edilir ve karşılık gelen e-posta türüyle kaydedilir. */
    @Test
    void everySecurityNotificationTypeIsQueued() throws Exception {
        UUID account = newAccount();
        for (SecurityNotificationType type : SecurityNotificationType.values()) {
            UUID key = UUID.randomUUID();
            postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE),
                    notificationBody(key, account, EMAIL, type.name())).andExpect(status().isAccepted());
            assertThat(messageByKey(key)).containsEntry("type", type.mailType().name());
        }
        assertThat(messageCount()).isEqualTo(SecurityNotificationType.values().length);
    }

    /** 2FA, kurtarma kodu ve harici hesap türleri Auth sözleşmesindeki adlarla kabul edilir. */
    @Test
    void accountTakeoverNotificationTypesFollowTheAuthContractNames() throws Exception {
        UUID account = newAccount();
        for (String name : List.of("TWO_FACTOR_ENABLED", "TWO_FACTOR_DISABLED", "RECOVERY_CODE_USED",
                "EXTERNAL_IDENTITY_LINKED")) {
            UUID key = UUID.randomUUID();
            postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE),
                    notificationBody(key, account, EMAIL, name)).andExpect(status().isAccepted());
            assertThat(messageByKey(key)).containsEntry("type", name).containsEntry("status", "PENDING");
        }
        assertThat(messageCount()).isEqualTo(4);
    }

    /** {@code WELCOME} bildirimi diğer bildirimler gibi kuyruğa girer. */
    @Test
    void welcomeNotificationIsAcceptedAndQueuedLikeAnyNotification() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();

        postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE),
                notificationBody(key, account, EMAIL, "WELCOME")).andExpect(status().isAccepted());

        assertThat(messageByKey(key)).containsEntry("type", "WELCOME").containsEntry("status", "PENDING");
    }

    /** Silme iptali ve şüpheli giriş türleri Auth sözleşmesindeki adlarla kabul edilir. */
    @Test
    void deletionCancelledAndSuspiciousLoginFollowTheAuthContractNames() throws Exception {
        UUID account = newAccount();
        for (String name : List.of("ACCOUNT_DELETION_CANCELLED", "SUSPICIOUS_LOGIN")) {
            UUID key = UUID.randomUUID();
            postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE),
                    notificationBody(key, account, EMAIL, name)).andExpect(status().isAccepted());
            assertThat(messageByKey(key)).containsEntry("type", name).containsEntry("status", "PENDING");
        }
        assertThat(messageCount()).isEqualTo(2);
    }

    /** Bilinmeyen ya da küçük harfli bildirim türü {@code 400} alır. */
    @Test
    void unknownNotificationTypeIsRejected() throws Exception {
        UUID account = newAccount();

        for (String name : List.of("suspicious_login", "welcome", "two_factor_enabled", "UNKNOWN")) {
            postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE),
                    notificationBody(UUID.randomUUID(), account, EMAIL, name)).andExpect(status().isBadRequest());
        }
        assertThat(messageCount()).isZero();
    }

    /** Gelecekteki olay zamanı {@code INVALID_OCCURRED_AT} ile reddedilir. */
    @Test
    void futureOccurredAtIsRejected() throws Exception {
        UUID account = newAccount();
        String body = notificationBody(UUID.randomUUID(), account, EMAIL, "PASSWORD_CHANGED")
                .replaceAll("\"occurredAt\":\"[^\"]+\"", "\"occurredAt\":\"" + Instant.now().plusSeconds(3600) + "\"");

        postJson(InternalApiPaths.SECURITY_NOTIFICATIONS, bearer(account, MAIL_SEND_SCOPE), body)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_OCCURRED_AT"));
        assertThat(messageCount()).isZero();
    }

    /** Aynı anahtar ve aynı içerik iki kez gelirse tek kayıt oluşur. */
    @Test
    void sameKeyAndSameContentIsAcceptedOnceAndQueuedOnce() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();

        postCode(account, key, bearer(account, MAIL_SEND_SCOPE)).andExpect(status().isAccepted());
        postCode(account, key, bearer(account, MAIL_SEND_SCOPE)).andExpect(status().isAccepted());

        assertThat(messageCount()).isEqualTo(1);
    }

    /** Auth dili her denemede yeniden çözer; dil farkı aynı isteğin tekrarını çakışmaya çevirmemeli. */
    @Test
    void retryWithAnotherLocaleIsTheSameRequestAndKeepsTheFirstLocale() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();
        String body = verificationBody(key, account, EMAIL, "123456");

        postJson(InternalApiPaths.VERIFICATION_CODES, bearer(account, MAIL_SEND_SCOPE),
                body.replace("}", ",\"locale\":\"en\"}")).andExpect(status().isAccepted());
        postJson(InternalApiPaths.VERIFICATION_CODES, bearer(account, MAIL_SEND_SCOPE), body)
                .andExpect(status().isAccepted());

        assertThat(messageCount()).isEqualTo(1);
        assertThat(messageByKey(key)).containsEntry("locale", "en");
    }

    /** Aynı anahtar farklı içerikle gelirse {@code 409} döner. */
    @Test
    void sameKeyWithDifferentContentIsAConflict() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();
        postCode(account, key, bearer(account, MAIL_SEND_SCOPE)).andExpect(status().isAccepted());

        postJson(InternalApiPaths.VERIFICATION_CODES, bearer(account, MAIL_SEND_SCOPE),
                verificationBody(key, account, EMAIL, "999999"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        assertThat(messageCount()).isEqualTo(1);
    }

    /** Aynı anahtarla eşzamanlı 8 istekten tek e-posta kaydı çıkar. */
    @Test
    void concurrentRequestsWithTheSameKeyQueueOneMail() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();
        String authorization = bearer(account, MAIL_SEND_SCOPE);
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                calls.add(() -> postCode(account, key, authorization).andReturn().getResponse().getStatus());
            }
            for (Future<Integer> result : pool.invokeAll(calls)) {
                assertThat(result.get()).isEqualTo(202);
            }
        }
        assertThat(messageCount()).isEqualTo(1);
    }

    /** İzinsiz host, {@code http}, kullanıcı bilgisi içeren ve bozuk bağlantılar reddedilir. */
    @Test
    void linksOutsideThePolicyAreRejected() throws Exception {
        UUID account = newAccount();
        for (String link : List.of("https://evil.example/reset", "http://" + ALLOWED_LINK_HOST + "/reset",
                "https://user@" + ALLOWED_LINK_HOST + "/reset", "javascript:alert(1)", "not a url")) {
            postJson(InternalApiPaths.PASSWORD_RESETS, bearer(account, MAIL_SEND_SCOPE),
                    resetBody(UUID.randomUUID(), account, EMAIL, link))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LINK"));
        }
        assertThat(messageCount()).isZero();
    }

    /** Geçersiz gövdeler {@code 400} alır ve kuyruğa hiçbir şey yazılmaz. */
    @Test
    void invalidBodiesAreRejectedWithoutEchoingValues() throws Exception {
        UUID account = newAccount();
        String authorization = bearer(account, MAIL_SEND_SCOPE);
        String badCode = verificationBody(UUID.randomUUID(), account, EMAIL, "12345");
        String badEmail = verificationBody(UUID.randomUUID(), account, "not-an-email", "123456");
        String badLocale = verificationBody(UUID.randomUUID(), account, EMAIL, "123456")
                .replace("}", ",\"locale\":\"de\"}");

        for (String body : List.of(badCode, badEmail, badLocale)) {
            postJson(InternalApiPaths.VERIFICATION_CODES, authorization, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        String unknownField = verificationBody(UUID.randomUUID(), account, EMAIL, "123456")
                .replace("}", ",\"role\":\"ADMIN\"}");
        postJson(InternalApiPaths.VERIFICATION_CODES, authorization, unknownField).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        postJson(InternalApiPaths.VERIFICATION_CODES, authorization, "{not json").andExpect(status().isBadRequest());
        assertThat(messageCount()).isZero();
    }

    /** Boyut sınırını aşan gövde {@code 413} alır. */
    @Test
    void oversizedBodyIsRejected() throws Exception {
        UUID account = newAccount();

        postJson(InternalApiPaths.VERIFICATION_CODES, bearer(account, MAIL_SEND_SCOPE), "x".repeat(20_000))
                .andExpect(status().isContentTooLarge()).andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
    }

    /**
     * Süresi dolmuş, fazla uzun ömürlü, yanlış audience/issuer/subject'li ve kullanıcı token'lı istekler reddedilir.
     */
    @Test
    void requestsWithoutAValidServiceTokenAreRejected() throws Exception {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();
        Date past = Date.from(Instant.now().minusSeconds(300));
        Date farFuture = Date.from(Instant.now().plusSeconds(600));
        UnaryOperator<JWTClaimsSet.Builder> expired = claims -> claims.issueTime(past).expirationTime(past);
        UnaryOperator<JWTClaimsSet.Builder> tooLong = claims -> claims.expirationTime(farFuture);
        List<String> rejected = List.of(
                serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.audience("user-service")),
                serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.subject("svc:unknown-service")),
                serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.issuer("someone-else")),
                serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.issueTime(null)),
                serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.jwtID(null)),
                serviceToken(account, MAIL_SEND_SCOPE, expired),
                serviceToken(account, MAIL_SEND_SCOPE, tooLong),
                userAccessToken(account));

        // Bearer başlığı yoksa CSRF filtresi isteği 403 ile durdurur; başlık varsa (geçersiz token) 401 döner.
        postCode(account, key, null).andExpect(status().isForbidden());
        for (String token : rejected) {
            postCode(account, key, "Bearer " + token).andExpect(status().isUnauthorized());
        }
        postCode(account, key, "Bearer not-a-jwt").andExpect(status().isUnauthorized());
        assertThat(messageCount()).isZero();
    }

    /** Her uç kendi kapsamını ister; başka kapsamlı token {@code 403} alır. */
    @Test
    void scopeIsRequiredPerEndpoint() throws Exception {
        UUID account = newAccount();

        postCode(account, UUID.randomUUID(), bearer(account, ERASE_SCOPE)).andExpect(status().isForbidden());
        postCode(account, UUID.randomUUID(), bearer(account, "events:ingest")).andExpect(status().isForbidden());
        assertThat(messageCount()).isZero();
    }

    /** Başka hesaba ait ya da hesap claim'i olmayan token {@code 403} alır. */
    @Test
    void tokenBoundToAnotherAccountIsForbidden() throws Exception {
        UUID account = newAccount();

        postCode(account, UUID.randomUUID(), bearer(newAccount(), MAIL_SEND_SCOPE)).andExpect(status().isForbidden());
        postCode(account, UUID.randomUUID(),
                "Bearer " + serviceToken(account, MAIL_SEND_SCOPE, claims -> claims.claim("account_id", null)))
                .andExpect(status().isForbidden());
        assertThat(messageCount()).isZero();
    }

    /** CSRF koruması kapalı değildir; çerez kimlik sayılmaz. */
    @Test
    void csrfProtectionIsNeverDisabledAndIdentityIsNeverReadFromCookies() throws Exception {
        UUID account = newAccount();

        // Muafiyet yok: Bearer başlığı olmayan istek (sahte çerezlerle bile) CSRF filtresinde 403 alır.
        mockMvc.perform(post(InternalApiPaths.VERIFICATION_CODES).contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie("JSESSIONID", "forged"), new Cookie("XSRF-TOKEN", "forged"))
                .content(verificationBody(UUID.randomUUID(), account, EMAIL, "123456")))
                .andExpect(status().isForbidden());
        // /internal dışında da aynı: durum değiştiren istek belirteçsiz 403 alır.
        mockMvc.perform(post("/api/v1/mail/messages").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        assertThat(messageCount()).isZero();
    }

    /** Geçerli token yalnız {@code Authorization} başlığında kabul edilir; sorgu, form ve çerezden okunmaz. */
    @Test
    void validServiceTokenIsAcceptedOnlyFromTheAuthorizationHeader() throws Exception {
        UUID account = newAccount();
        String token = bearer(account, MAIL_SEND_SCOPE).substring("Bearer ".length());
        String body = verificationBody(UUID.randomUUID(), account, EMAIL, "123456");

        // Aynı geçerli token sorgu parametresi, form gövdesi ya da çerezle gelirse kimlik sayılmaz (CSRF'de 403).
        mockMvc.perform(post(InternalApiPaths.VERIFICATION_CODES + "?access_token=" + token)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post(InternalApiPaths.VERIFICATION_CODES).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("access_token", token)).andExpect(status().isForbidden());
        mockMvc.perform(post(InternalApiPaths.VERIFICATION_CODES).contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie("access_token", token), new Cookie("Authorization", "Bearer " + token))
                .content(body)).andExpect(status().isForbidden());
        assertThat(messageCount()).isZero();

        postCode(account, UUID.randomUUID(), "Bearer " + token).andExpect(status().isAccepted());
    }

    /** Sağlık ucu dışında dışarıya açık hiçbir uç yoktur. */
    @Test
    void nothingElseIsExposed() throws Exception {
        mockMvc.perform(get("/api/v1/mail/messages")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/v1/mail/verification-codes").header(HttpHeaders.AUTHORIZATION,
                bearer(newAccount(), MAIL_SEND_SCOPE))).andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }
}
