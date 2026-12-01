package com.ltz.content.api.dto.response;

import java.util.List;

/** Yönetim listesi sayfası; {@code nextCursor} doluysa sonraki sayfa vardır (aynı filtrelerle istenir). */
public record ManagedContentPageResponse(List<ManagedContentCardResponse> items, String nextCursor) {
}
