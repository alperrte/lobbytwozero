package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealCurrency;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Fiyatlar ve bağlantılar kullanıcı girdisidir, doğrulanmamıştır; yazar kimliği dönmez, yalnız {@code mine} döner.
 * {@code viewerVoted} yalnız olumlu oyda true'dur; {@code viewerVote} yönü taşır (oy yoksa null).
 * {@code image} görselsiz gönderilerde (tüm eski gönderiler) null'dır; baytlar {@code /deal-posts/{id}/image}'dadır.
 */
public record DealPostResponse(UUID id, DealCategory category, String title, String body, String sourceName,
        String sourceUrl, BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt,
        boolean expired, DealContentStatus status, int upvoteCount, int downvoteCount, int commentCount,
        boolean viewerVoted, DealVoteDirection viewerVote, boolean mine, Long version, Instant createdAt, Instant updatedAt, DealImageInfo image) { }
