package com.ltz.lfp.api.dto.response;

import java.util.List;

import com.ltz.lfp.application.service.ListingPageView;

/**
 * İlan sayfası; {@code nextCursor} son sayfada {@code null}. Sonraki sayfa aynı süzgeçlerle istenir. {@code total}
 * yalnız aramanın ilk sayfasında doludur.
 */
public record ListingPageResponse(List<ListingResponse> items, String nextCursor, Long total) {

    public static ListingPageResponse from(ListingPageView page) {
        return new ListingPageResponse(page.items().stream().map(ListingResponse::from).toList(), page.nextCursor(),
                page.total());
    }
}
