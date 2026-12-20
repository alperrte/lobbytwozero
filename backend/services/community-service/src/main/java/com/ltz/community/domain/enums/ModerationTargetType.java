package com.ltz.community.domain.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Moderasyon hedefi türü (denetim kaydında {@code target_type}). V185 denetim kaydı bugün yalnız forum yönetimi
 * işlemleri için yazılır; POST ve COMMENT değerleri moderatörün hedef görünümünde (salt okunur) kullanılır.
 */
public enum ModerationTargetType {
	POST,
	COMMENT,
	FORUM;

	/** JSON'dan yalnız tam adla okunur; bilinmeyen değer 400'dür (bkz. {@link StrictEnums}). */
	@JsonCreator
	public static ModerationTargetType fromJson(String value) {
		return StrictEnums.exact(ModerationTargetType.class, value);
	}
}
