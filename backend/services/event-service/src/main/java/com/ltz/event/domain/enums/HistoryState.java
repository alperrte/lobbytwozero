package com.ltz.event.domain.enums;

/** Katılım geçmişi filtresi (EVT-23). */
public enum HistoryState {
	/** Tüm kayıtlar. */
	ALL,
	/** İptal edilmemiş ve bitmemiş etkinlikler. */
	UPCOMING,
	/** İptal edilmemiş ve bitmiş etkinlikler. */
	COMPLETED,
	/** İptal edilmiş etkinlikler. */
	CANCELLED
}
