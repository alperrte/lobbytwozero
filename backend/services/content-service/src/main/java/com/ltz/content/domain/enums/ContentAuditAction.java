package com.ltz.content.domain.enums;

/** Denetim kaydına yazılan yönetici işlemleri ({@code audit_logs.action}, V109). */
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
