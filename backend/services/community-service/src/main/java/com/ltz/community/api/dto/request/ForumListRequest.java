package com.ltz.community.api.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Forum listesi: isteğe bağlı oyun filtresi ve keyset sayfalama ({@code limit} varsayılanı 20, üst sınırı 50).
 * Arama: {@code q} forum başlığında (büyük/küçük harf duyarsız) arar; {@code gameIds} (en çok 20) oyun adıyla aramada
 * istemcinin Game kataloğundan çözdüğü oyunlardır. İkisi birlikte verilirse ikisinden birine uyan forumlar döner.
 * {@code followed}: true = yalnız çağıranın takip ettikleri (oturum gerekir), false = takip etmedikleri.
 */
public record ForumListRequest(
		UUID gameId,
		@Size(max = 20) List<UUID> gameIds,
		@Size(max = 100) @Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters") String q,
		Boolean followed,
		@Min(1) @Max(50) Integer limit,
		@Size(max = 200) String cursor) {
}
