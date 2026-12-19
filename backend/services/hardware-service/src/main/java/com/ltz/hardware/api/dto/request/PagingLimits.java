package com.ltz.hardware.api.dto.request;

/**
 * Sayfalı uç noktaların ve toplu okuma isteğinin ortak varsayılan ve üst sınırları. Varsayılanlar
 * {@code @RequestParam(defaultValue)} gereği metindir. Üst sayfa sınırı, çok büyük sayfa numarasıyla pahalı
 * ofset sorgusu çalıştırılmasını önler.
 */
public final class PagingLimits {
    /** Sayfa numarasının varsayılanı (ilk sayfa). */
    public static final String DEFAULT_PAGE = "0";
    /** Sayfa boyutunun varsayılanı. */
    public static final String DEFAULT_PAGE_SIZE = "20";
    /** İstenebilecek en büyük sayfa numarası. */
    public static final int MAX_PAGE = 10000;
    /** Standart listelerde istenebilecek en büyük sayfa boyutu. */
    public static final int MAX_PAGE_SIZE = 100;

    private PagingLimits() { }
}
