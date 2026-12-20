package com.ltz.hardware.api.exception;

/** ProblemDetail yanıtlarında ortak kullanılan kodlar, iletiler ve başlık değerleri. */
public final class HardwareProblems {
    public static final String CODE_PROPERTY = "code";
    public static final String CACHE_CONTROL_VALUE = "private, no-store";
    public static final String BEARER = "Bearer";

    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String INVALID_REQUEST_DETAIL = "İstek doğrulanamadı.";
    public static final String DATA_CONFLICT = "DATA_CONFLICT";
    public static final String DATA_CONFLICT_DETAIL = "Kayıt değişti veya veri kuralıyla çakışıyor.";
    public static final String NOT_FOUND = "HARDWARE_NOT_FOUND";
    public static final String NOT_FOUND_DETAIL = "İstenen kaynak bulunamadı.";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String INTERNAL_ERROR_DETAIL = "İşlem tamamlanamadı.";
    /** Kalıcı iş kuralı reddi: admin-service bu kodu yeniden denemez (HW-13). */
    public static final String PRODUCT_INACTIVE = "HARDWARE_PRODUCT_INACTIVE";
    public static final String PRODUCT_INACTIVE_DETAIL = "Ürün pasif olduğu için inceleme geri yüklenemez.";
    public static final String UNSUPPORTED_EVENT = "UNSUPPORTED_EVENT";
    public static final String UNSUPPORTED_EVENT_DETAIL = "Olay türü veya sürümü desteklenmiyor.";
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String ACCESS_DENIED_DETAIL = "Bu işlem için erişim reddedildi.";
    public static final String AUTHENTICATION_REQUIRED = "AUTHENTICATION_REQUIRED";
    public static final String AUTHENTICATION_REQUIRED_DETAIL = "Doğrulanmış kimlik gerekli.";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String RATE_LIMITED_DETAIL = "İşlem sınırı aşıldı; daha sonra tekrar deneyin.";
    public static final String MODERATION_DELIVERY_UNAVAILABLE = "MODERATION_DELIVERY_UNAVAILABLE";
    public static final String MODERATION_DELIVERY_UNAVAILABLE_DETAIL = "Olay kuyruğu sınırı nedeniyle işlem tamamlanamadı.";
    public static final String SYNC_RECEIPT_LIMIT_REACHED = "SYNC_RECEIPT_LIMIT_REACHED";
    public static final String SYNC_RECEIPT_LIMIT_REACHED_DETAIL = "Senkronizasyon kayıt sınırı aşıldı.";
    public static final String PERFORMANCE_SERVICE_UNAVAILABLE = "PERFORMANCE_SERVICE_UNAVAILABLE";
    public static final String PERFORMANCE_SERVICE_UNAVAILABLE_DETAIL = "Performans özeti şu anda alınamıyor.";
    /** İstek gövdesi sınırı aşıldığında kullanılır; bu kodu altyapıdaki gövde boyutu filtresi de üretir. */
    public static final String REQUEST_TOO_LARGE = "REQUEST_TOO_LARGE";
    public static final String ACCOUNT_ERASURE_PENDING = "ACCOUNT_ERASURE_PENDING";
    public static final String ACCOUNT_ERASURE_PENDING_DETAIL = "Hesap temizliği devam ediyor; tekrar deneyin.";

    /** Hız sınırı ve hesap temizliği için ortak, bir dakikalık bekleme önerisi (saniye). */
    private static final String DEFAULT_RETRY_AFTER_SECONDS = "60";

    /** Retry-After değerleri saniye cinsindendir. */
    public static final String RETRY_AFTER_RATE_LIMITED_SECONDS = DEFAULT_RETRY_AFTER_SECONDS;
    public static final String RETRY_AFTER_SYNC_RECEIPT_SECONDS = "3600";
    public static final String RETRY_AFTER_PERFORMANCE_SECONDS = "30";
    public static final String RETRY_AFTER_ERASURE_PENDING_SECONDS = DEFAULT_RETRY_AFTER_SECONDS;

    private HardwareProblems() { }
}
