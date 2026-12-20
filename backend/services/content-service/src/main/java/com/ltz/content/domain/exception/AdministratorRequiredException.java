package com.ltz.content.domain.exception;

/**
 * İşlem yalnız yönetici ({@code ADMIN}) rolüyle yapılabilir (öne çıkarma, kampanya, etkinlik bağlantısı, resmî duyuru
 * kapsamlı yönetim listesi). Rol JWT'den okunur; {@code GlobalExceptionHandler} 403'e çevirir.
 */
public class AdministratorRequiredException extends RuntimeException {

	public AdministratorRequiredException() {
		super("Only administrators can perform this action.");
	}
}
