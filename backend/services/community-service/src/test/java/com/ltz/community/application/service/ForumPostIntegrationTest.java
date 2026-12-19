package com.ltz.community.application.service;

import com.ltz.community.EventTestConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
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

import com.ltz.community.api.dto.request.CreateCommentRequest;
import com.ltz.community.api.dto.request.CreateForumRequest;
import com.ltz.community.api.dto.request.CreatePostRequest;
import com.ltz.community.api.dto.request.LinkGameRequest;
import com.ltz.community.api.dto.request.PostFeedRequest;
import com.ltz.community.api.dto.request.UpdateForumRequest;
import com.ltz.community.api.dto.request.UpdatePostRequest;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.api.dto.response.PostResponse;
import com.ltz.community.api.dto.response.PostViewResponse;
import com.ltz.community.application.mapper.CommentMapper;
import com.ltz.community.application.mapper.ForumMapper;
import com.ltz.community.application.mapper.PostMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.port.GameCatalogPort;
import com.ltz.community.domain.enums.FeedScope;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.exception.AuthenticationRequiredException;
import com.ltz.community.domain.exception.ForumGameMismatchException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ForumTopicRuleException;
import com.ltz.community.domain.exception.GameContentRuleException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.community.infrastructure.config.ClockConfig;
import com.ltz.community.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.ltz.community.infrastructure.persistence.GameContentQuotaAdapter;

import jakarta.persistence.EntityManager;

/** Forum konularını (posts.forum_id) ve forumun oyun/görünürlük kurallarını gerçek PostgreSQL üzerinde doğrular. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ EventTestConfig.class, ForumService.class, ForumFollowService.class, ForumMapper.class, ForumViewAssembler.class, PostService.class, PostFeedService.class, PostAccess.class,
		PostViewAssembler.class, PostMapper.class, CommentService.class, CommentMapper.class, PostLikeService.class,
		ClockConfig.class, GameContentQuotaAdapter.class,
		GameLinkedWriter.class, GameIdentityGuard.class, GameIdentityOperationRepository.class })
class ForumPostIntegrationTest extends PostgreSqlIntegrationTest {

	private static final UUID GAME_ID = UUID.randomUUID();
	private static final UUID OTHER_GAME_ID = UUID.randomUUID();

	@MockitoBean
	private CurrentUserPort currentUser;

	@MockitoBean
	private GameCatalogPort gameCatalog;

	@Autowired
	private ForumService forums;

	@Autowired
	private PostService posts;

	@Autowired
	private PostFeedService feed;

	@Autowired
	private ForumFollowService follows;

	@Autowired
	private CommentService comments;

	@Autowired
	private PostLikeService likes;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	private UUID member;

	@BeforeEach
	void setUp() {
		member = UUID.randomUUID();
		when(currentUser.requireUserId()).thenReturn(member);
		when(currentUser.findUserId()).thenReturn(Optional.of(member));
		when(currentUser.hasModeratorRole()).thenReturn(false);
		when(gameCatalog.isAvailable(GAME_ID)).thenReturn(true);
		when(gameCatalog.isAvailable(OTHER_GAME_ID)).thenReturn(true);
	}

	/**
	 * Oyunlu forum servis üzerinden açılır. Oyunsuz (genel) forum artık oluşturulamaz; bu testlerde kuraldan önce açılmış
	 * mevcut genel forumları temsil eder ve doğrudan veritabanına yazılır (eski verinin çalışmaya devam ettiğini de doğrular).
	 */
	private ForumResponse openForum(String slug, UUID gameId) {
		if (gameId == null) {
			UUID id = UUID.randomUUID();
			jdbcTemplate.update("insert into forums (id, game_id, slug, title, status, created_by, created_at, updated_at)"
					+ " values (?, null, ?, ?, 'VISIBLE', gen_random_uuid(), now(), now())", id, slug, "Forum " + slug);
			return forums.getForum(id);
		}
		when(currentUser.hasModeratorRole()).thenReturn(true);
		try {
			return forums.createForum(new CreateForumRequest(slug, "Forum " + slug, null, gameId));
		} finally {
			when(currentUser.hasModeratorRole()).thenReturn(false);
		}
	}

	private void setForumStatus(UUID forumId, ForumStatus status) {
		when(currentUser.hasModeratorRole()).thenReturn(true);
		forums.updateForum(forumId, new UpdateForumRequest(null, null, status));
		when(currentUser.hasModeratorRole()).thenReturn(false);
		entityManager.flush();
		entityManager.clear();
	}

	private void linkGame(UUID postId, UUID gameId) {
		posts.linkGame(postId, new LinkGameRequest(gameId));
	}

	private PostResponse thread(UUID forumId, String body, UUID gameId) {
		return posts.createPost(new CreatePostRequest(body, gameId, null, forumId, null, "Konu: " + body));
	}

	private static PostFeedRequest forumFeed(UUID forumId) {
		return new PostFeedRequest(null, null, forumId, null, null, null, null, null, null, null);
	}

	private List<UUID> scopeFeed(FeedScope scope, Integer limit, String cursor) {
		return feed.listPosts(new PostFeedRequest(null, null, null, null, null, null, null, limit, cursor, scope)).items()
				.stream().map(PostViewResponse::id).toList();
	}

	@Test
	void allFeedMixesGeneralAndForumPostsAndFollowingFeedKeepsOnlyFollowedForums() {
		ForumResponse followed = openForum("takip-forumu", GAME_ID);
		ForumResponse other = openForum("diger-forum", OTHER_GAME_ID);
		PostResponse general = posts.createPost(new CreatePostRequest("genel gönderi", null, null, null, null, null));
		PostResponse gameOnly = posts.createPost(new CreatePostRequest("yalnız oyuna bağlı", GAME_ID, null, null, null, null));
		PostResponse inFollowed = thread(followed.id(), "takip edilen konu", null);
		PostResponse inOther = thread(other.id(), "diğer konu", null);
		follows.follow(followed.id());

		List<PostViewResponse> all = feed.listPosts(new PostFeedRequest(null, null, null, null, null, null, null, null, null,
				FeedScope.ALL)).items();
		assertThat(all).extracting(PostViewResponse::id)
				.containsExactly(inOther.id(), inFollowed.id(), gameOnly.id(), general.id());
		PostViewResponse topic = all.get(1);
		assertThat(topic.forum().id()).isEqualTo(followed.id());
		assertThat(topic.forum().title()).isEqualTo("Forum takip-forumu");
		assertThat(topic.forum().slug()).isEqualTo("takip-forumu");
		assertThat(topic.forum().gameId()).isEqualTo(GAME_ID);
		assertThat(all.get(2).forum()).isNull();
		assertThat(all.get(2).gameId()).isEqualTo(GAME_ID);
		assertThat(all.get(3).forum()).isNull();
		assertThat(scopeFeed(null, null, null)).containsExactly(inOther.id(), inFollowed.id(), gameOnly.id(), general.id());

		assertThat(scopeFeed(FeedScope.FOLLOWING, null, null)).containsExactly(inFollowed.id());
		assertThat(feed.getPost(inFollowed.id()).forum().title()).isEqualTo("Forum takip-forumu");
	}

	@Test
	void followingFeedPagesInSortOrderAndDropsHiddenAndUnfollowedForums() {
		ForumResponse followed = openForum("sayfali-forum", GAME_ID);
		ForumResponse other = openForum("baska-forum", OTHER_GAME_ID);
		follows.follow(followed.id());
		List<UUID> expected = new java.util.ArrayList<>();
		for (int i = 0; i < 5; i++) {
			expected.addFirst(thread(followed.id(), "konu " + i, null).id());
			thread(other.id(), "araya giren " + i, null);
		}

		List<UUID> collected = new java.util.ArrayList<>();
		String cursor = null;
		do {
			var page = feed.listPosts(new PostFeedRequest(null, null, null, null, null, null, null, 2, cursor, FeedScope.FOLLOWING));
			assertThat(page.items()).hasSizeLessThanOrEqualTo(2);
			page.items().forEach(item -> collected.add(item.id()));
			cursor = page.nextCursor();
		} while (cursor != null);
		assertThat(collected).containsExactlyElementsOf(expected);

		setForumStatus(followed.id(), ForumStatus.HIDDEN);
		assertThat(scopeFeed(FeedScope.FOLLOWING, null, null)).isEmpty();
		setForumStatus(followed.id(), ForumStatus.VISIBLE);
		assertThat(scopeFeed(FeedScope.FOLLOWING, null, null)).hasSize(5);

		follows.unfollow(followed.id());
		assertThat(scopeFeed(FeedScope.FOLLOWING, null, null)).isEmpty();
	}

	private void setCounts(UUID postId, int likes, int reposts) {
		entityManager.flush();
		jdbcTemplate.update("update posts set like_count = ?, repost_count = ? where id = ?", likes, reposts, postId);
		entityManager.clear();
	}

	private List<UUID> sorted(UUID forumId, FeedScope scope, List<PostSort> sorts, int limit) {
		List<UUID> collected = new java.util.ArrayList<>();
		String cursor = null;
		do {
			var page = feed.listPosts(new PostFeedRequest(null, null, forumId, null, null, null, sorts, limit, cursor, scope));
			page.items().forEach(item -> collected.add(item.id()));
			cursor = page.nextCursor();
		} while (cursor != null);
		return collected;
	}

	@Test
	void likedAndRepostedSortsWorkInTheFollowingAndForumFeedsWithTheirFilters() {
		ForumResponse followed = openForum("siralama-forumu", GAME_ID);
		ForumResponse other = openForum("siralanmayan-forum", OTHER_GAME_ID);
		follows.follow(followed.id());
		UUID quiet = thread(followed.id(), "sessiz", null).id();
		UUID liked = thread(followed.id(), "beğenilen", null).id();
		UUID shared = thread(followed.id(), "paylaşılan", null).id();
		UUID outside = thread(other.id(), "takip dışı ama çok beğenilen", null).id();
		setCounts(quiet, 0, 0);
		setCounts(liked, 8, 1);
		setCounts(shared, 3, 6);
		setCounts(outside, 99, 99);

		for (int size = 1; size <= 3; size++) {
			assertThat(sorted(null, FeedScope.FOLLOWING, List.of(PostSort.MOST_LIKED), size))
					.containsExactly(liked, shared, quiet);
			assertThat(sorted(followed.id(), null, List.of(PostSort.MOST_REPOSTED), size))
					.containsExactly(shared, liked, quiet);
		}
		assertThat(sorted(null, FeedScope.ALL, List.of(PostSort.MOST_LIKED), 10).getFirst()).isEqualTo(outside);

		setForumStatus(followed.id(), ForumStatus.HIDDEN);
		assertThat(sorted(null, FeedScope.ALL, List.of(PostSort.MOST_REPOSTED), 10)).containsExactly(outside);
	}

	@Test
	void followingFeedNeedsASessionAndIgnoresOtherUsersFollows() {
		ForumResponse forum = openForum("baskasinin-forumu", GAME_ID);
		thread(forum.id(), "konu", null);
		follows.follow(forum.id());

		UUID stranger = UUID.randomUUID();
		when(currentUser.findUserId()).thenReturn(Optional.of(stranger));
		assertThat(scopeFeed(FeedScope.FOLLOWING, null, null)).isEmpty();

		when(currentUser.findUserId()).thenReturn(Optional.empty());
		assertThatThrownBy(() -> scopeFeed(FeedScope.FOLLOWING, null, null))
				.isInstanceOf(AuthenticationRequiredException.class);
		assertThat(scopeFeed(FeedScope.ALL, null, null)).isNotEmpty();
	}

	@Test
	void memberOpensAThreadInAGeneralForumWithAnOptionalGame() {
		ForumResponse general = openForum("genel-forum", null);

		PostResponse plain = thread(general.id(), "konu", null);
		PostResponse withGame = thread(general.id(), "oyunlu konu", GAME_ID);

		assertThat(plain.forumId()).isEqualTo(general.id());
		assertThat(plain.gameId()).isNull();
		assertThat(withGame.gameId()).isEqualTo(GAME_ID);
		verify(gameCatalog).isAvailable(GAME_ID);
	}

	@Test
	void threadInAGameForumInheritsTheGameWithoutACatalogCall() {
		ForumResponse gameForum = openForum("oyun-forumu", GAME_ID);
		org.mockito.Mockito.clearInvocations(gameCatalog);

		PostResponse inherited = thread(gameForum.id(), "konu", null);
		PostResponse explicit = thread(gameForum.id(), "ikinci konu", GAME_ID);

		assertThat(inherited.gameId()).isEqualTo(GAME_ID);
		assertThat(explicit.gameId()).isEqualTo(GAME_ID);
		verify(gameCatalog, never()).isAvailable(any());
	}

	@Test
	void threadCannotContradictTheGameOfItsForum() {
		ForumResponse gameForum = openForum("oyun-forumu-2", GAME_ID);
		UUID forumId = gameForum.id();

		assertThatThrownBy(() -> thread(forumId, "yanlış oyun", OTHER_GAME_ID))
				.isInstanceOf(ForumGameMismatchException.class);
	}

	@Test
	void gameLinkOfAGameForumThreadCannotBeChangedOrRemoved() {
		ForumResponse gameForum = openForum("oyun-forumu-3", GAME_ID);
		PostResponse created = thread(gameForum.id(), "konu", null);
		UUID postId = created.id();

		assertThat(posts.linkGame(postId, new LinkGameRequest(GAME_ID)).gameId()).isEqualTo(GAME_ID);
		assertThatThrownBy(() -> linkGame(postId, OTHER_GAME_ID))
				.isInstanceOf(ForumGameMismatchException.class);
		assertThatThrownBy(() -> posts.unlinkGame(postId)).isInstanceOf(ForumGameMismatchException.class);
	}

	@Test
	void gameLinkOfAGeneralForumThreadStaysFree() {
		ForumResponse general = openForum("genel-forum-2", null);
		PostResponse created = thread(general.id(), "konu", GAME_ID);
		UUID postId = created.id();

		assertThat(posts.linkGame(postId, new LinkGameRequest(OTHER_GAME_ID)).gameId()).isEqualTo(OTHER_GAME_ID);
		posts.unlinkGame(postId);
		entityManager.flush();
		entityManager.clear();
		assertThat(feed.getPost(postId).gameId()).isNull();
	}

	@Test
	void threadsRequireAnExistingVisibleForum() {
		ForumResponse closed = openForum("kapali-forum", null);
		setForumStatus(closed.id(), ForumStatus.HIDDEN);
		UUID closedId = closed.id();
		UUID unknownId = UUID.randomUUID();

		assertThatThrownBy(() -> thread(closedId, "konu", null)).isInstanceOf(ForumNotFoundException.class);
		assertThatThrownBy(() -> thread(unknownId, "konu", null)).isInstanceOf(ForumNotFoundException.class);
	}

	@Test
	void feedCanBeFilteredByForum() {
		ForumResponse first = openForum("forum-bir", null);
		ForumResponse second = openForum("forum-iki", null);
		PostResponse inFirst = thread(first.id(), "birinci", null);
		thread(second.id(), "ikinci", null);
		posts.createPost(new CreatePostRequest("forum dışı", null, null, null, null, null));
		entityManager.flush();
		entityManager.clear();

		List<UUID> ids = feed.listPosts(forumFeed(first.id())).items().stream().map(PostViewResponse::id).toList();

		assertThat(ids).containsExactly(inFirst.id());
		assertThat(feed.listPosts(forumFeed(first.id())).items().getFirst().forumId()).isEqualTo(first.id());
		assertThat(feed.getPost(inFirst.id()).forumId()).isEqualTo(first.id());
	}

	@Test
	void hiddenForumHidesItsThreadsEverywhereAndShowsThemAgainWhenReopened() {
		ForumResponse forum = openForum("gizlenecek-forum", null);
		PostResponse inForum = thread(forum.id(), "gizlenecek konu", null);
		PostResponse outside = posts.createPost(new CreatePostRequest("dışarıdaki", null, null, null, null, null));
		CreateCommentRequest comment = new CreateCommentRequest("yorum", null);
		comments.createComment(inForum.id(), comment);
		entityManager.flush();
		entityManager.clear();
		UUID threadId = inForum.id();

		setForumStatus(forum.id(), ForumStatus.HIDDEN);

		List<UUID> publicFeed = feed.listPosts(forumFeed(null)).items().stream().map(PostViewResponse::id).toList();
		assertThat(publicFeed).containsExactly(outside.id());
		assertThat(feed.listPosts(forumFeed(forum.id())).items()).isEmpty();
		assertThat(feed.listUserPosts(member, forumFeed(null)).items()).extracting(PostViewResponse::id)
				.containsExactly(outside.id());
		// Gizli forumun konusu sahibine bile görünmez ve etkileşime kapalıdır.
		assertThatThrownBy(() -> feed.getPost(threadId)).isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> likes.like(threadId)).isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> comments.createComment(threadId, comment)).isInstanceOf(PostNotFoundException.class);

		setForumStatus(forum.id(), ForumStatus.VISIBLE);
		assertThat(feed.listPosts(forumFeed(forum.id())).items()).extracting(PostViewResponse::id).containsExactly(threadId);
		assertThat(feed.getPost(threadId).forumId()).isEqualTo(forum.id());
	}

	@Test
	void forumSlugMustBeLowercaseKebabCase() {
		ForumResponse forum = openForum("kisitlar", null);

		assertThatThrownBy(() -> jdbcTemplate.update("update forums set slug = 'Bozuk Slug' where id = ?", forum.id()))
				.hasMessageContaining("ck_forums_slug");
	}

	@Test
	void forumStatusIsLimitedToVisibleAndHidden() {
		ForumResponse forum = openForum("kisitlar-durum", null);

		assertThatThrownBy(() -> jdbcTemplate.update("update forums set status = 'DELETED' where id = ?", forum.id()))
				.hasMessageContaining("ck_forums_status");
	}

	@Test
	void newTopicRequiresATitleThatCanBeEditedButNotCleared() {
		UUID forumId = openForum("baslikli-konular", null).id();

		CreatePostRequest untitled = new CreatePostRequest("gövde", null, null, forumId, null, null);
		CreatePostRequest blankTitle = new CreatePostRequest("gövde", null, null, forumId, null, "   ");

		assertThatThrownBy(() -> posts.createPost(untitled)).isInstanceOf(ForumTopicRuleException.class);
		assertThatThrownBy(() -> posts.createPost(blankTitle)).isInstanceOf(ForumTopicRuleException.class);

		PostResponse topic = posts.createPost(new CreatePostRequest("gövde", null, null, forumId, null, "  Rehber arıyorum  "));
		UUID topicId = topic.id();
		assertThat(topic.title()).isEqualTo("Rehber arıyorum");
		assertThat(feed.getPost(topicId).title()).isEqualTo("Rehber arıyorum");
		assertThat(feed.getPost(topicId).contentType()).isNull();

		assertThat(posts.updatePost(topicId, new UpdatePostRequest("gövde", null, " Yeni başlık ")).title())
				.isEqualTo("Yeni başlık");
		UpdatePostRequest clearTitle = new UpdatePostRequest("gövde", null, "  ");
		assertThatThrownBy(() -> posts.updatePost(topicId, clearTitle)).isInstanceOf(ForumTopicRuleException.class);
	}

	@Test
	void plainPostsStillCannotCarryATitle() {
		CreatePostRequest titled = new CreatePostRequest("düz gönderi", null, null, null, null, "Başlık");
		assertThatThrownBy(() -> posts.createPost(titled)).isInstanceOf(GameContentRuleException.class);

		UUID plain = posts.createPost(new CreatePostRequest("düz gönderi", null, null, null, null, null)).id();
		entityManager.flush();
		assertThatThrownBy(() -> jdbcTemplate.update("update posts set title = 'x' where id = ?", plain))
				.hasMessageContaining("ck_posts_title");
	}

	@Test
	void untitledTopicsOpenedBeforeTitlesStayValidAndCanGainOne() {
		UUID forumId = openForum("eski-konular", null).id();
		UUID legacy = thread(forumId, "eski konu", null).id();
		entityManager.flush();
		jdbcTemplate.update("update posts set title = null where id = ?", legacy);
		entityManager.clear();

		assertThat(feed.getPost(legacy).title()).isNull();
		assertThat(posts.updatePost(legacy, new UpdatePostRequest("eski konu", null, "Artık başlıklı")).title())
				.isEqualTo("Artık başlıklı");
	}

	@Test
	void lastActivityIsTheNewestVisibleReplyOrTheOpeningAndOnlyForTopics() {
		UUID forumId = openForum("son-etkinlik", null).id();
		PostResponse quiet = thread(forumId, "sessiz", null);
		PostResponse busy = thread(forumId, "hareketli", null);
		UUID outside = posts.createPost(new CreatePostRequest("forum dışı", null, null, null, null, null)).id();
		comments.createComment(busy.id(), new CreateCommentRequest("görünür yanıt", null));
		comments.createComment(busy.id(), new CreateCommentRequest("gizlenecek yanıt", null));
		entityManager.flush();
		// PostgreSQL mikro saniye saklar; karşılaştırma aynı hassasiyette yapılır.
		Instant visibleAt = busy.createdAt().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
		jdbcTemplate.update("update comments set created_at = ? where post_id = ? and body = 'görünür yanıt'",
				java.sql.Timestamp.from(visibleAt), busy.id());
		jdbcTemplate.update("update comments set created_at = ?, status = 'HIDDEN' where post_id = ? and body = 'gizlenecek yanıt'",
				java.sql.Timestamp.from(visibleAt.plusSeconds(600)), busy.id());
		entityManager.clear();

		java.util.Map<UUID, Instant> activity = new java.util.HashMap<>();
		feed.listPosts(forumFeed(forumId)).items().forEach(item -> activity.put(item.id(), item.lastActivityAt()));
		assertThat(activity).containsEntry(quiet.id(), feed.getPost(quiet.id()).createdAt())
				.containsEntry(busy.id(), visibleAt);
		assertThat(feed.getPost(outside).lastActivityAt()).isNull();
	}

	@Test
	void forumWithThreadsCannotBeDeleted() {
		ForumResponse forum = openForum("kisitlar-silme", null);
		thread(forum.id(), "konu", null);
		entityManager.flush();

		assertThatThrownBy(() -> jdbcTemplate.update("delete from forums where id = ?", forum.id()))
				.hasMessageContaining("fk_posts_forum");
	}
}
