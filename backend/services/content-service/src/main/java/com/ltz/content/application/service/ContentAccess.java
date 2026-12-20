package com.ltz.content.application.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.exception.CampaignAdministratorRequiredException;
import com.ltz.content.domain.exception.ContentAccessDeniedException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.ContentNotFoundException;
import com.ltz.content.domain.exception.OfficialAnnouncementForbiddenException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * İçeriğe erişim kuralları: silinmiş içerik herkes için yok sayılır. İçeriği <b>sahibi</b> yönetir; resmî duyuruyu ayrıca
 * her {@code ADMIN} görür ve yönetir (kurumsal içerik). Başkasının haber ya da kullanıcı içeriğinde yönetici rolü hiçbir ek
 * hak vermez. Yetkisiz kullanıcıya (misafir dahil) yayımlanmamış içeriğin varlığı sızdırılmaz (404); yayımlanmış içerikte
 * başkasının içeriğini değiştirme girişimi 403'tür. Her zaman sunucu tarafında, doğrulanmış kimlikle denetlenir (IDOR).
 *
 * <p>Bütün servisler içeriği önce buradan yükler; böylece "kim bu içeriği görebilir/değiştirebilir" kararı tek yerde
 * verilir. {@code ...ForUpdate} yükleyicileri satır kilidi alır ve yalnız çağıranın transaction'ı içinde anlamlıdır.
 */
@Component
public class ContentAccess {

	private final ContentRepository contentRepository;
	private final CurrentUserPort currentUser;

	public ContentAccess(ContentRepository contentRepository, CurrentUserPort currentUser) {
		this.contentRepository = contentRepository;
		this.currentUser = currentUser;
	}

	/**
	 * Silinmemiş içeriği kilitsiz yükler ve çağıranın yönetebildiğini doğrular (okuma + dış servis çağrısı öncesi ön denetim).
	 *
	 * @throws ContentNotFoundException içerik yoksa ya da yönetemeyen kullanıcı için yayımlanmamışsa (varlık sızdırılmaz)
	 * @throws ContentAccessDeniedException yayımlanmış içeriği yönetemeyen kullanıcı için
	 */
	public Content loadManageable(UUID contentId, UUID userId) {
		return requireManageable(contentRepository.findByIdAndDeletedAtIsNull(contentId), userId);
	}

	/**
	 * {@link #loadManageable} ile aynı yetki denetimi; fark, satır kilidiyle ({@code PESSIMISTIC_WRITE}) yüklenmesidir:
	 * aynı içeriğe eşzamanlı yazan işlemler sıraya girer. Yalnız çağıranın transaction'ında kullanılır.
	 */
	public Content loadManageableForUpdate(UUID contentId, UUID userId) {
		return requireManageable(contentRepository.findActiveByIdForUpdate(contentId), userId);
	}

	/**
	 * Yayımlanmış içeriği herkes (misafir dahil), diğer durumları yalnız yönetebilen görür. {@code viewerId} misafirde
	 * null'dır.
	 *
	 * @throws ContentNotFoundException içerik yoksa ya da görüntüleyen için görünür değilse (404; taslak sızdırılmaz)
	 */
	public Content loadViewable(UUID contentId, UUID viewerId) {
		Content content = contentRepository.findByIdAndDeletedAtIsNull(contentId)
				.orElseThrow(ContentNotFoundException::new);
		boolean visible = content.getStatus() == ContentStatus.PUBLISHED
				|| viewerId != null && canManage(content, viewerId);
		if (!visible) {
			throw new ContentNotFoundException();
		}
		return content;
	}

	/**
	 * Silinmemiş içeriği sahiplik aramadan, satır kilidiyle yükler (yönetici işlemleri için); yoksa 404. Yetki denetimi
	 * çağıranın işidir (ör. öne çıkarma yalnız {@code ADMIN} olduğundan rol denetimi serviste yapılır).
	 */
	public Content loadActiveForUpdate(UUID contentId) {
		return contentRepository.findActiveByIdForUpdate(contentId).orElseThrow(ContentNotFoundException::new);
	}

	/**
	 * Resmî duyuruyu (CONT-04) yalnız {@code ADMIN} değiştirebilir, silebilir ya da yönetebilir; yazarı olsa bile rolü
	 * sonradan alınmış biri için 403. Diğer türlerde etkisizdir.
	 */
	public static void requireOfficialRights(Content content, boolean admin) {
		if (content.getType() == ContentType.ANNOUNCEMENT && !admin) {
			throw OfficialAnnouncementForbiddenException.forManagement();
		}
	}

	/**
	 * Değiştirme ve yayımlama kuralı: resmî duyuruya ek olarak kampanya içeriği de yalnız {@code ADMIN} rolüyle
	 * değiştirilir. Sahibin kendi kampanya haberini <b>silme</b> hakkı etkilenmez (silme yalnız
	 * {@link #requireOfficialRights} ister).
	 */
	public static void requireEditRights(Content content, boolean admin) {
		requireOfficialRights(content, admin);
		if (content.isCampaign() && !admin) {
			throw new CampaignAdministratorRequiredException();
		}
	}

	/**
	 * Düzenleme için iki denetimin birleşimi: önce rol hakkı ({@link #requireEditRights}), sonra içeriğin durumu. Sıra
	 * sabittir: rol hakkı yoksa durum denetimine geçilmeden 403 döner. Yalnız taslak ve yayımlanmış içerik düzenlenir; kaldırılmış (REMOVED) ve arşivlenmiş içerik düzenlenemez.
	 *
	 * @throws ContentNotEditableException içerik düzenlenebilir durumda değilse (409)
	 */
	public static void requireEditable(Content content, boolean admin) {
		requireEditRights(content, admin);
		if (!content.isEditableByOwner()) {
			throw new ContentNotEditableException();
		}
	}

	/** İçerik sahibi ya da (yalnız resmî duyuruda) {@code ADMIN} rolündeki kullanıcı içeriği yönetebilir. */
	private boolean canManage(Content content, UUID userId) {
		return content.isOwnedBy(userId)
				|| content.getType() == ContentType.ANNOUNCEMENT && currentUser.hasAdminRole();
	}

	/**
	 * Yönetemeyen kullanıcıya hata türü içeriğin durumuna göre seçilir: yayımlanmamış içerik 404 (varlığı gizlenir),
	 * yayımlanmış içerik herkesçe görülebildiği için 403.
	 */
	private Content requireManageable(Optional<Content> found, UUID userId) {
		Content content = found.orElseThrow(ContentNotFoundException::new);
		if (canManage(content, userId)) {
			return content;
		}
		if (content.getStatus() != ContentStatus.PUBLISHED) {
			throw new ContentNotFoundException();
		}
		throw new ContentAccessDeniedException();
	}
}
