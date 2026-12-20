package com.ltz.content.domain.enums;

/** Yönetim listesinin kapsamı: kendi içeriklerim ya da (yalnız yönetici) bütün resmî duyurular. */
public enum ManagedScope {

	/** Çağıranın kendi içerikleri (varsayılan). */
	OWN,

	/** Bütün resmî duyurular; yalnız yönetici (ADMIN) isteyebilir. */
	OFFICIAL
}
