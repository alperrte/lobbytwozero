package com.ltz.content.domain.enums;

/** Kararın geldiği yol. Moderasyon yalnız admin-service'in iç olayıyla uygulanır; doğrudan yazma ucu yoktur. */
public enum ModerationSource {

	/** Karar admin-service'in {@code ModerationActionTaken} olayıyla geldi. */
	ADMIN_SERVICE
}
