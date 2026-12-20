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

	@Transactional(readOnly = true)
	public CommentPageResponse list(UUID contentId, CommentPageRequest request) {
		contentAccess.loadViewable(contentId, currentUser.findUserId().orElse(null));
		int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
		Position after = request.cursor() == null ? null : PublishedCursor.decodeCreated(request.cursor());
		List<ContentComment> rows = after == null
				? commentRepository.firstPage(contentId, Limit.of(limit + 1))
				: commentRepository.pageAfter(contentId, after.publishedAt(), after.id(), Limit.of(limit + 1));
		boolean hasMore = rows.size() > limit;
		List<ContentComment> page = hasMore ? rows.subList(0, limit) : rows;

		List<UUID> hiddenRoots = page.stream().filter(comment -> !comment.isVisible() && comment.getParentId() == null)
				.map(ContentComment::getId).toList();
		Set<UUID> placeholders = hiddenRoots.isEmpty() ? Set.of()
				: new HashSet<>(commentRepository.parentsWithVisibleReplies(hiddenRoots));
		List<CommentResponse> items = page.stream()
				.filter(comment -> comment.isVisible() || placeholders.contains(comment.getId()))
				.map(ContentCommentService::toResponse)
				.toList();
		String nextCursor = null;
		if (hasMore) {
			ContentComment last = page.getLast();
			nextCursor = PublishedCursor.encodeCreated(last.getCreatedAt(), last.getId());
		}
		return new CommentPageResponse(items, nextCursor, interactions.counts(contentId).comments());
	}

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
			rootId = target.getParentId() == null ? target.getId() : target.getParentId();
		}
		ContentComment comment = commentRepository.saveAndFlush(
				ContentComment.write(contentId, rootId, userId, body, Instant.now(clock)));
		interactions.adjustCommentCount(contentId, 1);
		events.newsCommented(content, comment, target);
		return toResponse(comment);
	}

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

	private static CommentResponse toResponse(ContentComment comment) {
		boolean visible = comment.isVisible();
		return new CommentResponse(comment.getId(), comment.getContentId(), comment.getParentId(),
				visible ? comment.getAuthorId() : null, visible ? comment.getBody() : null, comment.getStatus(),
				comment.getCreatedAt());
	}
}
