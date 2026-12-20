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
	private static final String INVALID = TimeIdCursor.INVALID;
	private static final String SORT_MISMATCH = "The cursor was issued for a different sort order.";

	/** v3 biçimi: {@code v3|<imza>|<score>|<likes>|<reposts>|<createdAt>|<id>}; ilk iki parça sürüm ve sıralama imzasıdır. */
	private static final int PART_COUNT = 7;
	private static final int SIGNATURE_INDEX = 1;
	private static final int SCORE_INDEX = 2;
	private static final int LIKES_INDEX = 3;
	private static final int REPOSTS_INDEX = 4;
	private static final int CREATED_AT_INDEX = 5;
	private static final int ID_INDEX = 6;

	/** v2 (eski) biçimi: {@code v2|<PostSort>|<score>|<createdAt>|<id>}. */
	private static final int LEGACY_PART_COUNT = 5;
	private static final int LEGACY_SORT_INDEX = 1;
	private static final int LEGACY_SCORE_INDEX = 2;
	private static final int LEGACY_CREATED_AT_INDEX = 3;
	private static final int LEGACY_ID_INDEX = 4;

	private PostCursor() {
	}

	/**
	 * Sayfanın son kaydının konumunu v3 biçiminde kodlar: sürüm, sıralama imzası, sıralamada kullanılabilecek üç sayaç
	 * (skor, yukarı oy, repost), oluşturma zamanı ve kimlik; ardından dolgusuz URL-güvenli Base64 uygulanır.
	 */
	static String encode(FeedOrder order, FeedPosition position) {
		String raw = String.join("|", VERSION, order.signature(), Integer.toString(position.score()),
				Integer.toString(position.likes()), Integer.toString(position.reposts()),
				position.createdAt().toString(), position.id().toString());
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * İmleci sorgu konumuna çevirir. v3 imleç, imzası {@code expected} sıralamayla aynı değilse; v2 imleç ise tek
	 * ölçütlü eşdeğer sıralama {@code expected} ile uyuşmuyorsa reddedilir (400). v2'de like/repost değerleri
	 * saklanmadığından 0 kabul edilir. Bozuk Base64, bilinmeyen sürüm, ayrıştırılamayan sayı/zaman/kimlik ya da negatif
	 * sayaç da 400'dür.
	 */
	static FeedPosition decode(String cursor, FeedOrder expected) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\|", -1);
			if (parts.length == PART_COUNT && VERSION.equals(parts[0])) {
				requireSameOrder(parts[SIGNATURE_INDEX], expected);
				return new FeedPosition(Instant.parse(parts[CREATED_AT_INDEX]), UUID.fromString(parts[ID_INDEX]),
						count(parts[SCORE_INDEX]), count(parts[LIKES_INDEX]), count(parts[REPOSTS_INDEX]));
			}
			if (parts.length == LEGACY_PART_COUNT && LEGACY_VERSION.equals(parts[0])) {
				if (!FeedOrder.of(List.of(PostSort.valueOf(parts[LEGACY_SORT_INDEX]))).equals(expected)) {
					throw new InvalidPostQueryException(SORT_MISMATCH);
				}
				return new FeedPosition(Instant.parse(parts[LEGACY_CREATED_AT_INDEX]),
						UUID.fromString(parts[LEGACY_ID_INDEX]), count(parts[LEGACY_SCORE_INDEX]), 0, 0);
			}
			throw new InvalidPostQueryException(INVALID);
		} catch (IllegalArgumentException | DateTimeParseException _) {
			throw new InvalidPostQueryException(INVALID);
		}
	}

	/** İmleçteki sıralama imzası sorgununkiyle aynı değilse 400; başka sıralama için üretilmiş imleç konum olarak anlamsızdır. */
	private static void requireSameOrder(String signature, FeedOrder expected) {
		if (!expected.signature().equals(signature)) {
			throw new InvalidPostQueryException(SORT_MISMATCH);
		}
	}

	/** Sayaç alanını ayrıştırır; sayı değilse {@link NumberFormatException} (bir {@code IllegalArgumentException}), negatifse 400 olur. */
	private static int count(String value) {
		int count = Integer.parseInt(value);
		if (count < 0) {
			throw new InvalidPostQueryException(INVALID);
		}
		return count;
	}
}
