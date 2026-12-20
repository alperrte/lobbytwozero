package com.ltz.content.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.application.port.ImageModeration;
import com.ltz.content.infrastructure.persistence.JdbcContentAuditLog;
import com.ltz.content.TestImages;
import com.ltz.content.api.dto.request.ContentFeedRequest;
import com.ltz.content.api.dto.request.CreateContentRequest;
import com.ltz.content.api.dto.request.InboundEventRequest;
import com.ltz.content.api.dto.request.ReplaceCategoriesRequest;
import com.ltz.content.api.dto.request.ReplaceSourcesRequest;
import com.ltz.content.api.dto.request.SourceRequest;
import com.ltz.content.api.dto.request.TranslationRequest;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.port.GameCatalogPort;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.exception.ContentNotFoundException;
import com.ltz.content.infrastructure.config.ClockConfig;
import com.ltz.content.infrastructure.messaging.inbox.InboxEventStore;
import com.ltz.content.infrastructure.persistence.JdbcContentFeed;
import com.ltz.content.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository;

import jakarta.persistence.EntityManager;

/**
 * Hesap silmenin gerçek PostgreSQL üzerindeki etkisi (LTZ-NIS-CONT-AUTH-01). Silinen hesap hem yazar hem de başkasının
 * içeriğinde yönetici/moderatördür: kendi içerikleri (taslak, yayımlanmış, kaldırılmış, silme işaretli) bağlı
 * kayıtlarıyla kalıcı silinir; başkasının içeriği korunur ve yalnız bu hesaba ait aktör referansları anonimleşir.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ com.ltz.content.infrastructure.persistence.JdbcContentInteractions.class, PublishedContentGuard.class, AccountErasureService.class, ContentService.class, ContentImageService.class, ImageSanitizer.class,
		ContentPublishingService.class, ContentMetadataService.class, GameIdentityGuard.class, GameIdentityOperationRepository.class, ContentTranslationService.class,
		ContentModerationService.class, InboundEventService.class, NewsCommentModerationService.class,
		com.ltz.content.infrastructure.persistence.JdbcContentReports.class, InboxEventStore.class, ContentFeedService.class,
		JdbcContentFeed.class, ContentAccess.class, ContentMapper.class, ContentFingerprint.class,
		ContentViewAssembler.class, ClockConfig.class, ContentAuditRecorder.class, JdbcContentAuditLog.class, AccountErasureIntegrationTest.JdbcClientConfig.class })
class AccountErasureIntegrationTest extends PostgreSqlIntegrationTest {

	@TestConfiguration
	static class JdbcClientConfig {
		@Bean
		JdbcClient jdbcClient(JdbcTemplate jdbcTemplate) {
			return JdbcClient.create(jdbcTemplate);
		}
	}

	private static final String BODY = "Bu gövde metni yayın için gereken otuz karakterden açıkça daha uzundur.";
	private static final UUID NIL = new UUID(0L, 0L);
	private static final List<String> CHILD_TABLES = List.of("content_translations", "content_images",
			"content_category_assignments", "content_sources", "content_moderation_actions");

	@Autowired
	private AccountErasureService erasureService;

	@Autowired
	private ContentService contentService;

	@Autowired
	private ContentImageService imageService;

	@Autowired
	private ContentPublishingService publishingService;

	@Autowired
	private ContentMetadataService metadataService;

	@Autowired
	private ContentTranslationService translationService;

	@Autowired
	private InboundEventService inboundEventService;

	@Autowired
	private ContentFeedService feedService;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager entityManager;

	@MockitoBean
	private ImageModeration moderation;

	@MockitoBean
	private CurrentUserPort currentUser;

	@MockitoBean
	private GameCatalogPort gameCatalog;

	/** Her testte yeni hesaplar: işlem dışı (commit eden) test diğerlerinin sayımlarını etkilemez. */
	private UUID erased;
	private UUID other;

	@BeforeEach
	void newAccounts() {
		erased = UUID.randomUUID();
		other = UUID.randomUUID();
		signIn(erased, false);
	}

	private void signIn(UUID userId, boolean admin) {
		when(currentUser.requireUserId()).thenReturn(userId);
		when(currentUser.findUserId()).thenReturn(Optional.of(userId));
		when(currentUser.hasAdminRole()).thenReturn(admin);
		when(currentUser.hasModeratorRole()).thenReturn(false);
		when(currentUser.hasContentCreatorRole()).thenReturn(false);
	}

	private UUID draft(String title) {
		return contentService.createDraft(new CreateContentRequest(ContentType.NEWS, null, title, "Kısa özet", BODY)).id();
	}

	private UUID published(String title) {
		UUID id = draft(title);
		publishingService.publish(id);
		return id;
	}

	private void moderate(UUID contentId, UUID moderator, String action) {
		inboundEventService.handle(new InboundEventRequest(UUID.randomUUID(), "ModerationActionTaken", 1, Instant.now(),
				"admin-service", contentId, Map.of("targetType", "CONTENT", "targetId", contentId.toString(), "action", action,
						"moderatorId", moderator.toString(), "moderatorRole", "ADMIN", "reason", "Kurallara aykırı")));
	}

	/** Çeviri, görsel, kategori, kaynak ve (kaldır/geri al ile) iki moderasyon kaydı olan zengin bir haber. */
	private UUID richPublished(String title, UUID moderator) throws IOException {
		UUID id = published(title);
		translationService.putTranslation(id, "en", new TranslationRequest(title + " EN", "Summary", BODY));
		imageService.addImage(id, TestImages.png(10, 10), null, null);
		metadataService.replaceCategories(id, new ReplaceCategoriesRequest(List.of("PC")));
		metadataService.replaceSources(id,
				new ReplaceSourcesRequest(List.of(new SourceRequest("Kaynak", "https://example.org/a", LocalDate.now()))));
		moderate(id, moderator, "REMOVE");
		moderate(id, moderator, "RESTORE");
		return id;
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private int count(String sql, Object... args) {
		return jdbc.queryForObject(sql, Integer.class, args);
	}

	private void assertChildRowsExist(UUID contentId) {
		for (String table : CHILD_TABLES) {
			assertThat(childRows(table, contentId)).as(table).isPositive();
		}
	}

	private int childRows(String table, UUID contentId) {
		// Tablo adı yalnız bu sınıftaki sabit listeden gelir.
		return count("select count(*) from " + table + " where content_id = ?", contentId);
	}

	private Map<String, Object> row(UUID contentId) {
		return jdbc.queryForMap(
				"select status, featured, featured_by, removed_by, removed_reason, version from contents where id = ?", contentId);
	}

	private List<UUID> feedIds() {
		return feedService.list(new ContentFeedRequest(null, null, null, null, null, null, null, null, null, null, null, null, null, null)).items()
				.stream().map(item -> item.id()).toList();
	}

	@Test
	void everyContentOfTheErasedAuthorDisappearsWithItsChildRows() throws IOException {
		UUID rich = richPublished("Zengin haber", other);
		UUID draft = draft("Yalnız taslak");
		UUID removed = published("Kaldırılmış haber");
		moderate(removed, other, "REMOVE");
		UUID softDeleted = draft("Silinmiş taslak");
		contentService.deleteContent(softDeleted);
		flushAndClear();
		assertChildRowsExist(rich);
		assertThat(count("select count(*) from contents where author_id = ?", erased)).isEqualTo(4);

		erasureService.erase(erased);
		flushAndClear();

		assertThat(count("select count(*) from contents where author_id = ?", erased)).isZero();
		for (UUID id : List.of(rich, draft, removed, softDeleted)) {
			for (String table : CHILD_TABLES) {
				assertThat(childRows(table, id)).as(table).isZero();
			}
		}
		assertThat(feedIds()).doesNotContain(rich);
		signIn(other, false);
		assertThatThrownBy(() -> contentService.getContent(rich, null)).isInstanceOf(ContentNotFoundException.class);
	}

	@Test
	void otherAuthorsContentSurvivesAndOnlyTheErasedActorReferencesAreAnonymised() throws IOException {
		signIn(other, false);
		UUID featured = richPublished("Başkasının öne çıkan haberi", erased);
		UUID removed = published("Başkasının kaldırılan haberi");
		UUID untouched = richPublished("Başka moderatörün dokunduğu haber", other);
		signIn(erased, true);
		publishingService.feature(featured);
		moderate(removed, erased, "REMOVE");
		flushAndClear();
		long featuredVersion = ((Number) row(featured).get("version")).longValue();
		long untouchedVersion = ((Number) row(untouched).get("version")).longValue();

		erasureService.erase(erased);
		flushAndClear();

		assertThat(count("select count(*) from contents where author_id = ?", other)).isEqualTo(3);
		assertThat(row(featured)).containsEntry("status", "PUBLISHED").containsEntry("featured", true)
				.containsEntry("featured_by", NIL).containsEntry("version", featuredVersion + 1);
		assertThat(row(removed)).containsEntry("status", "REMOVED").containsEntry("removed_by", NIL)
				.containsEntry("removed_reason", "Kurallara aykırı");
		assertThat(row(untouched)).containsEntry("version", untouchedVersion);
		assertChildRowsExist(featured);
		assertThat(count("select count(*) from content_moderation_actions where actor_id = ?", erased)).isZero();
		assertThat(count("select count(*) from content_moderation_actions where actor_id = ? and content_id in (?, ?)", NIL,
				featured, removed)).isEqualTo(3);
		assertThat(count("select count(*) from content_moderation_actions where actor_id = ? and content_id = ?", other,
				untouched)).isEqualTo(2);
		assertThat(count("select count(*) from contents where featured_by = ? or removed_by = ?", erased, erased)).isZero();
		assertThat(feedIds()).contains(featured, untouched).doesNotContain(removed);
	}

	@Test
	void repeatingTheErasureAndErasingAnUnknownAccountChangeNothing() {
		signIn(other, false);
		UUID kept = published("Kalan haber");
		signIn(erased, false);
		published("Silinecek haber");
		flushAndClear();

		erasureService.erase(erased);
		erasureService.erase(erased);
		erasureService.erase(UUID.randomUUID());
		flushAndClear();

		assertThat(count("select count(*) from contents where author_id = ?", erased)).isZero();
		assertThat(count("select count(*) from contents where author_id = ?", other)).isEqualTo(1);
		assertThat(childRows("content_translations", kept)).isEqualTo(1);
	}

	/**
	 * Son adım başarısız olursa önceki silme de geri alınır: yarım silme kalmaz ve çağıran (Auth) onay almaz. Gerçek commit
	 * ve rollback görülebilsin diye test işlemsiz çalışır; yarattığı satırları ve tetikleyiciyi kendisi temizler.
	 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void aFailureInTheLastStepRollsBackTheWholeErasure() {
		signIn(other, false);
		UUID moderatedByErased = published("Rollback: başkasının haberi " + other);
		moderate(moderatedByErased, erased, "REMOVE");
		signIn(erased, false);
		UUID own = published("Rollback: silinecek haber " + erased);
		jdbc.execute("create function fail_actor_update() returns trigger language plpgsql "
				+ "as 'begin raise exception ''injected failure''; end'");
		jdbc.execute("create trigger trg_fail_actor_update before update on content_moderation_actions "
				+ "for each row execute function fail_actor_update()");
		try {
			assertThatThrownBy(() -> erasureService.erase(erased)).isInstanceOf(DataAccessException.class);

			assertThat(count("select count(*) from contents where id = ?", own)).isEqualTo(1);
			assertThat(childRows("content_translations", own)).isEqualTo(1);
			assertThat(row(moderatedByErased)).containsEntry("removed_by", erased);

			jdbc.execute("drop trigger trg_fail_actor_update on content_moderation_actions");
			erasureService.erase(erased);

			assertThat(count("select count(*) from contents where id = ?", own)).isZero();
			assertThat(row(moderatedByErased)).containsEntry("removed_by", NIL);
		} finally {
			jdbc.execute("drop trigger if exists trg_fail_actor_update on content_moderation_actions");
			jdbc.execute("drop function if exists fail_actor_update()");
			jdbc.update("delete from contents where id in (?, ?)", own, moderatedByErased);
			jdbc.update("delete from inbox_events where producer = 'admin-service'");
		}
	}
}
