package com.ltz.content.domain.enums;

/**
 * Yüklenen görselin sunucu doğrulamasında neden reddedildiği ({@code InvalidImageException} taşır). Her değer sabit,
 * kullanıcı girdisi içermeyen bir İngilizce mesaj taşır; {@code GlobalExceptionHandler} nedeni HTTP durumuna çevirir.
 */
public enum ImageRejectionReason {

	IMAGE_REJECTED("Image rejected by content policy."),
	IMAGE_MODERATION_UNAVAILABLE("Image moderation unavailable."),

	/** Dosya hiç gönderilmedi ya da boş (400). */
	EMPTY("No image file was provided."),

	/** Gerçek içerik JPEG ya da PNG değil; dosya adı ve Content-Type'a güvenilmez (415). */
	UNSUPPORTED_TYPE("Only JPEG and PNG images are supported."),

	/** Dosya boyutu {@code ContentImage.MAX_SIZE_BYTES} sınırını aşıyor (413). */
	TOO_LARGE("The image exceeds the maximum allowed size."),

	/** Dosya bozuk ya da çözülemiyor (422). */
	CORRUPT("The uploaded file is not a valid image."),

	/** Genişlik, yükseklik ya da piksel sayısı izin verilen sınırı aşıyor (422). */
	DIMENSIONS_EXCEEDED("The image dimensions exceed the allowed limit.");

	private final String message;

	ImageRejectionReason(String message) {
		this.message = message;
	}

	/** İstemciye dönen sabit hata metni. */
	public String getMessage() {
		return message;
	}
}
