package com.ltz.community.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import com.ltz.community.domain.exception.InvalidPostQueryException;

/**
 * (oluşturulma zamanı, id) ikilisini taşıyan opak keyset imleci; eskiden yeniye sıralı listeler (yorum, yanıt,
 * forum) için kullanılır. İmleç yalnız başlangıç konumunu belirler (yetki veya filtre taşımaz); bozuk imleç 400'dür.
 */
final class TimeIdCursor {

	record Position(Instant createdAt, UUID id) {
	}

	/** Geçersiz imleç için hata metni; {@link PostCursor} de aynı metni kullanır. */
	static final String INVALID = "The cursor is invalid.";

	private static final String VERSION = "t1";

	/** İmleç biçimi: {@code t1|<createdAt>|<id>}. */
	private static final int PART_COUNT = 3;
	private static final int CREATED_AT_INDEX = 1;
	private static final int ID_INDEX = 2;

	private TimeIdCursor() {
	}

	/** Konumu {@code t1|<createdAt>|<id>} biçiminde birleştirip dolgusuz URL-güvenli Base64 ile opak bir dizeye çevirir. */
	static String encode(Instant createdAt, UUID id) {
		String raw = String.join("|", VERSION, createdAt.toString(), id.toString());
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * İmleci konuma çevirir. Base64 çözülemezse, parça sayısı ya da sürüm uyuşmazsa, zaman veya kimlik ayrıştırılamazsa
	 * {@link InvalidPostQueryException} (400) fırlatılır; ayrıntı istemciye sızdırılmaz.
	 */
	static Position decode(String cursor) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\|", -1);
			if (parts.length != PART_COUNT || !VERSION.equals(parts[0])) {
				throw new InvalidPostQueryException(INVALID);
			}
			return new Position(Instant.parse(parts[CREATED_AT_INDEX]), UUID.fromString(parts[ID_INDEX]));
		} catch (IllegalArgumentException | DateTimeParseException _) {
			throw new InvalidPostQueryException(INVALID);
		}
	}
}
