package com.ltz.notification.api.controller;

/**
 * Servisler arası (iç) uçlar. Gateway yalnız {@code /api/v1/<servis>/**} yollarını route eder; bu yollar dışarıya
 * açılmaz ve yalnız Auth'un imzaladığı servis token'ıyla ({@code svc+jwt}) çağrılabilir.
 */
public final class InternalApiPaths {

	public static final String BASE = "/internal";
	/** Üretici servis → olay teslimi (docs/architecture.md §6.2), {@code scope=events:ingest}. */
	public static final String EVENTS = BASE + "/events";
	/** Auth → hesap verisi silme (D4 sözleşmesi), {@code scope=account:erase}. */
	public static final String ACCOUNT_ERASURE = BASE + "/v1/accounts/{accountId}";

	private InternalApiPaths() {
	}
}
