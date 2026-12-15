package com.ltz.lfp.api.dto.response;

import java.util.List;

import com.ltz.lfp.application.service.ListingPageView;

/**
 * İlan sayfası. Aramada {@code total} dolu, {@code nextCursor} boştur; sahibin ilanlarında tersi.
 */
public record ListingPageResponse(List<ListingResponse> items, String nextCursor, Long total) {

    /** Servis görünümünden HTTP yanıtı üretir. */
    public static ListingPageResponse from(ListingPageView page) {
        return new ListingPageResponse(page.items().stream().map(ListingResponse::from).toList(), page.nextCursor(),
                page.total());
    }
}
