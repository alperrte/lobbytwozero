package com.ltz.event.domain.enums;

/** Katılım geçmişi filtresi (EVT-23). */
public enum HistoryState {
	/** Tüm kayıtlar. */
	ALL,
	/** Henüz başlamamış (PLANNED) etkinlikler; süren etkinlikler yalnız {@link #ALL} içinde görünür. */
	UPCOMING,
	/** İptal edilmemiş ve bitmiş (COMPLETED ya da bitiş zamanı gelmiş) etkinlikler. */
	COMPLETED,
	/** Etkinliğin kendisi iptal edilmiş kayıtlar (kullanıcının kendi katılım iptali değil). */
	CANCELLED
}
