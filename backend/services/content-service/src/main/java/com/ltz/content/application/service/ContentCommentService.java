package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.CommentPageRequest;
import com.ltz.content.api.dto.request.CreateCommentRequest;
import com.ltz.content.api.dto.response.CommentPageResponse;
import com.ltz.content.api.dto.response.CommentResponse;
import com.ltz.content.application.port.ContentFeedPort.Position;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentComment;
import com.ltz.content.domain.exception.CommentAccessDeniedException;
import com.ltz.content.domain.exception.CommentNotFoundException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentCommentRepository;

/**
 * Haber yorumları (V200). Okuma yayımlanmış içerikte herkese açıktır (misafir dahil); yazma oturum ister ve yalnız yayımlanmış
 * içerikte yapılır. Yanıt tek seviyelidir: bir yanıta yanıt verilirse yeni yorum kök yorumun altına yerleşir. Yazar kendi
 * yorumunu siler; moderatör ve yönetici başkasının yorumunu kaldırır; başka herkes için 403. Silinmiş/kaldırılmış yorum metni
 * hiçbir okuma yolunda dönmez; görünür yanıtı varsa yer tutucu olarak listelenir, yoksa listelenmez.
 */
@Service
public class ContentCommentService {

	static final int DEFAULT_LIMIT = 50;

	private final ContentAccess contentAccess;
	private final ContentInteractionGuard guard;
	private final ContentCommentRepository commentRepository;
	private final ContentInteractionPort interactions;
	private final NewsInteractionEvents events;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentCommentService(ContentAccess contentAccess, ContentInteractionGuard guard,
			ContentCommentRepository commentRepository, ContentInteractionPort interactions, NewsInteractionEvents events,
			CurrentUserPort currentUser, Clock clock) {
		this.contentAccess = contentAccess;
		this.guard = guard;
		this.commentRepository = commentRepository;
		this.interactions = interactions;
		this.events = events;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Haberin yorumlarını listeler (eskiden yeniye, keyset sayfalama). Misafir de okuyabilir; içerik çağıran için görünür
	 * değilse 404. Silinmiş/kaldırılmış kök yorum, görünür yanıtı varsa metinsiz yer tutucu olarak döner; yanıt zinciri
	 * böylece bozulmaz.
	 */
	@Transactional(readOnly = true)
	public CommentPageResponse list(UUID contentId, CommentPageRequest request) {
		contentAccess.loadViewable(contentId, currentUser.findUserId().orElse(null));
		int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
		Position after = request.cursor() == null ? null : PublishedCursor.decodeCreated(request.cursor());
		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır (ayrı COUNT sorgusu yok).
		List<ContentComment> rows = after == null
				? commentRepository.firstPage(contentId, Limit.of(limit + 1))
				: commentRepository.pageAfter(contentId, after.publishedAt(), after.id(), Limit.of(limit + 1));
		boolean hasMore = rows.size() > limit;
		List<ContentComment> page = hasMore ? rows.subList(0, limit) : rows;

		// Görünmez kök yorumlardan hangisinin görünür yanıtı var: yalnız onlar yer tutucu olarak listelenir (tek sorgu).
		List<UUID> hiddenRoots = page.stream().filter(comment -> !comment.isVisible() && comment.getParentId() == null)
				.map(ContentComment::getId).toList();
		Set<UUID> placeholders = hiddenRoots.isEmpty() ? Set.of()
				: new HashSet<>(commentRepository.parentsWithVisibleReplies(hiddenRoots));
		List<CommentResponse> items = page.stream()
				.filter(comment -> comment.isVisible() || placeholders.contains(comment.getId()))
				.map(ContentCommentService::toResponse)
				.toList();
		// İmleç, filtrelemeden önceki son satırdan üretilir; gizlenen satır sayfalamada atlanmaz.
		String nextCursor = null;
		if (hasMore) {
			ContentComment last = page.getLast();
			nextCursor = PublishedCursor.encodeCreated(last.getCreatedAt(), last.getId());
		}
		return new CommentPageResponse(items, nextCursor, interactions.counts(contentId).comments());
	}

	/**
	 * Habere yorum ya da yanıt ekler. İçerik satır kilidiyle yüklenir; yorum, sayaç artışı ve bildirim olayı tek
	 * transaction'dadır. Yanıt tek seviyelidir: yanıtın yanıtı kök yorumun altına yerleşir.
	 *
	 * @throws InvalidContentRequestException metin boş ya da {@link ContentComment#MAX_BODY_LENGTH} karakterden uzunsa (400)
	 * @throws CommentNotFoundException yanıtlanan yorum o haberde yoksa ya da görünür değilse (404)
	 */
	@Transactional
	public CommentResponse create(UUID contentId, CreateCommentRequest request) {
		UUID userId = currentUser.requireUserId();
		Content content = guard.lockPublished(contentId, userId);
		String body = request.body() == null ? "" : request.body().strip();
		if (body.isEmpty() || body.length() > ContentComment.MAX_BODY_LENGTH) {
			throw new InvalidContentRequestException(
					"The comment must be between 1 and " + ContentComment.MAX_BODY_LENGTH + " characters.");
		}
		ContentComment target = null;
		UUID rootId = null;
		if (request.parentId() != null) {
			target = commentRepository.findByIdAndContentId(request.parentId(), contentId)
					.filter(ContentComment::isVisible)
					.orElseThrow(CommentNotFoundException::new);
			// Tek seviye: üst yorum zaten bir yanıtsa yeni yorum onun kökünün altına bağlanır.
			rootId = target.getParentId() == null ? target.getId() : target.getParentId();
		}
		// saveAndFlush: bildirim olayı yorumun kimliğini taşır; satır bu noktada yazılmış olmalıdır.
		ContentComment comment = commentRepository.saveAndFlush(
				ContentComment.write(contentId, rootId, userId, body, Instant.now(clock)));
		interactions.adjustCommentCount(contentId, 1);
		events.newsCommented(content, comment, target);
		return toResponse(comment);
	}

	/**
	 * Yorumu siler. Yazar kendi yorumunu siler; moderatör ya da yönetici başkasının yorumunu kaldırır. Yorum satırı kilitli
	 * okunur ve yalnız görünür yorum silinebilir (ikinci silme 404). Görünür yorum sayacı bir azalır.
	 *
	 * @throws CommentNotFoundException yorum o haberde yoksa ya da zaten görünür değilse (404)
	 * @throws CommentAccessDeniedException çağıran ne yazar ne moderatör/yönetici ise (403)
	 */
	@Transactional
	public void delete(UUID contentId, UUID commentId) {
		UUID userId = currentUser.requireUserId();
		contentAccess.loadViewable(contentId, userId);
		ContentComment comment = commentRepository.findForUpdate(commentId, contentId)
				.filter(ContentComment::isVisible)
				.orElseThrow(CommentNotFoundException::new);
		Instant now = Instant.now(clock);
		if (comment.isOwnedBy(userId)) {
			comment.deleteByAuthor(now);
		} else if (currentUser.hasModeratorRole() || currentUser.hasAdminRole()) {
			comment.remove(now);
		} else {
			throw new CommentAccessDeniedException();
		}
		commentRepository.save(comment);
		interactions.adjustCommentCount(contentId, -1);
	}

	/** Görünmeyen yorumun yazarı ve metni yanıta konmaz (yer tutucu); yalnız kimlik, durum ve zaman döner. */
	private static CommentResponse toResponse(ContentComment comment) {
		boolean visible = comment.isVisible();
		return new CommentResponse(comment.getId(), comment.getContentId(), comment.getParentId(),
				visible ? comment.getAuthorId() : null, visible ? comment.getBody() : null, comment.getStatus(),
				comment.getCreatedAt());
	}
}
