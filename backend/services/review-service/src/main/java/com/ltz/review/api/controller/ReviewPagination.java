package com.ltz.review.api.controller;

/**
 * Review liste uçlarının ortak sayfalama sözleşmesi. Sınırlar doğrulama ek açıklamalarında, varsayılanlar ise istekte parametre
 * verilmediğinde ({@code null}) burada çözülür. En çok {@link #MAX_PAGE} sayfa derinliği, derin OFFSET taramasını önler.
 */
public final class ReviewPagination {
    public static final int FIRST_PAGE = 0;
    public static final int MAX_PAGE = 10000;
    public static final int DEFAULT_SIZE = 20;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 50;
    public static final int NO_MINIMUM_LIKES = 0;

    private ReviewPagination() { }

    public static int page(Integer requested) {
        return requested == null ? FIRST_PAGE : requested;
    }

    public static int size(Integer requested) {
        return requested == null ? DEFAULT_SIZE : requested;
    }

    /** İmleçli kişisel puan listesi varsayılan olarak izin verilen en büyük sayfayı döner. */
    public static int sizeOrMax(Integer requested) {
        return requested == null ? MAX_SIZE : requested;
    }

    public static int minLikes(Integer requested) {
        return requested == null ? NO_MINIMUM_LIKES : requested;
    }
}
