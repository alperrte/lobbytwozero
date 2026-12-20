package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.ContentAlreadyPublishedException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.ContentNotPublishedException;
import com.ltz.content.domain.exception.OfficialAnnouncementForbiddenException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Yayınlama (CONT-09) ve öne çıkarma (CONT-11). Kayıtlı her kullanıcı kendi {@code NEWS}/{@code USER_CONTENT} taslağını önceden
 * moderatör onayı olmadan yayınlar; resmî duyuruyu (ANNOUNCEMENT) yalnız ADMIN yayınlar. Yayın kuralları
 * ({@link ContentPublishRules}) içeriğin tüm çevirileri için denetlenir. Öne çıkarma yalnız ADMIN'e aittir ve yalnız yayımlanmış
 * içerik için geçerlidir.
 */
@Service
public class ContentPublishingService {

	private final ContentRepository contentRepository;
	private final ContentTranslationRepository translationRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final ContentAuditRecorder audit;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentPublishingService(ContentRepository contentRepository, ContentTranslationRepository translationRepository,
			ContentAccess contentAccess, ContentViewAssembler viewAssembler, ContentAuditRecorder audit,
			CurrentUserPort currentUser, Clock clock) {
		this.audit = audit;
		this.contentRepository = contentRepository;
		this.translationRepository = translationRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Taslağı yayınlar. İçerik satır kilidiyle yüklenir: aynı taslağın eşzamanlı çift yayını ya da yayın sırasında düzenlenmesi
	 * sıraya girer. Yalnız taslak yayınlanır; yayın zamanı sunucu saatiyle yazılır.
	 *
	 * @throws ContentAlreadyPublishedException içerik zaten yayımlanmışsa (409)
	 * @throws ContentNotEditableException taslak olmayan başka bir durumdaysa, örn. kaldırılmış (409)
	 * @throws OfficialAnnouncementForbiddenException yönetici olmayan kullanıcı duyuru yayınlamak isterse (403)
	 * @throws com.ltz.content.domain.exception.PublishRequirementsNotMetException çevirilerden biri yayın kuralını
	 *         sağlamıyorsa (422)
	 */
	@Transactional
	public ContentResponse publish(UUID contentId) {
		Content content = contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId());
		if (content.isPublished()) {
			throw new ContentAlreadyPublishedException();
		}
		if (!content.isDraft()) {
			throw new ContentNotEditableException();
		}
		// Rol denetimleri (duyuru, kampanya) durum denetimlerinden sonra gelir; sıra ContentAccess.requireEditable'dan
		// farklı olduğu için o yardımcı burada kullanılmaz.
		if (content.getType() == ContentType.ANNOUNCEMENT && !currentUser.hasAdminRole()) {
			throw new OfficialAnnouncementForbiddenException();
		}
		ContentAccess.requireEditRights(content, currentUser.hasAdminRole());
		// Bütün dillerin çevirisi ve görsel bilgisi aynı transaction'da okunur; kural bozuksa hiçbir şey yazılmaz.
		ContentPublishRules.requirePublishable(translationRepository.findByIdContentId(contentId),
				viewAssembler.hasImage(contentId));
		content.publish(Instant.now(clock));
		contentRepository.save(content);
		audit.recordIfAudited(content, ContentAuditAction.PUBLISH);
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * İçeriği öne çıkarır (yalnız {@code ADMIN}); zaten öne çıkarılmışsa etkisizdir ve denetim kaydı yazılmaz.
	 *
	 * @throws AdministratorRequiredException çağıran yönetici değilse (403)
	 * @throws ContentNotPublishedException içerik yayımlanmamışsa (409)
	 */
	@Transactional
	public ContentResponse feature(UUID contentId) {
		UUID adminId = requireAdmin();
		Content content = contentAccess.loadActiveForUpdate(contentId);
		if (!content.isPublished()) {
			throw new ContentNotPublishedException();
		}
		if (content.feature(adminId, Instant.now(clock))) {
			contentRepository.save(content);
			audit.recordIfAudited(content, ContentAuditAction.FEATURE);
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/** Öne çıkarmayı kaldırır (yalnız {@code ADMIN}); öne çıkarılmamış içerikte etkisizdir. */
	@Transactional
	public ContentResponse unfeature(UUID contentId) {
		requireAdmin();
		Content content = contentAccess.loadActiveForUpdate(contentId);
		if (content.unfeature(Instant.now(clock))) {
			contentRepository.save(content);
			audit.recordIfAudited(content, ContentAuditAction.UNFEATURE);
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/** Kimlik doğrulanmış olmalı ve ADMIN rolü taşımalıdır. */
	private UUID requireAdmin() {
		UUID userId = currentUser.requireUserId();
		if (!currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		return userId;
	}
}
