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

	/**
	 * Raporlanan hedefin moderatöre gösterilecek özetini döndürür: haber için başlık ve gövde, yorum için yorum metni ve
	 * bağlı olduğu haberin başlığı. Durum filtresi uygulanmaz çünkü kaldırılmış hedef de incelenebilmelidir.
	 *
	 * @throws ModeratorRequiredException çağıran moderatör ya da yönetici değilse (403)
	 * @throws ContentNotFoundException haber yoksa ya da silinmişse (404)
	 * @throws CommentNotFoundException yorum yoksa (404)
	 */
	@Transactional(readOnly = true)
	public ModerationTargetResponse target(ReportTargetType targetType, UUID targetId) {
		// Yetki içerik okunmadan önce denetlenir: yetkisiz kullanıcı için hedefin var olup olmadığı bile sızmaz.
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
		// Yorumun bağlı olduğu haber silinmişse yorum da önizlenemez (404).
		Content content = loadContent(comment.getContentId());
		return new ModerationTargetResponse(targetType, targetId, content.getId(), content.getType(),
				titleOf(primaryText(content)), comment.getBody(), comment.getStatus().name(), comment.getAuthorId());
	}

	/** Silinmemiş haberi yükler; durum (taslak, kaldırılmış) önemsizdir. */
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
