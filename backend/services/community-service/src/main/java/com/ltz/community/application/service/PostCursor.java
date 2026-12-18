package com.ltz.community.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.ltz.community.application.port.FeedOrder;
import com.ltz.community.application.port.PostSearchCriteria.FeedPosition;
import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.exception.InvalidPostQueryException;

/**
 * Keyset sayfalama imleci: bir sayfanın son kaydının konumunu (sıralamada kullanılabilecek bütün anahtar değerleri) ve
 * hangi sıralama için üretildiğini opak bir dize olarak taşır. İmleç yalnız sorgunun başlangıç konumunu belirler (yetki
 * veya filtre taşımaz); bozuk ya da başka bir sıralama için üretilmiş imleç 400 ile reddedilir. Önceki sürümün (v2, tek
 * ölçüt) imleci, karşılık geldiği tek ölçütlü sıralamada okunmaya devam eder.
 */
final class PostCursor {

	private static final String VERSION = "v3";
	private static final String LEGACY_VERSION = "v2";
	private static final String INVALID = "The cursor is invalid.";
	private static final String SORT_MISMATCH = "The cursor was issued for a different sort order.";

	private PostCursor() {
	}

	static String encode(FeedOrder order, FeedPosition position) {
		String raw = String.join("|", VERSION, order.signature(), Integer.toString(position.score()),
				Integer.toString(position.likes()), Integer.toString(position.reposts()),
				position.createdAt().toString(), position.id().toString());
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	static FeedPosition decode(String cursor, FeedOrder expected) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\|", -1);
			if (parts.length == 7 && VERSION.equals(parts[0])) {
				requireSameOrder(parts[1], expected);
				return new FeedPosition(Instant.parse(parts[5]), UUID.fromString(parts[6]), count(parts[2]),
						count(parts[3]), count(parts[4]));
			}
			if (parts.length == 5 && LEGACY_VERSION.equals(parts[0])) {
				if (!FeedOrder.of(List.of(PostSort.valueOf(parts[1]))).equals(expected)) {
					throw new InvalidPostQueryException(SORT_MISMATCH);
				}
				return new FeedPosition(Instant.parse(parts[3]), UUID.fromString(parts[4]), count(parts[2]), 0, 0);
			}
			throw new InvalidPostQueryException(INVALID);
		} catch (IllegalArgumentException | DateTimeParseException _) {
			throw new InvalidPostQueryException(INVALID);
		}
	}

	private static void requireSameOrder(String signature, FeedOrder expected) {
		if (!expected.signature().equals(signature)) {
			throw new InvalidPostQueryException(SORT_MISMATCH);
		}
	}

	private static int count(String value) {
		int count = Integer.parseInt(value);
		if (count < 0) {
			throw new InvalidPostQueryException(INVALID);
		}
		return count;
	}
}
