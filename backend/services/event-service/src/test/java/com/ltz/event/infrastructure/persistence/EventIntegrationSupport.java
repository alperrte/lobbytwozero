package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.ltz.event.api.dto.request.CreateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.application.port.GameCatalogPort;
import com.ltz.event.application.service.EventService;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.exception.ParticipationConflictException;

/**
 * Gerçek servisler ve gerçek PostgreSQL ile akış testlerinin ortak zemini (yalnız Game Service taklit edilir). Veriler
 * commit edilir; eşzamanlılık testleri gerçek kilitleri kullanır. Kullanıcı kimliği her iş parçacığında doğrulanmış
 * token olarak güvenlik bağlamına konur. Her test boş tablolarla başlar ve bitince tabloları boşaltır; veritabanı bu
 * çalışmaya özel geçici veritabanıdır.
 */
abstract class EventIntegrationSupport extends PostgreSqlIntegrationTest {

	protected final UUID organizer = UUID.randomUUID();
	protected final UUID player = UUID.randomUUID();

	@Autowired
	protected EventService eventService;

	@Autowired
	protected JdbcTemplate jdbc;

	@MockitoBean
	protected GameCatalogPort gameCatalog;

	@BeforeEach
	void emptyTables() {
		jdbc.execute("truncate table events, outbox_events cascade");
	}

	/** Commit edilen satırlar, boş veritabanı varsayan diğer testlere sızmaz. */
	@AfterEach
	void cleanUp() {
		SecurityContextHolder.clearContext();
		emptyTables();
	}

	protected static void as(UUID userId, String... roles) {
		Jwt token = Jwt.withTokenValue("test").header("alg", "RS256").subject(userId.toString())
				.claim("roles", roles.length == 0 ? List.of("PLAYER") : List.of(roles)).build();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_PLAYER"))));
	}

	protected static Instant inHours(int hours) {
		return Instant.now().plus(Duration.ofHours(hours)).truncatedTo(ChronoUnit.MILLIS);
	}

	protected EventResponse create(EventType type, UUID gameId, Integer capacity) {
		return eventService.createEvent(new CreateEventRequest(type, "Kişisel başlık", "Kişisel açıklama", inHours(2),
				inHours(4), gameId, null, capacity));
	}

	protected UUID newEvent(Integer capacity) {
		as(organizer);
		return create(EventType.COMMUNITY, null, capacity).id();
	}

	/** Etkinliği zamanda taşır: oluşturma geleceği zorunlu kıldığı için başlamış/bitmiş durum böyle kurulur. */
	private void moveInTime(UUID eventId, Duration startOffset, Duration endOffset) {
		Instant now = Instant.now();
		jdbc.update("update events set starts_at = ?, ends_at = ? where id = ?", Timestamp.from(now.plus(startOffset)),
				Timestamp.from(now.plus(endOffset)), eventId);
	}

	protected void start(UUID eventId) {
		moveInTime(eventId, Duration.ofMinutes(-5), Duration.ofHours(1));
	}

	protected void finish(UUID eventId) {
		moveInTime(eventId, Duration.ofHours(-3), Duration.ofMinutes(-1));
	}

	protected void join(UUID eventId, UUID userId) {
		as(userId);
		eventService.joinEvent(eventId);
	}

	protected void leave(UUID eventId, UUID userId) {
		as(userId);
		eventService.cancelParticipation(eventId);
	}

	protected int count(String sql, Object... values) {
		return jdbc.queryForObject(sql, Integer.class, values);
	}

	protected String text(String sql, Object... values) {
		return jdbc.queryForObject(sql, String.class, values);
	}

	protected String statusOf(UUID eventId) {
		return text("select status from events where id = ?", eventId);
	}

	protected String participationStatus(UUID eventId, UUID userId) {
		return text("select status from event_participations where event_id = ? and user_id = ?", eventId, userId);
	}

	protected int participantCount(UUID eventId) {
		return count("select participant_count from events where id = ?", eventId);
	}

	/** Sayaç geçerli kayıt sayısına eşit olmalı ve iptal edilmiş etkinlikte geçerli kayıt kalmamalıdır. */
	protected void assertConsistent(UUID eventId) {
		int active = count("select count(*) from event_participations where event_id = ? and status = 'ACTIVE'", eventId);
		assertThat(participantCount(eventId)).as("seat counter").isEqualTo(active);
		if ("CANCELLED".equals(statusOf(eventId))) {
			assertThat(active).as("active registrations on a cancelled event").isZero();
		}
	}

	/** İşin sonucu; reddedilen katılımda nedeni, diğer hatalarda istisna türünü döndürür. */
	protected static Callable<String> outcome(UUID userId, Runnable action) {
		return () -> {
			as(userId);
			try {
				action.run();
				return "OK";
			} catch (ParticipationConflictException exception) {
				return exception.getReason().name();
			} catch (RuntimeException exception) {
				return exception.getClass().getSimpleName();
			}
		};
	}

	/** Aynı anda başlatılan işlerin sonuçları; her iş kendi iş parçacığında çalışır. */
	protected static <T> List<T> simultaneously(List<Callable<T>> tasks) throws Exception {
		CountDownLatch ready = new CountDownLatch(tasks.size());
		CountDownLatch go = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(tasks.size())) {
			try {
				List<Future<T>> futures = tasks.stream().map(task -> executor.submit(() -> {
					ready.countDown();
					go.await();
					try {
						return task.call();
					} finally {
						SecurityContextHolder.clearContext();
					}
				})).toList();
				assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
				go.countDown();
				List<T> results = new ArrayList<>();
				for (Future<T> future : futures) {
					results.add(future.get(60, TimeUnit.SECONDS));
				}
				return results;
			} finally {
				// Zaman aşımında close() takılı işi beklemesin.
				executor.shutdownNow();
			}
		}
	}
}
