package com.ltz.lfp.application.service;

import java.util.List;

/**
 * Bir ilan sayfası; {@code nextCursor} son sayfada {@code null}. {@code total} süzgece uyan ve görüntüleyene görünen
 * ilan sayısıdır; yalnız aramanın ilk sayfasında dolar.
 */
public record ListingPageView(List<ListingView> items, String nextCursor, Long total) {
}
