package com.ltz.content.domain.enums;

import java.time.Instant;

/** Kampanya içeriğinin geçerlilik durumu (FR-CONT-02). Saklanmaz; okuma anında başlangıç ve bitişten hesaplanır. */
public enum CampaignStatus {
	UPCOMING,
	ACTIVE,
	EXPIRED;

	/** {@code startsAt} null ise kampanya baştan beri geçerlidir; bitiş anı "süresi doldu" sayılır. */
	public static CampaignStatus of(Instant startsAt, Instant endsAt, Instant now) {
		if (!endsAt.isAfter(now)) {
			return EXPIRED;
		}
		return startsAt != null && startsAt.isAfter(now) ? UPCOMING : ACTIVE;
	}
}
