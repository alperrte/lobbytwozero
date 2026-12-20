package com.ltz.content.domain.exception;

/**
 * İçerik yok, silinmiş ya da çağıranın göremeyeceği durumda (başkasının taslağı gibi). Üç durum da aynı yanıtı verir; böylece
 * yayımlanmamış içeriğin varlığı sızmaz. {@code GlobalExceptionHandler} 404 döner.
 */
public class ContentNotFoundException extends RuntimeException {

	public ContentNotFoundException() {
		super("Content not found.");
	}
}
