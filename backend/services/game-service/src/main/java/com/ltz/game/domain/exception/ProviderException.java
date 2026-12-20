package com.ltz.game.domain.exception;

/** URL/anahtar/ham yanıt içermeyen, raporlanabilir sağlayıcı hata kodu. */
public class ProviderException extends RuntimeException {
    public static final String INVALID_PROVIDER_RESPONSE = "INVALID_PROVIDER_RESPONSE";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String PROVIDER_UNAVAILABLE = "PROVIDER_UNAVAILABLE";
    public static final String PROVIDER_TRANSPORT_ERROR = "PROVIDER_TRANSPORT_ERROR";
    public static final String PROVIDER_ERROR = "PROVIDER_ERROR";
    public static final String PROVIDER_CAPABILITY_UNAVAILABLE = "PROVIDER_CAPABILITY_UNAVAILABLE";
    public static final String UNSUPPORTED_CAPABILITY = "UNSUPPORTED_CAPABILITY";
    public static final String INVALID_PROVIDER_REQUEST = "INVALID_PROVIDER_REQUEST";
    public static final String PROVIDER_ITEM_NOT_FOUND = "PROVIDER_ITEM_NOT_FOUND";
    public static final String PROVIDER_ACCESS_DENIED = "PROVIDER_ACCESS_DENIED";
    public static final String PROVIDER_REQUEST_REJECTED = "PROVIDER_REQUEST_REJECTED";
    public static final String PROVIDER_NOT_CONFIGURED = "PROVIDER_NOT_CONFIGURED";
    public static final String PRICE_UNAVAILABLE = "PRICE_UNAVAILABLE";
    public static final String PRICE_STALE_SOURCE = "PRICE_STALE_SOURCE";
    public static final String PRICE_RATE_LIMITED = "PRICE_RATE_LIMITED";
    public static final String PRICE_NOT_CONFIGURED = "PRICE_NOT_CONFIGURED";
    public static final String PRICE_MAPPING_LIMIT = "PRICE_MAPPING_LIMIT";
    public static final String PRICE_CURRENCY_UNAVAILABLE = "PRICE_CURRENCY_UNAVAILABLE";
    public static final String INVALID_PRICE_RESPONSE = "INVALID_PRICE_RESPONSE";
    public static final String AMBIGUOUS_PROVIDER_MAPPING = "AMBIGUOUS_PROVIDER_MAPPING";
    public static final String AMBIGUOUS_PRICE_MAPPING = "AMBIGUOUS_PRICE_MAPPING";
    public static final String PRICE_PROVIDER_BLOCKED = "PRICE_PROVIDER_BLOCKED";
    public static final String PRICE_LOCAL_THROTTLE = "PRICE_LOCAL_THROTTLE";
    public static final String PRICE_ACCESS_DENIED = "PRICE_ACCESS_DENIED";

    private final String code;
    private final java.time.Duration retryAfter;
    public ProviderException(String code) {
        this(code, null);
    }
    public ProviderException(String code, java.time.Duration retryAfter) {
        super(safeCode(code));
        this.code = safeCode(code);
        this.retryAfter = retryAfter;
    }
    private static String safeCode(String code) {
        return code != null && code.matches("[A-Z][A-Z0-9_]{0,63}") ? code : PROVIDER_ERROR;
    }
    public String code() { return code; }
    public java.time.Duration retryAfter() { return retryAfter; }
}
