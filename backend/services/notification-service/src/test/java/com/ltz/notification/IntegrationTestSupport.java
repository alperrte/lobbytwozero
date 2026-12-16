package com.ltz.notification;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/**
 * Gerçek PostgreSQL 17 üzerinde Flyway uygulanmış tam bağlam ve Auth yerine geçen yerel JWKS sunucusu. Token'lar her
 * çalıştırmada üretilen anahtarla gerçekten imzalanır; repoda anahtar yoktur.
 */
@ActiveProfiles("test")
@SpringBootTest
public abstract class IntegrationTestSupport {

    protected static final String API = "/api/v1/notification/notifications";
    protected static final String EVENTS = "/internal/events";

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    private static final RSAKey SIGNING_KEY = generateKey();
    private static final HttpServer JWKS_SERVER;

    static {
        POSTGRES.start();
        JWKS_SERVER = startJwksServer();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    protected JdbcTemplate jdbc;

    protected MockMvc mockMvc;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("ltz.notification.auth.jwks-uri",
                () -> "http://127.0.0.1:" + JWKS_SERVER.getAddress().getPort() + "/jwks.json");
        registry.add("ltz.notification.auth.issuer", () -> "ltz-auth");
        registry.add("ltz.notification.auth.audience", () -> "ltz-api");
    }

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ------------------------------------------------------------ token

    protected static String bearer(UUID userId) {
        Instant now = Instant.now();
        return "Bearer " + sign("at+jwt", new JWTClaimsSet.Builder()
                .issuer("ltz-auth").audience("ltz-api").subject(userId.toString())
                .jwtID(UUID.randomUUID().toString()).issueTime(Date.from(now)).notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300))).claim("roles", List.of("PLAYER")).build());
    }

    protected static String serviceBearer(String caller, String scope, UnaryOperator<JWTClaimsSet.Builder> change) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer("ltz-auth").audience("notification-service").subject("svc:" + caller)
                .jwtID(UUID.randomUUID().toString()).issueTime(Date.from(now)).notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(30))).claim("scope", scope);
        return "Bearer " + sign("svc+jwt", change.apply(claims).build());
    }

    protected static String ingestToken() {
        return serviceBearer("messaging-service", "events:ingest", UnaryOperator.identity());
    }

    // ------------------------------------------------------------ istekler

    /** MessageSent v1 zarfı: messaging-service'in {@code NotificationEventPublisher} gövdesiyle aynı. */
    protected static Map<String, Object> messageSent(UUID eventId, UUID conversationId, String type, UUID sender,
                                                     UUID... recipients) {
        return Map.of("eventId", eventId.toString(), "eventType", "MessageSent", "eventVersion", 1,
                "occurredAt", Instant.now().toString(), "producer", "messaging-service",
                "aggregateId", conversationId.toString(),
                "payload", Map.of("messageId", UUID.randomUUID().toString(),
                        "conversationId", conversationId.toString(), "conversationType", type, "seq", 1,
                        "senderId", sender.toString(),
                        "recipientIds", List.of(recipients).stream().map(UUID::toString).toList()));
    }

    protected ResultActions ingest(String authorization, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post(EVENTS).header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JsonPath.parse(body).jsonString()));
    }

    protected void deliver(UUID conversationId, UUID sender, UUID... recipients) throws Exception {
        ingest(ingestToken(), messageSent(UUID.randomUUID(), conversationId, "DIRECT", sender, recipients))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNoContent());
    }

    protected ResultActions list(UUID user, String query) throws Exception {
        return mockMvc.perform(get(API + query).header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    protected ResultActions unreadCount(UUID user) throws Exception {
        return mockMvc.perform(get(API + "/unread-count").header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    protected ResultActions markRead(UUID user, String id) throws Exception {
        return mockMvc.perform(post(API + "/" + id + "/read").header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    protected ResultActions markAllRead(UUID user, String query) throws Exception {
        return mockMvc.perform(post(API + "/read-all" + query).header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    protected ResultActions erase(String authorization, UUID accountId) throws Exception {
        return mockMvc.perform(delete("/internal/v1/accounts/{id}", accountId)
                .header(HttpHeaders.AUTHORIZATION, authorization));
    }

    protected static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String sign(String type, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(SIGNING_KEY.getKeyID())
                    .type(new JOSEObjectType(type)).build(), claims);
            jwt.sign(new RSASSASigner(SIGNING_KEY));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("notification-test-key").generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static HttpServer startJwksServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/jwks.json", exchange -> {
                byte[] jwks = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                exchange.sendResponseHeaders(200, jwks.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(jwks);
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
