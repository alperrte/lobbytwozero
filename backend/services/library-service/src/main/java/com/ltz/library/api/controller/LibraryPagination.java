package com.ltz.library.api.controller;

/**
 * Liste uçlarının ortak sayfalama sözleşmesi. Sınırlar doğrulama ek açıklamalarında, varsayılanlar ise istekte parametre
 * verilmediğinde ({@code null}) burada çözülür; böylece değerler denetleyicilerde tekrar yazılmaz.
 */
public final class LibraryPagination {
    public static final int FIRST_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 50;

    private LibraryPagination() { }

    public static int page(Integer requested) {
        return requested == null ? FIRST_PAGE : requested;
    }

    public static int size(Integer requested) {
        return requested == null ? DEFAULT_SIZE : requested;
    }
}
