package com.ltz.hardware.api.dto.request;

/**
 * İstek alanlarında çok yerde tekrar eden metin kuralları. Desenler kullanıcı metnine kontrol karakteri ve açı
 * parantezi ({@code <}, {@code >}) sokulmasını engeller; böylece değer HTML olarak yorumlanabilecek biçimde
 * saklanmaz.
 */
public final class RequestText {
    /** Kontrol karakteri ve açı parantezi içermeyen metin; en az bir karakter gerektirir. */
    public static final String SAFE_TEXT = "[^\\p{Cntrl}<>]+";
    /**
     * {@link #SAFE_TEXT} ile aynı karakter kısıtı, ancak boş metne de izin verir. {@code @NotBlank} ile birlikte
     * kullanıldığında boşluk zaten reddedilir; desen yalnız yasak karakterleri denetler.
     */
    public static final String SAFE_TEXT_OR_EMPTY = "[^\\p{Cntrl}<>]*";
    /** Denetim kaydına yazılan gerekçe metninin en çok uzunluğu (katalog ve moderasyon denetim tabloları). */
    public static final int AUDIT_REASON_MAX_LENGTH = 500;

    private RequestText() { }
}
