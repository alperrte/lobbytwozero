package com.ltz.social.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.social.IntegrationTestSupport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Social, Auth'tan önce açıldığında geçmiş aktarımı yarıda kalıyordu. Burada Auth, test onu hazır yapana kadar token
 * isteklerine 503 döner; aktarımın bu sürede yeniden denendiği ve Auth hazır olunca uygulama yeniden başlatılmadan
 * tamamlandığı gerçek bean'ler ve gerçek HTTP ile doğrulanır.
 */
class UserProjectionBackfillStartupTest extends IntegrationTestSupport {

    private static final AtomicBoolean AUTH_READY = new AtomicBoolean();
    private static final AtomicInteger REFUSED_TOKEN_REQUESTS = new AtomicInteger();
    private static final List<String> INGESTED_EVENTS = new CopyOnWriteArrayList<>();
    private static final AtomicReference<CountDownLatch> INGEST_GATE = new AtomicReference<>();
    private static final AtomicBoolean INGEST_HELD = new AtomicBoolean();
    private static final HttpServer PEERS = startPeers();

    @Autowired
    @Qualifier("userProjectionBackfillRunner")
    private ApplicationRunner runner;

    @Autowired
    private TaskScheduler scheduler;

    @DynamicPropertySource
    static void backfillProperties(DynamicPropertyRegistry registry) {
        String peers = "http://127.0.0.1:" + PEERS.getAddress().getPort();
        registry.add("ltz.social.clients.auth-service-url", () -> peers);
        registry.add("ltz.social.clients.user-service-url", () -> peers);
        registry.add("ltz.social.clients.client-secret", () -> "test-only-value");
        registry.add("ltz.social.projection-backfill.enabled", () -> "true");
        registry.add("ltz.social.projection-backfill.initial-backoff", () -> "PT0.05S");
        registry.add("ltz.social.projection-backfill.max-backoff", () -> "PT0.2S");
        registry.add("ltz.social.projection-backfill.max-attempts", () -> "100");
    }

    @AfterAll
    static void stopPeers() {
        PEERS.stop(0);
    }

    @AfterEach
    void removeBlocks() {
        jdbc.update("delete from user_blocks");
        AUTH_READY.set(false);
        INGEST_HELD.set(false);
    }

    @Test
    void authSonradanHazirOluncaAktarimYenidenBaslatmadanTamamlanir() throws Exception {
        UUID blocker = UUID.randomUUID();
        jdbc.update("insert into user_blocks (blocker_id, blocked_id, created_at) values (?, ?, now())",
                blocker, UUID.randomUUID());
        int refusedBefore = REFUSED_TOKEN_REQUESTS.get();

        runner.run(new DefaultApplicationArguments());

        // Auth hazır değilken aktarım birden çok kez denenir ama hiçbir şey teslim edilmez.
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(REFUSED_TOKEN_REQUESTS.get()).isGreaterThan(refusedBefore + 1));
        assertThat(INGESTED_EVENTS).noneMatch(body -> body.contains(blocker.toString()));

        AUTH_READY.set(true);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(INGESTED_EVENTS).anyMatch(body -> body.contains(blocker.toString())));
    }

    /**
     * Aktarım Spring'in ortak zamanlayıcısında koşar; outbox teslimi ve temizliği de oradadır. Aktarım User'a teslimde
     * beklerken zamanlayıcıya verilen başka bir iş gecikmeden çalışmalıdır, yoksa olaylar aktarım bitene kadar birikir.
     */
    @Test
    void aktarimSurerkenZamanlayicidakiDigerIslerBeklemez() throws Exception {
        AUTH_READY.set(true);
        CountDownLatch gate = new CountDownLatch(1);
        INGEST_GATE.set(gate);
        jdbc.update("insert into user_blocks (blocker_id, blocked_id, created_at) values (?, ?, now())",
                UUID.randomUUID(), UUID.randomUUID());
        try {
            runner.run(new DefaultApplicationArguments());
            await().atMost(Duration.ofSeconds(10)).untilTrue(INGEST_HELD);

            CountDownLatch probe = new CountDownLatch(1);
            scheduler.schedule(probe::countDown, Instant.now());

            assertThat(probe.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            INGEST_GATE.set(null);
            gate.countDown();
        }
    }

    private static HttpServer startPeers() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/internal/v1/service-tokens", exchange -> {
                if (!AUTH_READY.get()) {
                    REFUSED_TOKEN_REQUESTS.incrementAndGet();
                    respond(exchange, 503, "");
                } else {
                    respond(exchange, 200, """
                            {"accessToken":"test-token","tokenType":"Bearer","expiresIn":10,"scope":"events:ingest"}
                            """);
                }
            });
            server.createContext("/internal/events", exchange -> {
                holdIngest();
                INGESTED_EVENTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, 200, "{}");
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Test kapıyı kurduysa teslim isteğini kapı açılana kadar bekletir. */
    private static void holdIngest() {
        CountDownLatch gate = INGEST_GATE.get();
        if (gate == null) {
            return;
        }
        INGEST_HELD.set(true);
        try {
            gate.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getRequestBody().readAllBytes();
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
