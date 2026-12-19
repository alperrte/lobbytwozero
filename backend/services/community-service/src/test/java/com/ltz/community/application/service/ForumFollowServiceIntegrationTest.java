package com.ltz.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.ltz.community.api.dto.request.ForumListRequest;
import com.ltz.community.api.dto.request.UpdateForumRequest;
import com.ltz.community.api.dto.response.ForumFollowResponse;
import com.ltz.community.api.dto.response.ForumPageResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.mapper.ForumMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.port.GameCatalogPort;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.exception.AuthenticationRequiredException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.infrastructure.config.ClockConfig;
import com.ltz.community.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository;

/** Forum takibi, takipçi sayısı ve forum listesinin arama/takip filtreleri gerçek PostgreSQL üzerinde. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ ForumFollowService.class, ForumService.class, ForumMapper.class, ForumViewAssembler.class, ClockConfig.class,
		GameLinkedWriter.class, GameIdentityGuard.class, GameIdentityOperationRepository.class })
class ForumFollowServiceIntegrationTest extends PostgreSqlIntegrationTest {

	private static final UUID READER = UUID.randomUUID();
	private static final UUID OTHER_READER = UUID.randomUUID();

	@MockitoBean
	private CurrentUserPort currentUser;

	@MockitoBean
	private GameCatalogPort gameCatalog;

	@Autowired
	private ForumFollowService follows;

	@Autowired
	private ForumService forums;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void actAsReader() {
		actAs(READER);
	}

	private void actAs(UUID userId) {
		when(currentUser.requireUserId()).thenReturn(userId);
		when(currentUser.findUserId()).thenReturn(Optional.of(userId));
		when(currentUser.hasModeratorRole()).thenReturn(false);
	}

	private void actAsGuest() {
		when(currentUser.findUserId()).thenReturn(Optional.empty());
		when(currentUser.requireUserId()).thenThrow(new AuthenticationRequiredException("Sign in."));
	}

	private void actAsModerator() {
		when(currentUser.requireUserId()).thenReturn(UUID.randomUUID());
		when(currentUser.hasModeratorRole()).thenReturn(true);
	}

	/** Görünür bir forum; {@code createdAtOffset} saniye cinsinden sıralamayı belirler. */
	private UUID forum(String title, UUID gameId, int createdAtOffset) {
		UUID id = UUID.randomUUID();
		jdbcTemplate.update("insert into forums (id, game_id, slug, title, status, created_by, created_at, updated_at)"
				+ " values (?, ?, ?, ?, 'VISIBLE', gen_random_uuid(), now() + make_interval(secs => ?), now())",
				id, gameId, "forum-" + id.toString().substring(0, 8), title, createdAtOffset);
		return id;
	}

	private static ForumListRequest search(String q, List<UUID> gameIds, Boolean followed) {
		return new ForumListRequest(null, gameIds, q, followed, null, null);
	}

	private static List<UUID> ids(ForumPageResponse page) {
		return page.items().stream().map(ForumResponse::id).toList();
	}

	private long storedFollows(UUID forumId) {
		Long count = jdbcTemplate.queryForObject("select count(*) from forum_follows where forum_id = ?", Long.class, forumId);
		return count == null ? 0 : count;
	}

	@Test
	void followIsIdempotentAndCountedOnce() {
		UUID forumId = forum("Hades Forumu", UUID.randomUUID(), 0);

		ForumFollowResponse first = follows.follow(forumId);
		ForumFollowResponse again = follows.follow(forumId);

		assertThat(first).isEqualTo(new ForumFollowResponse(forumId, true, 1));
		assertThat(again).isEqualTo(new ForumFollowResponse(forumId, true, 1));
		assertThat(storedFollows(forumId)).isEqualTo(1);

		actAs(OTHER_READER);
		assertThat(follows.follow(forumId).followerCount()).isEqualTo(2);
	}

	@Test
	void unfollowIsIdempotentAndOnlyRemovesTheCallersFollow() {
		UUID forumId = forum("Celeste Forumu", UUID.randomUUID(), 0);
		follows.follow(forumId);
		actAs(OTHER_READER);
		follows.follow(forumId);

		assertThat(follows.unfollow(forumId)).isEqualTo(new ForumFollowResponse(forumId, false, 1));
		assertThat(follows.unfollow(forumId)).isEqualTo(new ForumFollowResponse(forumId, false, 1));

		actAs(READER);
		assertThat(forums.getForum(forumId).followedByMe()).isTrue();
	}

	@Test
	void forumViewsCarryFollowerCountAndTheCallersFollow() {
		UUID followed = forum("Takip edilen", UUID.randomUUID(), 0);
		UUID notFollowed = forum("Takip edilmeyen", UUID.randomUUID(), 1);
		follows.follow(followed);
		actAs(OTHER_READER);
		follows.follow(followed);
		actAs(READER);

		List<ForumResponse> page = forums.listForums(search(null, null, null)).items().stream()
				.filter(forum -> forum.id().equals(followed) || forum.id().equals(notFollowed)).toList();

		assertThat(page).extracting(ForumResponse::id, ForumResponse::followerCount, ForumResponse::followedByMe)
				.containsExactly(org.assertj.core.groups.Tuple.tuple(followed, 2L, true),
						org.assertj.core.groups.Tuple.tuple(notFollowed, 0L, false));

		actAsGuest();
		ForumResponse asGuest = forums.getForum(followed);
		assertThat(asGuest.followerCount()).isEqualTo(2);
		assertThat(asGuest.followedByMe()).isFalse();
	}

	@Test
	void followedFilterSplitsTheListAndPagesWithoutGaps() {
		List<UUID> followedIds = new ArrayList<>();
		List<UUID> others = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			UUID id = forum("Filtre forumu " + i, UUID.randomUUID(), i);
			if (i % 2 == 0) {
				follows.follow(id);
				followedIds.add(id);
			} else {
				others.add(id);
			}
		}

		List<UUID> collected = new ArrayList<>();
		String cursor = null;
		do {
			ForumPageResponse page = forums.listForums(new ForumListRequest(null, null, "Filtre", true, 2, cursor));
			collected.addAll(ids(page));
			cursor = page.nextCursor();
		} while (cursor != null);

		assertThat(collected).containsExactlyElementsOf(followedIds);
		assertThat(ids(forums.listForums(search("Filtre", null, false)))).containsExactlyElementsOf(others);
	}

	@Test
	void guestCannotAskForFollowedForumsButSeesEverythingAsNotFollowed() {
		UUID forumId = forum("Misafir forumu", UUID.randomUUID(), 0);
		follows.follow(forumId);
		actAsGuest();

		ForumListRequest followedOnly = search(null, null, true);
		assertThatThrownBy(() -> forums.listForums(followedOnly)).isInstanceOf(AuthenticationRequiredException.class);
		assertThat(ids(forums.listForums(search("Misafir", null, false)))).containsExactly(forumId);
		assertThatThrownBy(() -> follows.follow(forumId)).isInstanceOf(AuthenticationRequiredException.class);
	}

	@Test
	void searchMatchesTitleCaseInsensitivelyOrTheResolvedGamesAndEscapesWildcards() {
		UUID gameA = UUID.randomUUID();
		UUID gameB = UUID.randomUUID();
		UUID byTitle = forum("Stardew Valley Forumu", UUID.randomUUID(), 0);
		UUID byGame = forum("Çiftlik sohbetleri", gameA, 1);
		UUID percent = forum("Yüzde %50 forumu", gameB, 2);
		forum("Alakasız forum", UUID.randomUUID(), 3);

		assertThat(ids(forums.listForums(search("stardew", null, null)))).containsExactly(byTitle);
		assertThat(ids(forums.listForums(search("stardew", List.of(gameA), null)))).containsExactly(byTitle, byGame);
		assertThat(ids(forums.listForums(search(null, List.of(gameA, gameB), null)))).containsExactly(byGame, percent);
		assertThat(ids(forums.listForums(search("%5", null, null)))).containsExactly(percent);
		assertThat(ids(forums.listForums(search("   ", List.of(), null)))).hasSizeGreaterThanOrEqualTo(4);
	}

	@Test
	void hiddenForumCannotBeFollowedOrListedButKeepsItsFollowsUntilRestored() {
		UUID forumId = forum("Gizlenecek forum", UUID.randomUUID(), 0);
		follows.follow(forumId);
		actAsModerator();
		forums.updateForum(forumId, new UpdateForumRequest(null, null, ForumStatus.HIDDEN));

		actAs(OTHER_READER);
		assertThatThrownBy(() -> follows.follow(forumId)).isInstanceOf(ForumNotFoundException.class);
		actAs(READER);
		assertThatThrownBy(() -> follows.unfollow(forumId)).isInstanceOf(ForumNotFoundException.class);
		assertThat(ids(forums.listForums(search("Gizlenecek", null, true)))).isEmpty();
		assertThat(storedFollows(forumId)).isEqualTo(1);

		actAsModerator();
		forums.updateForum(forumId, new UpdateForumRequest(null, null, ForumStatus.VISIBLE));
		actAs(READER);
		assertThat(ids(forums.listForums(search("Gizlenecek", null, true)))).containsExactly(forumId);
	}

	@Test
	void moderatorMayDropTheirFollowOfAHiddenForum() {
		UUID moderator = UUID.randomUUID();
		UUID forumId = forum("Moderatör forumu", UUID.randomUUID(), 0);
		actAs(moderator);
		follows.follow(forumId);
		when(currentUser.hasModeratorRole()).thenReturn(true);
		forums.updateForum(forumId, new UpdateForumRequest(null, null, ForumStatus.HIDDEN));

		assertThat(follows.unfollow(forumId)).isEqualTo(new ForumFollowResponse(forumId, false, 0));
	}

	@Test
	void unknownForumIsNotFound() {
		UUID unknown = UUID.randomUUID();

		assertThatThrownBy(() -> follows.follow(unknown)).isInstanceOf(ForumNotFoundException.class);
		assertThatThrownBy(() -> follows.unfollow(unknown)).isInstanceOf(ForumNotFoundException.class);
	}
}
