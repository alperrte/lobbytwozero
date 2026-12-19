package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.service.DealImageSanitizer;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import static org.assertj.core.api.Assertions.assertThat;

class DealLinkHttpClientTest {
    private static final Duration WAIT = Duration.ofSeconds(3);
    private final DealLinkHttpClient client = new DealLinkHttpClient(new DealImageSanitizer(
            DataSize.ofMegabytes(2)));
    private final CountDownLatch stop = new CountDownLatch(1);
    private HttpServer server;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    @AfterEach
    void stop() {
        stop.countDown();
        server.stop(0);
        client.close();
    }

    private URI serve(int status, String type, byte[] body, String... headers) {
        server.createContext("/p", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", type);
            for (int i = 0; i < headers.length; i += 2) exchange.getResponseHeaders().set(headers[i], headers[i + 1]);
            exchange.sendResponseHeaders(status, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        return uri();
    }

    private URI uri() { return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/p"); }

    @Test
    void readsExpectedTypeAndTruncatesOrRejectsLargeBodies() {
        var uri = serve(200, "Text/HTML; charset=utf-8", new byte[5000]);
        var page = client.exchange(uri, "text/html", 10_000, false, WAIT);
        assertThat(page).isPresent();
        assertThat(page.get().body()).hasSize(5000);
        assertThat(page.get().contentType()).isEqualTo("text/html; charset=utf-8");
        assertThat(client.exchange(uri, "text/html", 100, true, WAIT).orElseThrow().body()).hasSize(100);
        assertThat(client.exchange(uri, "text/html", 100, false, WAIT)).isEmpty();
        assertThat(client.exchange(uri, "image/", 10_000, false, WAIT)).isEmpty();
    }

    @Test
    void redirectsAreNotFollowed() {
        assertThat(client.exchange(serve(302, "text/html", new byte[1], "Location", "http://127.0.0.1/"), "text/html", 100,
                true, WAIT)).isEmpty();
    }

    @Test
    void compressedBodiesAreIgnored() {
        assertThat(client.exchange(serve(200, "text/html", new byte[1], "Content-Encoding", "gzip"), "text/html", 100,
                true, WAIT)).isEmpty();
    }

    @Test
    void slowBodyIsCutByTotalDeadline() {
        server.createContext("/p", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write(1);
            exchange.getResponseBody().flush();
            try {
                stop.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException _) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        long started = System.nanoTime();
        assertThat(client.exchange(uri(), "text/html", 100, true, Duration.ofMillis(500))).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void unlistedHostsNeverReachTheNetwork() {
        assertThat(client.supportsPage(uri())).isFalse();
        assertThat(client.page(uri())).isEmpty();
        assertThat(client.image(uri())).isEmpty();
    }
}
