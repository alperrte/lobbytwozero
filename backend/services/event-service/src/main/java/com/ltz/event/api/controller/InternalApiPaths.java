package com.ltz.event.api.controller;

/**
 * Servisler arası (iç) uçlar. Gateway yalnız {@code /api/v1/<servis>/**} yollarını route eder; bu yollar dışarıya
 * açılmaz ve yalnız Auth'un imzaladığı servis token'ıyla ({@code svc+jwt}) çağrılabilir.
 */
public final class InternalApiPaths {

	public static final String BASE = "/internal";
	/** Auth → event hesap verisi silme (D4 sözleşmesi, KD-3). */
	public static final String ACCOUNT_ERASURE = BASE + "/v1/accounts/{accountId}";
	/** GAME-26: Game → katılımcı prepare/finalize/read uçları (yalnız Game servis token'ı). */
	public static final String GAME_IDENTITY = BASE + "/v1/game-identity/operations";

	private InternalApiPaths() {
	}
}
