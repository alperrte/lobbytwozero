package com.ltz.content.domain.enums;

/**
 * Denetim kaydına yazılan yönetici işlemleri ({@code audit_logs.action}, V109). Hangi işlemin gerçekten kaydedileceğini
 * {@code ContentAuditRecorder} belirler: resmî duyuru ve kampanya içeriğindeki her işlem ile öne çıkarma/kampanya işlemleri.
 * {@code TRANSLATION_*}, {@code CATEGORIES_REPLACE}, {@code SOURCES_REPLACE} ve {@code *_LINK}/{@code *_UNLINK} değerleri
 * ilgili üst veri ya da bağlantının değiştiğini bildirir.
 */
public enum ContentAuditAction {
	CREATE,
	UPDATE,
	DELETE,
	PUBLISH,
	FEATURE,
	UNFEATURE,
	TRANSLATION_PUT,
	TRANSLATION_DELETE,
	CATEGORIES_REPLACE,
	SOURCES_REPLACE,
	GAME_LINK,
	GAME_UNLINK,
	EVENT_LINK,
	EVENT_UNLINK,
	CAMPAIGN_SET,
	CAMPAIGN_REMOVE,
	IMAGE_ADD,
	IMAGE_DELETE
}
