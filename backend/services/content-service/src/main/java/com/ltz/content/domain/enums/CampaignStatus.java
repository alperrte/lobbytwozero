package com.ltz.content.domain.enums;

import java.time.Instant;

/** Kampanya içeriğinin geçerlilik durumu (FR-CONT-02). Saklanmaz; okuma anında başlangıç ve bitişten hesaplanır. */
public enum CampaignStatus {

	/** Başlangıç anı henüz gelmedi. */
	UPCOMING,

	/** Kampanya şu an geçerli (başlangıç gelmiş ya da hiç verilmemiş, bitiş gelmemiş). */
	ACTIVE,

	/** Bitiş anı geldi; içerik yayında kalır, yalnız kampanya durumu değişir. */
	EXPIRED;

	/**
	 * Verilen {@code now} anındaki durumu hesaplar. Önce bitiş denetlenir: bitiş anı "süresi doldu" sayılır ve başlangıçtan
	 * bağımsızdır. {@code startsAt} null ise kampanya baştan beri geçerlidir.
	 */
	public static CampaignStatus of(Instant startsAt, Instant endsAt, Instant now) {
		if (!endsAt.isAfter(now)) {
			return EXPIRED;
		}
		return startsAt != null && startsAt.isAfter(now) ? UPCOMING : ACTIVE;
	}
}
