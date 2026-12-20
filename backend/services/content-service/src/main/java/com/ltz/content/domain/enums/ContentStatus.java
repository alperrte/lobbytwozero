package com.ltz.content.domain.enums;

/**
 * İçerik yaşam döngüsü (docs/architecture.md): {@code DRAFT → PUBLISHED}; moderasyon kararıyla {@code PUBLISHED → REMOVED}
 * ve (yanlış kararda) {@code REMOVED → PUBLISHED}. Kullanıcının silmesi durum değil, {@code deleted_at} işaretidir.
 * Veritabanı CHECK kısıtı dört değeri de kabul eder; kodda yalnız ilk üçünü geçişler üretir.
 */
public enum ContentStatus {

	/** Oluşturulduğunda her içerik taslaktır; yalnız sahibi (resmî duyuruda her yönetici) görür, düzenler ve siler. */
	DRAFT,

	/** Yayımlandı ve herkese açık; sahibi düzenleyebilir (yayın kuralları yeniden denetlenir). Geri alınan kaldırma buraya döner. */
	PUBLISHED,

	/** admin-service kararıyla yayından kaldırıldı; yalnız sahibi görür; düzenlenemez ve silinemez (moderasyon izi korunur). */
	REMOVED,

	/** Şemada ayrılmış durum; şu an hiçbir iş akışı bu duruma geçirmez. Gelecekte atanırsa içerik düzenlenemez sayılır. */
	ARCHIVED
}
