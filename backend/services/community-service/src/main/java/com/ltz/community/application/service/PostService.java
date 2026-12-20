package com.ltz.community.application.service;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.request.CreatePostRequest;
import com.ltz.community.api.dto.request.LinkGameRequest;
import com.ltz.community.api.dto.request.UpdatePostRequest;
import com.ltz.community.api.dto.response.PostResponse;
import com.ltz.community.application.mapper.PostMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.port.GameCatalogPort;
import com.ltz.community.application.port.GameContentQuotaPort;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.PostStatus;
import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.exception.ForumGameMismatchException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ForumTopicRuleException;
import com.ltz.community.domain.exception.GameContentRuleException;
import com.ltz.community.domain.exception.GameNotAvailableException;
import com.ltz.community.domain.exception.PostNotEditableException;
import com.ltz.community.domain.exception.TooManyGameContentException;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.PostImageRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * Gönderi yazma akışı: oluşturma (sıradan gönderi, forum konusu, oyuna bağlı türlü içerik), düzenleme, oyun bağlantısı
 * ekleme/kaldırma ve silme. Yalnız sahibi işlem yapabilir ({@link PostAccess}): başkasının görünür gönderisine
 * dokunmak 403, görünmeyene dokunmak 404 olur. Oyun doğrulaması game-service kataloğundan ({@link GameCatalogPort})
 * gelir; oyun kimliği taşıma engelinin denetlendiği yazımlar {@link GameLinkedWriter} üzerinden yapılır.
 */
@Service
public class PostService {

	/** Kullanıcı başına saatlik türlü içerik (GAME-11) oluşturma sınırı; silinen içerik de sayılır (sil-yeniden-oluştur ile aşılamaz). */
	static final int MAX_GAME_CONTENT_PER_HOUR = 10;

	/** Easter egg kaynak bağlantısının izin verilen en büyük uzunluğu (karakter). */
	private static final int MAX_SOURCE_LINK_LENGTH = 500;

	private static final String TITLE_NOT_ALLOWED = "A title is only allowed on game content or forum topics.";
	private static final String FORUM_TOPIC_TITLE_REQUIRED = "A forum topic requires a title.";
	private static final String GAME_CONTENT_TITLE_REQUIRED = "Game content requires a title.";

	private final PostRepository postRepository;
	private final PostImageRepository postImageRepository;
	private final ForumRepository forumRepository;
	private final PostAccess postAccess;
	private final PostMapper postMapper;
	private final CurrentUserPort currentUser;
	private final GameCatalogPort gameCatalog;
	private final GameContentQuotaPort gameContentQuota;
	private final GameLinkedWriter gameLinkedWriter;
	private final Clock clock;

	public PostService(PostRepository postRepository, PostImageRepository postImageRepository,
			ForumRepository forumRepository, PostAccess postAccess, PostMapper postMapper, CurrentUserPort currentUser,
			GameCatalogPort gameCatalog, GameContentQuotaPort gameContentQuota, GameLinkedWriter gameLinkedWriter, Clock clock) {
		this.postRepository = postRepository;
		this.postImageRepository = postImageRepository;
		this.forumRepository = forumRepository;
		this.postAccess = postAccess;
		this.postMapper = postMapper;
		this.currentUser = currentUser;
		this.gameCatalog = gameCatalog;
		this.gameContentQuota = gameContentQuota;
		this.gameLinkedWriter = gameLinkedWriter;
		this.clock = clock;
	}

	/**
	 * Dış servis çağrısı (gameId doğrulaması) bağlantı havuzunu (küçük) tutmasın diye bilinçli olarak
	 * transaction dışındadır; yalnız {@code save} kendi kısa transaction'ında çalışır.
	 *
	 * <p>İstek türüne göre üç koldan birine gider: {@code contentType} varsa oyuna bağlı türlü içerik, {@code forumId}
	 * varsa forum konusu, ikisi de yoksa sıradan gönderi. Sıradan gönderide başlık verilemez.
	 *
	 * @throws GameContentRuleException sıradan gönderiye başlık verildiyse (422)
	 */
	public PostResponse createPost(CreatePostRequest request) {
		UUID authorId = currentUser.requireUserId();
		if (request.contentType() != null) {
			return createGameContent(authorId, request);
		}
		if (request.forumId() != null) {
			return createForumTopic(authorId, request);
		}
		requireTitleAllowed(request.title() == null);
		UUID gameId = resolveGameId(null, request.gameId());
		Post post = Post.publishInForum(authorId, null, request.body().strip(), gameId, request.category(),
				Instant.now(clock));
		return postMapper.toResponse(gameLinkedWriter.savePost(post));
	}

	/** Forum konusu (COM-19): başlık zorunludur (V186); konu forumun oyununu miras alır. */
	private PostResponse createForumTopic(UUID authorId, CreatePostRequest request) {
		String title = normalizedTitle(request);
		if (title.isEmpty()) {
			throw new ForumTopicRuleException(FORUM_TOPIC_TITLE_REQUIRED);
		}
		Forum forum = requireVisibleForum(request.forumId());
		UUID gameId = resolveGameId(forum, request.gameId());
		Post post = Post.publishForumTopic(authorId, forum.getId(), title, request.body().strip(), gameId,
				request.category(), Instant.now(clock));
		return postMapper.toResponse(gameLinkedWriter.savePost(post));
	}

	/**
	 * Oyuna bağlı türlü içerik (GAME-11): başlık ve {@code gameId} zorunludur, forum konusu olamaz. Oyun, mevcut COM-14
	 * doğrulamasıyla katalogda aranır (kesintide 503); kota dış çağrıdan önce denetlenir.
	 */
	private PostResponse createGameContent(UUID authorId, CreatePostRequest request) {
		if (request.forumId() != null) {
			throw new GameContentRuleException("Game content cannot be opened as a forum topic.");
		}
		if (request.gameId() == null) {
			throw new GameContentRuleException("Game content requires a gameId.");
		}
		String title = normalizedTitle(request);
		if (title.isEmpty()) {
			throw new GameContentRuleException(GAME_CONTENT_TITLE_REQUIRED);
		}
		validateSource(request.contentType(), request.body());
		Instant now = Instant.now(clock);
		if (postRepository.countByAuthorIdAndContentTypeIsNotNullAndCreatedAtAfter(authorId,
				now.minus(Duration.ofHours(1))) >= MAX_GAME_CONTENT_PER_HOUR) {
			throw new TooManyGameContentException();
		}
		requireAvailableGame(request.gameId());
		Post post = Post.publishGameContent(authorId, request.gameId(), request.contentType(), title,
				request.body().strip(), now);
		return postMapper.toResponse(gameContentQuota.saveWithinQuota(post, now.minus(Duration.ofHours(1)),
				MAX_GAME_CONTENT_PER_HOUR));
	}

	/**
	 * Gönderinin gövdesini düzenler; başlık ve kategori yalnız istekte verilmişse değişir. Yalnız sahibi ve yalnız
	 * VISIBLE, repost olmayan gönderi düzenlenebilir. Türlü içerikte gövde kuralı ({@link #validateSource}) da uygulanır.
	 *
	 * @throws PostNotEditableException gönderi gizli ya da repost ise (409)
	 */
	@Transactional
	public PostResponse updatePost(UUID postId, UpdatePostRequest request) {
		Post post = postAccess.loadOwned(postId, currentUser.requireUserId());
		requireEditable(post);
		Instant now = Instant.now(clock);
		if (request.title() != null) {
			editTitle(post, request.title(), now);
		}
		validateSource(post.getContentType(), request.body());
		post.editBody(request.body().strip(), now);
		if (request.category() != null) {
			post.changeCategory(request.category(), now);
		}
		return postMapper.toResponse(postRepository.save(post));
	}

	/**
	 * Easter egg içeriğinin kaynak satırını denetler. Gövdenin son satırı {@code Source:} ile başlıyorsa, bu satır
	 * açıklamadan sonra gelmeli ve en çok {@value #MAX_SOURCE_LINK_LENGTH} karakterlik bir HTTPS bağlantısı olmalıdır;
	 * aksi halde 422 döner. Başka türlerde ya da kaynak satırı yoksa hiçbir şey denetlenmez.
	 */
	private static void validateSource(GameContentType type, String body) {
		if (type != GameContentType.EASTER_EGGS) {
			return;
		}
		String value = body.strip();
		String last = value.substring(value.lastIndexOf('\n') + 1);
		if (!last.startsWith("Source:")) {
			return;
		}
		String link = last.substring("Source:".length()).strip();
		if (value.lastIndexOf('\n') > 0 && link.length() <= MAX_SOURCE_LINK_LENGTH && isHttpsSource(link)) {
			return;
		}
		throw new GameContentRuleException("Easter Egg source must be an HTTPS URL after the description.");
	}

	/**
	 * Bağlantı geçerli bir HTTPS adresi mi: şema {@code https}, ana makine dolu ve kullanıcı bilgisi ({@code user:pass@})
	 * yok. Ayrıştırılamayan metin geçersiz sayılır.
	 */
	private static boolean isHttpsSource(String link) {
		try {
			URI uri = URI.create(link);
			return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null;
		} catch (IllegalArgumentException _) {
			return false;
		}
	}

	/** Türlü içerik ve forum konusu başlığı düzenlenebilir (başlıksız eski konuya başlık eklenebilir); boşaltılamaz. */
	private static void editTitle(Post post, String rawTitle, Instant now) {
		requireTitleAllowed(post.acceptsTitle());
		String title = rawTitle.strip();
		if (title.isEmpty()) {
			if (post.isGameContent()) {
				throw new GameContentRuleException(GAME_CONTENT_TITLE_REQUIRED);
			}
			throw new ForumTopicRuleException(FORUM_TOPIC_TITLE_REQUIRED);
		}
		post.editTitle(title, now);
	}

	/** Başlık yalnız oyun içeriğinde ya da forum konusunda kullanılabilir; {@code allowed} false ise 422 fırlatılır. */
	private static void requireTitleAllowed(boolean allowed) {
		if (!allowed) {
			throw new GameContentRuleException(TITLE_NOT_ALLOWED);
		}
	}

	/** İstekteki başlığı kırpar; başlık yoksa boş metin döner (çağıran boşluğu kural hatasına çevirir). */
	private static String normalizedTitle(CreatePostRequest request) {
		return request.title() == null ? "" : request.title().strip();
	}

	/** Oyun bağlantısını ekler/değiştirir. Dış çağrı transaction dışındadır; çakışma {@code @Version} ile yakalanır. */
	public PostResponse linkGame(UUID postId, LinkGameRequest request) {
		Post post = postAccess.loadOwned(postId, currentUser.requireUserId());
		requireEditable(post);
		if (request.gameId().equals(post.getGameId())) {
			return postMapper.toResponse(post);
		}
		requireCompatibleWithForumGame(post, request.gameId());
		requireAvailableGame(request.gameId());
		post.linkGame(request.gameId(), Instant.now(clock));
		return postMapper.toResponse(gameLinkedWriter.savePost(post));
	}

	/**
	 * Gönderinin oyun bağlantısını kaldırır. Türlü içerik oyunundan ayrılamaz, oyuna bağlı forumun konusu da kendi
	 * forumunun oyunundan koparılamaz; ikisi de 422 döner.
	 */
	@Transactional
	public void unlinkGame(UUID postId) {
		Post post = postAccess.loadOwned(postId, currentUser.requireUserId());
		requireEditable(post);
		if (post.isGameContent()) {
			throw new GameContentRuleException("Game content must stay linked to its game.");
		}
		requireCompatibleWithForumGame(post, null);
		post.unlinkGame(Instant.now(clock));
		postRepository.save(post);
	}

	/** Gönderi soft delete edilir; ona bağlı görsel baytları da silinir (gönderi artık erişilemez). */
	@Transactional
	public void deletePost(UUID postId) {
		Post post = postAccess.loadOwnedForUpdate(postId, currentUser.requireUserId());
		post.markDeleted(Instant.now(clock));
		postRepository.save(post);
		postImageRepository.deleteByPostId(postId);
	}

	/** Repost düzenlenemez (içerik orijinale aittir); yalnız silinebilir. */
	private void requireEditable(Post post) {
		if (post.getStatus() != PostStatus.VISIBLE || post.isRepost()) {
			throw new PostNotEditableException();
		}
	}

	/** Forum VISIBLE değilse (yoksa ya da yönetimce gizlenmişse) konu açılamaz; varlığı sızdırmamak için 404 döner. */
	private Forum requireVisibleForum(UUID forumId) {
		return forumRepository.findById(forumId).filter(Forum::isVisible).orElseThrow(ForumNotFoundException::new);
	}

	/**
	 * Oyuna bağlı bir forumun konusu o oyuna bağlanır; çelişen bir {@code gameId} reddedilir. Forum oluşturulurken
	 * oyun kataloğuyla doğrulandığı için forumun oyunu için ayrıca katalog çağrısı yapılmaz.
	 */
	private UUID resolveGameId(Forum forum, UUID requestedGameId) {
		if (forum != null && forum.getGameId() != null) {
			if (requestedGameId != null && !requestedGameId.equals(forum.getGameId())) {
				throw new ForumGameMismatchException("The post must be linked to the game of its forum.");
			}
			return forum.getGameId();
		}
		if (requestedGameId != null) {
			requireAvailableGame(requestedGameId);
		}
		return requestedGameId;
	}

	/** Oyuna bağlı forumdaki bir konunun oyun bağlantısı değiştirilemez ve kaldırılamaz ({@code newGameId} null = kaldırma). */
	private void requireCompatibleWithForumGame(Post post, UUID newGameId) {
		if (post.getForumId() == null) {
			return;
		}
		forumRepository.findById(post.getForumId())
				.map(Forum::getGameId)
				.filter(forumGameId -> !forumGameId.equals(newGameId))
				.ifPresent(forumGameId -> {
					throw new ForumGameMismatchException("The post must stay linked to the game of its forum.");
				});
	}

	/** Oyunun katalogda yayında olduğunu doğrular; değilse 422 ({@link GameNotAvailableException}), katalog kesintisinde 503. */
	private void requireAvailableGame(UUID gameId) {
		if (!gameCatalog.isAvailable(gameId)) {
			throw new GameNotAvailableException();
		}
	}
}
