package com.ltz.content.application.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.response.ModerationTargetResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentComment;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.ReportTargetType;
import com.ltz.content.domain.exception.CommentNotFoundException;
import com.ltz.content.domain.exception.ContentNotFoundException;
import com.ltz.content.domain.exception.ModeratorRequiredException;
import com.ltz.content.infrastructure.persistence.repository.ContentCommentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Admin moderasyon kuyruğunun hedef önizlemesi: raporlanan haber ya da haber yorumu, durumu ne olursa olsun (kaldırılmış
 * dahil) yalnız {@code MODERATOR}/{@code ADMIN} rolüne gösterilir. Silinmiş (soft delete) haber 404'tür.
 */
@Service
public class ModerationTargetService {

	private final ContentRepository contentRepository;
	private final ContentTranslationRepository translationRepository;
	private final ContentCommentRepository commentRepository;
	private final CurrentUserPort currentUser;

	public ModerationTargetService(ContentRepository contentRepository, ContentTranslationRepository translationRepository,
			ContentCommentRepository commentRepository, CurrentUserPort currentUser) {
		this.contentRepository = contentRepository;
		this.translationRepository = translationRepository;
		this.commentRepository = commentRepository;
		this.currentUser = currentUser;
	}

	@Transactional(readOnly = true)
	public ModerationTargetResponse target(ReportTargetType targetType, UUID targetId) {
		currentUser.requireUserId();
		if (!currentUser.hasAdminRole() && !currentUser.hasModeratorRole()) {
			throw new ModeratorRequiredException();
		}
		if (targetType == ReportTargetType.NEWS) {
			Content content = loadContent(targetId);
			ContentTranslation text = primaryText(content);
			return new ModerationTargetResponse(targetType, targetId, targetId, content.getType(), titleOf(text),
					text == null ? null : text.getBody(), content.getStatus().name(), content.getAuthorId());
		}
		ContentComment comment = commentRepository.findById(targetId).orElseThrow(CommentNotFoundException::new);
		Content content = loadContent(comment.getContentId());
		return new ModerationTargetResponse(targetType, targetId, content.getId(), content.getType(),
				titleOf(primaryText(content)), comment.getBody(), comment.getStatus().name(), comment.getAuthorId());
	}

	private Content loadContent(UUID contentId) {
		return contentRepository.findByIdAndDeletedAtIsNull(contentId).orElseThrow(ContentNotFoundException::new);
	}

	/** Varsayılan dildeki metin; yoksa ilk çeviri. */
	private ContentTranslation primaryText(Content content) {
		List<ContentTranslation> translations = translationRepository.findByIdContentId(content.getId());
		return translations.stream()
				.filter(translation -> translation.getId().locale().equals(content.getDefaultLocale()))
				.findFirst()
				.orElse(translations.isEmpty() ? null : translations.getFirst());
	}

	private static String titleOf(ContentTranslation text) {
		return text == null ? null : text.getTitle();
	}
}
