package com.ltz.content.application.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.exception.ContentNotFoundException;
import com.ltz.content.domain.exception.InteractionNotAllowedException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * Oy ve yorum için içerik erişimi: içerik önce görünürlük kuralıyla yüklenir (başkasının taslağı ve kaldırılmış içerik 404;
 * varlık sızdırılmaz), sonra satır kilidiyle yeniden alınır; böylece aynı içeriğe eşzamanlı oy/yorumlar sayaçları tutarlı
 * günceller. Yalnız yayımlanmış içerik etkileşime açıktır (sahibin kendi taslağı 409).
 */
@Component
public class ContentInteractionGuard {

	private final ContentAccess contentAccess;
	private final ContentRepository contentRepository;

	public ContentInteractionGuard(ContentAccess contentAccess, ContentRepository contentRepository) {
		this.contentAccess = contentAccess;
		this.contentRepository = contentRepository;
	}

	public Content lockPublished(UUID contentId, UUID userId) {
		contentAccess.loadViewable(contentId, userId);
		Content content = contentRepository.findActiveByIdForUpdate(contentId).orElseThrow(ContentNotFoundException::new);
		if (!content.isPublished()) {
			throw new InteractionNotAllowedException();
		}
		return content;
	}
}
