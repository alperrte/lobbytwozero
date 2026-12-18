package com.ltz.community.api.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.ltz.community.domain.enums.ForumStatus;

/**
 * Forum görünümü. {@code followerCount} forumu takip eden hesap sayısıdır; {@code followedByMe} çağıranın takibini
 * gösterir (misafir için her zaman false). İkisi de sayfa başına toplu sorgulanır (forum başına ayrı sorgu yok).
 */
public record ForumResponse(
		UUID id,
		UUID gameId,
		String slug,
		String title,
		String description,
		ForumStatus status,
		Instant createdAt,
		Instant updatedAt,
		long followerCount,
		boolean followedByMe) {
}
