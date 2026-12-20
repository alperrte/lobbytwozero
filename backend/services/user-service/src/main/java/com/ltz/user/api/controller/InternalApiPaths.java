package com.ltz.user.api.controller;

/**
 * Servisler arası (iç) uçlar. Gateway yalnız {@code /api/v1/<servis>/**} yollarını route eder; bu yollar dışarıya
 * açılmaz ve yalnız Auth'un imzaladığı servis token'ıyla ({@code svc+jwt}) çağrılabilir.
 */
public final class InternalApiPaths {

    public static final String BASE = "/internal";
    public static final String ACCOUNT_ERASURE = BASE + "/v1/accounts/{accountId}";
    public static final String EVENTS = BASE + "/events";
    public static final String USER_LOCALE = BASE + "/v1/users/{userId}/locale";
    public static final String PRIVACY_DECISIONS = BASE + "/v1/privacy/decisions";
    public static final String RECOMMENDATION_CANDIDATES = BASE + "/v1/accounts/{accountId}/recommendation-candidates";
    public static final String USER_STATUS = BASE + "/v1/users/status";

    /** Yalnız yol sabitlerini tutar; nesnesi oluşturulmaz. */
    private InternalApiPaths() {
    }
}
