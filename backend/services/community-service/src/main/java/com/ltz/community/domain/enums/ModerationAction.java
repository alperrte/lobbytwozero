package com.ltz.community.domain.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * admin-service'in içeriğe uygulattığı karar. HIDE: gizle; RESTORE: gizlemeyi kaldır; REMOVE: kalıcı kaldır
 * (soft delete, geri alınamaz); DISMISS: raporu reddet (içerik değişmez). REMOVE'u Admin bugün göndermez; değer olay
 * uyumluluğu için tutulur ve gelirse uygulanır.
 */
public enum ModerationAction {
	HIDE,
	RESTORE,
	REMOVE,
	DISMISS;

	/** JSON'dan yalnız tam adla okunur; bilinmeyen değer 400'dür (bkz. {@link StrictEnums}). */
	@JsonCreator
	public static ModerationAction fromJson(String value) {
		return StrictEnums.exact(ModerationAction.class, value);
	}
}
