package com.ltz.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.jayway.jsonpath.JsonPath;
import com.ltz.auth.IntegrationTestSupport;
import com.ltz.auth.RecordingMailPortConfiguration;
import com.ltz.auth.RecordingMailPortConfiguration.RecordingMailPort;
import com.ltz.auth.api.controller.AuthApiPaths;
import com.ltz.auth.domain.enums.AccountStatus;
import com.ltz.auth.domain.enums.AuthEventType;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * AUTH-19 olay çıkışı (transactional outbox): olay iş değişikliğiyle aynı işlemde hedef başına bir satır olarak yazılır,
 * aktarıcı servis token'ıyla teslim eder, başarısız hedef geri çekilmeyle beklemede kalır, teslim edilenler saklama
 * süresi sonunda silinir. Hedefler: {@code community} (gövdeyi yakalayan yerel sunucu) ve {@code lfp} (erişilemez adres).
 */
@Import(RecordingMailPortConfiguration.class)
class AuthEventOutboxTest extends IntegrationTestSupport {

    private static final CapturingServer COMMUNITY = CapturingServer.start();

    @Autowired
    private AuthEventRelay relay;

    @Autowired
    private AccountAdministrationService administration;

    @Autowired
    private RecordingMailPort mailPort;

    @Autowired
    private AuthEventPublisher eventPublisher;

    /** Olay hedeflerini yakalayan sunucu ve erişilemeyen adres olarak ayarlar. */
    @DynamicPropertySource
    static void eventTargets(DynamicPropertyRegistry registry) {
        registry.add("ltz.auth.events.targets", () -> "community,lfp");
        registry.add("ltz.auth.deletion.service-urls.community", COMMUNITY::baseUrl);
        registry.add("ltz.auth.deletion.service-urls.lfp", () -> "http://127.0.0.1:1");
        // Başarısız hedef testte yeniden denenmesin: geri çekilme bir saat.
        registry.add("ltz.auth.events.initial-backoff", () -> "PT1H");
        registry.add("ltz.auth.events.max-backoff", () -> "PT1H");
    }

    /** Yerel sunucuyu kapatır. */
    @AfterAll
    static void stop() {
        COMMUNITY.close();
    }

    // ---- Yazım: iş değişikliğiyle birlikte, hedef başına ----

    /** Durum değişikliği her hedef için ortak eventId'li bir satır yazar. */
    @Test
    void durumDegisikligiHerHedefIcinTekEventIdliSatirYazar() throws Exception {
        UUID account = newActive();

        administration.changeStatus(newActive(), account, AccountStatus.SUSPENDED, "test");

        List<Map<String, Object>> rows = outbox(account);
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(row -> row.get("target")).containsExactly("community", "lfp");
        assertThat(rows).extracting(row -> row.get("event_type")).containsOnly("ACCOUNT_STATUS_CHANGED");
        assertThat(rows).extracting(row -> row.get("payload_value")).containsOnly("SUSPENDED");
        assertThat(rows).extracting(row -> row.get("status")).containsOnly("PENDING");
        assertThat(rows.get(0)).as("aynı olay, ortak eventId").containsEntry("event_id", rows.get(1).get("event_id"));
    }

    /** UserRegistered olayı e-posta doğrulanınca kullanıcı adıyla yazılır. */
    @Test
    void emailDogrulaninceUserRegisteredKullaniciAdiylaYazilir() throws Exception {
        String email = uniqueEmail();
        String username = uniqueUsername();
        register(email, username, VALID_PASSWORD).andExpect(status().isAccepted());
        UUID account = accountId(email);
        assertThat(outbox(account)).as("doğrulanmamış hesap için olay yok").isEmpty();

        confirm(email, mailPort.awaitLatestCode(email, 1)).andExpect(status().isNoContent());

        List<Map<String, Object>> rows = outbox(account);
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(row -> row.get("event_type")).containsOnly("USER_REGISTERED");
        assertThat(rows).extracting(row -> row.get("payload_value")).containsOnly(username);
    }

    /** E-posta değişince olay değersiz yazılır; adres taşınmaz. */
    @Test
    void emailDegisincedeAccountEmailChangedDegersizYazilirAdresTasinmaz() throws Exception {
        UUID account = newActive();
        String bearer = bearerFor(account);
        String newEmail = uniqueEmail();
        mockMvc.perform(post(AuthApiPaths.EMAIL_CHANGE).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newEmail\":\"%s\",\"password\":\"%s\"}".formatted(newEmail, VALID_PASSWORD)))
                .andExpect(status().isAccepted());

        mockMvc.perform(post(AuthApiPaths.EMAIL_CHANGE_CONFIRM).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"%s\"}".formatted(mailPort.awaitLatestCode(newEmail, 1))))
                .andExpect(status().isNoContent());

        List<Map<String, Object>> rows = outbox(account);
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(row -> row.get("event_type")).containsOnly("ACCOUNT_EMAIL_CHANGED");
        assertThat(rows).extracting(row -> row.get("payload_value")).containsOnlyNulls();
    }

    // ---- Teslim ----

    /** Aktarıcı olayı servis token'ıyla teslim eder; hatalı hedef beklemede kalır. */
    @Test
    void aktarimZarfiServisTokeniylaTeslimEderHataliHedefGeriCekilmeylePendingKalir() throws Exception {
        UUID account = newActive();
        administration.changeStatus(newActive(), account, AccountStatus.BANNED, "test");

        relay.processDue();

        Map<String, Object> community = row(account, "community");
        Map<String, Object> lfp = row(account, "lfp");
        assertThat(community).containsEntry("status", "DELIVERED");
        assertThat(lfp).containsEntry("status", "PENDING").containsEntry("attempts", 1)
                .containsEntry("last_error", "EVENT_UNREACHABLE");
        assertThat(((Timestamp) lfp.get("next_attempt_at")).toInstant()).isAfter(Instant.now().plusSeconds(1800));

        CapturingServer.Request request = COMMUNITY.requests().stream()
                .filter(captured -> captured.body().contains(account.toString())).findFirst().orElseThrow();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/internal/events");
        SignedJWT jwt = SignedJWT.parse(request.authorization().substring("Bearer ".length()));
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(jwt.getHeader().getType().getType()).isEqualTo("svc+jwt");
        assertThat(claims.getSubject()).isEqualTo("svc:auth-service");
        assertThat(claims.getAudience()).containsExactly("community-service");
        assertThat(claims.getStringClaim("scope")).isEqualTo("events:ingest");
        assertThat(claims.getStringClaim("account_id")).isEqualTo(account.toString());
        assertThat((String) JsonPath.read(request.body(), "$.eventType")).isEqualTo("AccountStatusChanged");
        assertThat((Integer) JsonPath.read(request.body(), "$.eventVersion")).isEqualTo(1);
        assertThat((String) JsonPath.read(request.body(), "$.producer")).isEqualTo("auth-service");
        assertThat((String) JsonPath.read(request.body(), "$.aggregateId")).isEqualTo(account.toString());
        assertThat((String) JsonPath.read(request.body(), "$.payload.accountId")).isEqualTo(account.toString());
        assertThat((String) JsonPath.read(request.body(), "$.payload.status")).isEqualTo("BANNED");
        assertThat((String) JsonPath.read(request.body(), "$.eventId")).isEqualTo(community.get("event_id").toString());
        assertThat(request.body()).as("kişisel veri taşınmaz").doesNotContain("@").doesNotContain("email");
    }

    /** Community alıcısının uyguladığı kurallar: ömür, zaman alanları, jti ve zarf üreticisi ile token öznesinin eşleşmesi. */
    @Test
    void zarfVeTokenCommunityAliciKurallarinaUyar() throws Exception {
        UUID account = newActive();
        administration.changeStatus(newActive(), account, AccountStatus.SUSPENDED, "test");

        relay.processDue();

        CapturingServer.Request request = COMMUNITY.requests().stream()
                .filter(captured -> captured.body().contains(account.toString())).findFirst().orElseThrow();
        JWTClaimsSet claims = SignedJWT.parse(request.authorization().substring("Bearer ".length())).getJWTClaimsSet();
        assertThat(claims.getIssueTime()).isNotNull();
        assertThat(claims.getNotBeforeTime()).isNotNull();
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime())
                .as("ömür en çok 60 sn").isPositive().isLessThanOrEqualTo(60_000L);
        assertThat(claims.getSubject()).as("token öznesi svc:<zarf üreticisi>")
                .isEqualTo("svc:" + JsonPath.read(request.body(), "$.producer"));
        Map<String, Object> payload = JsonPath.read(request.body(), "$.payload");
        assertThat(payload).containsOnlyKeys("accountId", "status").containsEntry("status", "SUSPENDED");
        assertThat((String) JsonPath.read(request.body(), "$.aggregateId")).isEqualTo(payload.get("accountId"));
    }

    /** User Service sözleşmesi: bağlama {accountId, provider, providerSubject}, kaldırma {accountId, provider} taşır. */
    @Test
    void hariciKimlikOlaylariUserSozlesmesindekiYukuTasir() throws Exception {
        UUID account = newActive();
        String steamId = "76561198000000042";
        eventPublisher.publish(AuthEventType.EXTERNAL_IDENTITY_LINKED, account, "STEAM:" + steamId);
        eventPublisher.publish(AuthEventType.EXTERNAL_IDENTITY_UNLINKED, account, "STEAM");

        relay.processDue();

        List<CapturingServer.Request> bodies = COMMUNITY.requests().stream()
                .filter(captured -> captured.body().contains(account.toString())).toList();
        Map<String, Object> linked = payloadOf(bodies, "ExternalIdentityLinked");
        Map<String, Object> unlinked = payloadOf(bodies, "ExternalIdentityUnlinked");
        assertThat(linked).containsOnlyKeys("accountId", "provider", "providerSubject")
                .containsEntry("accountId", account.toString()).containsEntry("provider", "STEAM")
                .containsEntry("providerSubject", steamId);
        assertThat(unlinked).containsOnlyKeys("accountId", "provider").containsEntry("provider", "STEAM");
        assertThat(bodies).allSatisfy(request -> assertThat(request.body()).doesNotContain("@").doesNotContain("email"));
    }

    /** Verilen türdeki olayın payload alanını döner. */
    private static Map<String, Object> payloadOf(List<CapturingServer.Request> bodies, String eventType) {
        CapturingServer.Request request = bodies.stream()
                .filter(captured -> eventType.equals(JsonPath.read(captured.body(), "$.eventType"))).findFirst().orElseThrow();
        return JsonPath.read(request.body(), "$.payload");
    }

    /** Teslim edilen satırlar saklama süresi sonunda silinir, bekleyenler kalır. */
    @Test
    void teslimEdilenSatirlarSaklamaSuresiSonundaSilinirBekleyenKalir() throws Exception {
        UUID account = newActive();
        administration.changeStatus(newActive(), account, AccountStatus.SUSPENDED, "test");
        relay.processDue();
        jdbc.update("update auth_event_outbox set delivered_at = now() - interval '10 days' "
                + "where account_id = ? and status = 'DELIVERED'", account);

        relay.processDue();

        assertThat(outbox(account)).extracting(row -> row.get("target")).containsExactly("lfp");
    }

    /** Hesap satırı silinince outbox satırları da silinir. */
    @Test
    void hesapSatiriSilinirkenOutboxSatirlariCascadeIleGider() throws Exception {
        UUID account = newActive();
        administration.changeStatus(newActive(), account, AccountStatus.SUSPENDED, "test");
        assertThat(outbox(account)).hasSize(2);

        jdbc.update("delete from security_events where account_id = ?", account);
        jdbc.update("delete from account_status_history where account_id = ?", account);
        jdbc.update("delete from accounts where id = ?", account);

        assertThat(outbox(account)).isEmpty();
    }

    // ---- Yardımcılar ----

    /** Aktif bir test hesabı oluşturur. */
    private UUID newActive() throws Exception {
        return accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
    }

    /** Hesabın outbox satırlarını döner. */
    private List<Map<String, Object>> outbox(UUID account) {
        return jdbc.queryForList("select event_id, target, event_type, payload_value, status, attempts, last_error, "
                + "next_attempt_at from auth_event_outbox where account_id = ? order by target", account);
    }

    /** Hesabın belirli hedefe ait outbox satırını döner. */
    private Map<String, Object> row(UUID account, String target) {
        return outbox(account).stream().filter(row -> target.equals(row.get("target"))).findFirst().orElseThrow();
    }

    /** Yalnız test: gelen istekleri (yöntem, yol, Authorization, gövde) kaydeden ve 200 dönen yerel HTTP sunucusu. */
    private static final class CapturingServer implements AutoCloseable {

        /** Yakalanan bir HTTP isteği. */
        record Request(String method, String path, String authorization, String body) {

            /** Authorization değerini gizleyerek metne çevirir. */
            @Override
            public String toString() {
                return "Request[method=" + method + ", path=" + path + ", authorization=***]";
            }
        }

        private final HttpServer server;
        private final List<Request> requests = new CopyOnWriteArrayList<>();

        /** Sunucuyu istek yakalayıcıya bağlar. */
        private CapturingServer(HttpServer server) {
            this.server = server;
            server.createContext("/", this::handle);
        }

        /** Boş bir yerel portta sunucu başlatır. */
        static CapturingServer start() {
            try {
                HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
                CapturingServer capturing = new CapturingServer(server);
                server.start();
                return capturing;
            } catch (IOException exception) {
                throw new IllegalStateException("Capturing server could not start", exception);
            }
        }

        /** Sunucunun adresini döner. */
        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        /** Yakalanan isteklerin kopyasını döner. */
        List<Request> requests() {
            return List.copyOf(requests);
        }

        /** İsteği kaydedip 200 döner. */
        private void handle(HttpExchange exchange) throws IOException {
            try (exchange) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                        exchange.getRequestHeaders().getFirst("Authorization"), body));
                exchange.sendResponseHeaders(200, -1);
            }
        }

        /** Sunucuyu durdurur. */
        @Override
        public void close() {
            server.stop(0);
        }
    }
}
