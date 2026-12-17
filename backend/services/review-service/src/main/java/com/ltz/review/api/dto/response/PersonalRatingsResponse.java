package com.ltz.review.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PersonalRatingsResponse(List<Item> items, String nextCursor, boolean truncated) {
    /**
     * {@code score}: kesin 0,5 adımlı puan. {@code rating}: geriye dönük uyumlu tam sayı yıldız kovası (score'un yukarı yuvarlanmışı, 1–10);
     * yalnız tam sayı bekleyen tüketiciler içindir.
     */
    public record Item(UUID gameId, int rating, BigDecimal score, Instant updatedAt) { }
}
