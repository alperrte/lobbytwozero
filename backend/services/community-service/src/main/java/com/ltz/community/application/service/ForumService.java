package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.request.CreateForumRequest;
import com.ltz.community.api.dto.request.ForumListRequest;
import com.ltz.community.api.dto.request.UpdateForumRequest;
import com.ltz.community.api.dto.response.ForumPageResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.port.ForumSearchCriteria;
import com.ltz.community.application.port.GameCatalogPort;
import com.ltz.community.application.service.TimeIdCursor.Position;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.exception.AuthenticationRequiredException;
import com.ltz.community.domain.exception.ForumGameRequiredException;
import com.ltz.community.domain.exception.ForumGameTakenException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ForumSlugTakenException;
import com.ltz.community.domain.exception.GameNotAvailableException;
import com.ltz.community.domain.exception.ModeratorRequiredException;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.ForumSpecifications;

/**
 * Oyun forumları (COM-19). Forum oluşturma ve güncelleme/gizleme yalnız moderatör ya da yöneticiye açıktır; okuma
 * (liste ve detay) herkese açıktır ve yalnız VISIBLE forumları gösterir (moderatör gizli forumu da görür). Forumun
 * {@code slug} ve {@code gameId} alanları oluşturulduktan sonra değişmez; oyun ilişkisi game-service kataloğuna karşı
 * doğrulanır.
 */
@Service
public class ForumService {

	static final int DEFAULT_LIMIT = 20;

	static final int SLUG_ATTEMPTS = 5;

	private final ForumRepository forumRepository;
	private final GameCatalogPort gameCatalog;
	private final ForumViewAssembler forumViews;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	private final GameLinkedWriter gameLinkedWriter;

	public ForumService(ForumRepository forumRepository, GameCatalogPort gameCatalog, ForumViewAssembler forumViews,
			CurrentUserPort currentUser, GameLinkedWriter gameLinkedWriter, Clock clock) {
		this.forumRepository = forumRepository;
		this.gameLinkedWriter = gameLinkedWriter;
		this.gameCatalog = gameCatalog;
		this.forumViews = forumViews;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Dış servis çağrısı (gameId doğrulaması) bağlantı havuzunu tutmasın diye bilinçli olarak transaction
	 * dışındadır; yalnız {@code save} kendi kısa transaction'ında çalışır. Bir oyunun en fazla bir forumu olur (gizli forum
	 * da sayılır); {@code slug} verilmezse başlıktan benzersiz üretilir. Eşzamanlı yarışı (aynı oyun ya da aynı slug)
	 * veritabanı UNIQUE kısıtları yakalar.
	 */
	public ForumResponse createForum(CreateForumRequest request) {
		UUID creatorId = currentUser.requireUserId();
		requireModerator();
		UUID gameId = request.gameId();
		// Yeni forum her zaman bir oyuna bağlanır (HTTP katmanındaki @NotNull'a ek savunma); eski oyunsuz forumlar etkilenmez.
		if (gameId == null) {
			throw new ForumGameRequiredException();
		}
		if (forumRepository.existsByGameId(gameId)) {
			throw new ForumGameTakenException();
		}
		if (!gameCatalog.isAvailable(gameId)) {
			throw new GameNotAvailableException();
		}
		String title = request.title().strip();
		String slug = request.slug() == null ? uniqueSlug(title) : requireFreeSlug(request.slug());
		Forum forum = Forum.open(creatorId, gameId, slug, title, normalizeDescription(request.description()),
				Instant.now(clock));
		Forum saved;
		try {
			saved = gameLinkedWriter.saveForum(forum);
		} catch (DataIntegrityViolationException _) {
			if (forumRepository.existsByGameId(gameId)) {
				throw new ForumGameTakenException();
			}
			throw new ForumSlugTakenException();
		}
		return forumViews.assemble(saved, creatorId);
	}

	/** Moderatörün verdiği slug başka bir forumda kullanılıyorsa 409; boşsa aynen döner. */
	private String requireFreeSlug(String slug) {
		if (forumRepository.existsBySlug(slug)) {
			throw new ForumSlugTakenException();
		}
		return slug;
	}

	/** Başlıktan üretilen kısaltma; doluysa rastgele ekli adaylar denenir (36^6 olasılık; pratikte ilk denemede biter). */
	private String uniqueSlug(String title) {
		String base = ForumSlugs.fromTitle(title);
		if (!forumRepository.existsBySlug(base)) {
			return base;
		}
		for (int attempt = 0; attempt < SLUG_ATTEMPTS; attempt++) {
			String candidate = ForumSlugs.withSuffix(base);
			if (!forumRepository.existsBySlug(candidate)) {
				return candidate;
			}
		}
		throw new ForumSlugTakenException();
	}

	/**
	 * Forumun başlığını, açıklamasını ya da durumunu (VISIBLE/HIDDEN) günceller; yalnız istekte verilen alanlar değişir.
	 * Moderatör ya da yönetici gerekir (403); forum yoksa 404. {@code slug} ve {@code gameId} değişmez.
	 */
	@Transactional
	public ForumResponse updateForum(UUID forumId, UpdateForumRequest request) {
		UUID actorId = currentUser.requireUserId();
		requireModerator();
		Forum forum = forumRepository.findById(forumId).orElseThrow(ForumNotFoundException::new);
		forum.update(request.title() == null ? null : request.title().strip(),
				normalizeDescription(request.description()), request.status(), Instant.now(clock));
		return forumViews.assemble(forumRepository.save(forum), actorId);
	}

	/** Forum detayı; gizli forum yalnız moderatör rolündeki çağırana görünür, diğerlerine 404 döner. */
	@Transactional(readOnly = true)
	public ForumResponse getForum(UUID forumId) {
		Forum forum = forumRepository.findById(forumId)
				.filter(found -> found.isVisible() || currentUser.hasModeratorRole())
				.orElseThrow(ForumNotFoundException::new);
		return forumViews.assemble(forum, currentUser.findUserId().orElse(null));
	}

	/**
	 * Herkese açık forum listesi (yalnız VISIBLE); eskiden yeniye keyset sayfalanır. Oyun, arama metni ve takip filtreleri
	 * isteğe bağlıdır; "takip ettiklerim" filtresi oturum gerektirir (misafire 401). Geçersiz imleç 400 döner.
	 */
	@Transactional(readOnly = true)
	public ForumPageResponse listForums(ForumListRequest request) {
		int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
		Position after = request.cursor() == null ? null : TimeIdCursor.decode(request.cursor());
		UUID viewerId = currentUser.findUserId().orElse(null);
		if (Boolean.TRUE.equals(request.followed()) && viewerId == null) {
			throw new AuthenticationRequiredException("Sign in to see the forums you follow.");
		}
		// Misafir hiçbir forumu takip etmez: followed=false onun için filtresizdir.
		ForumSearchCriteria criteria = new ForumSearchCriteria(request.gameId(),
				request.gameIds() == null ? Set.of() : Set.copyOf(request.gameIds()), searchText(request.q()), viewerId,
				viewerId == null ? null : request.followed(), after == null ? null : after.createdAt(),
				after == null ? null : after.id());
		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır (ayrı COUNT sorgusu yok).
		List<Forum> rows = forumRepository.findBy(ForumSpecifications.visible(criteria),
				query -> query.sortBy(ForumSpecifications.oldestFirst()).limit(limit + 1).all());
		boolean hasMore = rows.size() > limit;
		List<Forum> forums = hasMore ? rows.subList(0, limit) : rows;
		Forum last = forums.isEmpty() ? null : forums.getLast();
		String nextCursor = hasMore ? TimeIdCursor.encode(last.getCreatedAt(), last.getId()) : null;
		return new ForumPageResponse(forumViews.assemble(forums, viewerId), nextCursor);
	}

	/** Boşluklar kırpılır; boş arama "arama yok" sayılır. */
	private static String searchText(String raw) {
		return raw == null || raw.isBlank() ? null : raw.strip();
	}

	/** Çağıran MODERATOR ya da ADMIN değilse 403 ({@link ModeratorRequiredException}). */
	private void requireModerator() {
		if (!currentUser.hasModeratorRole()) {
			throw new ModeratorRequiredException();
		}
	}

	/** Boş açıklama "açıklama yok" sayılır. */
	private static String normalizeDescription(String raw) {
		if (raw == null) {
			return null;
		}
		String text = raw.strip();
		return text.isEmpty() ? null : text;
	}
}
