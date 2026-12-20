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

	/**
	 * İçeriği satır kilidiyle yükler ve yayımlanmış olduğunu doğrular; çağıranın transaction'ı içinde kullanılır, kilit o
	 * transaction bitince kalkar.
	 *
	 * @throws ContentNotFoundException içerik yoksa ya da çağıran için görünür değilse (404)
	 * @throws InteractionNotAllowedException içerik görünür ama yayımlanmamışsa (sahibin kendi taslağı; 409)
	 */
	public Content lockPublished(UUID contentId, UUID userId) {
		// Önce kilitsiz görünürlük denetimi: başkasının taslağı kilit alınmadan 404 olur, kilit yalnız görebilenlere uygulanır.
		contentAccess.loadViewable(contentId, userId);
		// Kilit alındıktan sonra durum yeniden okunur: bu arada kaldırılan ya da silinen içerik etkileşim kabul etmez.
		Content content = contentRepository.findActiveByIdForUpdate(contentId).orElseThrow(ContentNotFoundException::new);
		if (!content.isPublished()) {
			throw new InteractionNotAllowedException();
		}
		return content;
	}
}
