package com.ltz.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.content.application.port.GameCatalogPort;
import com.ltz.content.domain.exception.GameCatalogUnavailableException;
import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Uygulamadaki gerçek game-service istemcisi ({@code application.properties} ile kurulan bean): zaman aşımı
 * {@code REST_CLIENT_READ_TIMEOUT_MS}'ten gelir ve yönlendirme izlenmez ({@code docs/SECURITY.md} §7-8). İstemciyi elle
 * kuran birim testi bu bağlantıyı göstermez. game-service yerine yerel bir HTTP sunucusu vardır.
 */
@SpringBootTest(properties = "REST_CLIENT_READ_TIMEOUT_MS=500")
class GameCatalogClientWiringTest extends PostgreSqlIntegrationTest {

	private static final AtomicInteger REDIRECT_TARGET_HITS = new AtomicInteger();
	private static final CountDownLatch RELEASE_SLOW_RESPONSE = new CountDownLatch(1);
	private static volatile String mode = "slow";
	private static final HttpServer SERVER = start();

	@DynamicPropertySource
	static void gameService(DynamicPropertyRegistry registry) {
		registry.add("ltz.clients.game-service.url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
	}

	@Autowired
	private GameCatalogPort gameCatalog;

	@AfterAll
	static void stop() {
		RELEASE_SLOW_RESPONSE.countDown();
		SERVER.stop(0);
	}

	@Test
	void aSilentGameServiceIsGivenUpOnAfterTheConfiguredReadTimeout() {
		mode = "slow";
		UUID gameId = UUID.randomUUID();
		Instant started = Instant.now();

		assertThatThrownBy(() -> gameCatalog.isAvailable(gameId)).isInstanceOf(GameCatalogUnavailableException.class);

		// Yapılandırılan 500 ms; varsayılan 5 sn uygulansaydı ya da sınır olmasaydı bu süre aşılırdı.
		assertThat(Duration.between(started, Instant.now())).isLessThan(Duration.ofSeconds(4));
	}

	@Test
	void aRedirectIsNotFollowed() {
		mode = "redirect";
		UUID gameId = UUID.randomUUID();

		assertThatThrownBy(() -> gameCatalog.isAvailable(gameId)).isInstanceOf(GameCatalogUnavailableException.class);

		assertThat(REDIRECT_TARGET_HITS).hasValue(0);
	}

	private static HttpServer start() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
			server.setExecutor(Executors.newCachedThreadPool(task -> {
				Thread thread = new Thread(task, "fake-game-service");
				thread.setDaemon(true);
				return thread;
			}));
			server.createContext("/api/v1/game/games/batch", GameCatalogClientWiringTest::respond);
			server.createContext("/elsewhere", exchange -> {
				REDIRECT_TARGET_HITS.incrementAndGet();
				send(exchange, 200, "{\"items\":[],\"unavailable\":[]}");
			});
			server.start();
			return server;
		} catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static void respond(HttpExchange exchange) throws IOException {
		if ("redirect".equals(mode)) {
			exchange.getResponseHeaders().add("Location", "/elsewhere");
			exchange.sendResponseHeaders(307, -1);
			exchange.close();
			return;
		}
		try {
			if (!RELEASE_SLOW_RESPONSE.await(10, TimeUnit.SECONDS)) {
				exchange.close();
				return;
			}
		} catch (InterruptedException _) {
			Thread.currentThread().interrupt();
		}
		exchange.close();
	}

	private static void send(HttpExchange exchange, int status, String json) throws IOException {
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, body.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(body);
		}
	}
}
