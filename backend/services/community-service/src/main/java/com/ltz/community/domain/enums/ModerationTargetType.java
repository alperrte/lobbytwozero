package com.ltz.community.domain.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Yönetim panelinden moderasyon uygulanabilen içerik türü (denetim kaydında {@code target_type}). */
public enum ModerationTargetType {
	POST,
	COMMENT,
	FORUM;

	@JsonCreator
	public static ModerationTargetType fromJson(String value) {
		return StrictEnums.exact(ModerationTargetType.class, value);
	}
}
