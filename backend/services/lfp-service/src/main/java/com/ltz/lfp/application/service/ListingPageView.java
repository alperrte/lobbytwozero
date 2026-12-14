package com.ltz.lfp.application.service;

import java.util.List;

/**
 * Bir ilan sayfası. Arama numaralı sayfalıdır: {@code total} süzgece uyan ve görüntüleyene görünen ilan sayısıdır,
 * {@code nextCursor} boştur. Sahibin ilanları imleçlidir: {@code total} boştur.
 */
public record ListingPageView(List<ListingView> items, String nextCursor, Long total) {
}
