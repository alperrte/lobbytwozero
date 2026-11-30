package com.ltz.content.domain.exception;

/** Kampanya içeriğini yalnız yönetici oluşturur, değiştirir ve yayımlar; diğer içerik hakları etkilenmez. */
public class CampaignAdministratorRequiredException extends RuntimeException {

	public CampaignAdministratorRequiredException() {
		super("Only administrators can manage campaign content.");
	}
}
