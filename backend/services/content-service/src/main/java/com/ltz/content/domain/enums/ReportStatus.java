package com.ltz.content.domain.enums;

/**
 * Raporun durumu (V200): {@code OPEN} karar bekliyor; {@code RESOLVED} hedef admin kararıyla kaldırıldı; {@code DISMISSED}
 * rapor reddedildi, hedef değişmedi. Durum yalnız admin-service kararıyla değişir.
 */
public enum ReportStatus {
	/** Karar bekliyor. */
	OPEN,

	/** Yönetici kararıyla hedef kaldırıldı. */
	RESOLVED,

	/** Rapor reddedildi; hedef değişmedi. */
	DISMISSED
}
