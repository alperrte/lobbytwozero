package com.ltz.content.domain.exception;

/**
 * Kampanya içeriğini yalnız yönetici ({@code ADMIN}) oluşturur, değiştirir ve yayımlar; sahibi olsa bile normal kullanıcı için
 * fırlatılır ve {@code GlobalExceptionHandler} 403 döner. Kullanıcının diğer haberlerindeki hakları etkilenmez.
 */
public class CampaignAdministratorRequiredException extends RuntimeException {

	public CampaignAdministratorRequiredException() {
		super("Only administrators can manage campaign content.");
	}
}
