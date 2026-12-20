package com.ltz.content.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import com.ltz.content.application.port.ContentFeedPort.Position;
import com.ltz.content.domain.exception.InvalidContentQueryException;

/**
 * (yayınlanma zamanı, id) ikilisini taşıyan opak keyset imleci. İmleç yalnız başlangıç konumunu belirler (yetki ya da filtre
 * taşımaz); bozuk imleç 400'dür. Sonraki sayfa istenirken aynı filtreler verilmelidir.
 *
 * <p>İmleç {@code <sürüm>|<zaman>|<id>} metninin URL-güvenli Base64 hâlidir. Zaman tek başına yeterli değildir (aynı anda
 * oluşan kayıtlar olabilir); {@code id} eşitlikte sıralamayı kesinleştirir, böylece sayfa sınırında kayıt atlanmaz ya da
 * tekrarlanmaz.
 */
final class PublishedCursor {

	/** Herkese açık akışın imleci: zaman alanı yayınlanma zamanıdır. */
	private static final String VERSION = "p1";
	/** Yönetim listesinin imleci (oluşturulma zamanı); iki listenin imleçleri birbirinin yerine geçmez. */
	private static final String CREATED_VERSION = "c1";
	private static final String INVALID = "The cursor is invalid.";

	private PublishedCursor() {
	}

	/** Herkese açık akış için imleç üretir; {@code publishedAt} sayfanın son kaydının yayınlanma zamanıdır. */
	static String encode(Instant publishedAt, UUID id) {
		return encode(VERSION, publishedAt, id);
	}

	/** Yönetim listesi ve yorum listesi için imleç üretir; zaman alanı oluşturulma zamanıdır. */
	static String encodeCreated(Instant createdAt, UUID id) {
		return encode(CREATED_VERSION, createdAt, id);
	}

	/**
	 * {@link #encode} imlecini çözer; yönetim imleci verilirse sürüm uyuşmaz ve reddedilir.
	 *
	 * @throws InvalidContentQueryException imleç bozuksa ya da başka listeye aitse (400)
	 */
	static Position decode(String cursor) {
		return decode(VERSION, cursor);
	}

	/**
	 * {@link #encodeCreated} imlecini çözer. {@link Position#publishedAt()} alanı burada oluşturulma zamanını taşır.
	 *
	 * @throws InvalidContentQueryException imleç bozuksa ya da başka listeye aitse (400)
	 */
	static Position decodeCreated(String cursor) {
		return decode(CREATED_VERSION, cursor);
	}

	private static String encode(String version, Instant at, UUID id) {
		String raw = String.join("|", version, at.toString(), id.toString());
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * İmleç istemciden geldiği için güvenilmez girdidir: Base64, bölme, zaman ve UUID ayrıştırma hatalarının hepsi aynı
	 * 400'e çevrilir ve hata ayrıntısı sızdırılmaz. Limit {@code -1} sondaki boş parçaları da korur; böylece eksik parça
	 * sessizce atlanmaz, parça sayısı denetimine takılır.
	 */
	private static Position decode(String version, String cursor) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\|", -1);
			if (parts.length != 3 || !version.equals(parts[0])) {
				throw new InvalidContentQueryException(INVALID);
			}
			return new Position(Instant.parse(parts[1]), UUID.fromString(parts[2]));
		} catch (IllegalArgumentException | DateTimeParseException _) {
			throw new InvalidContentQueryException(INVALID);
		}
	}
}
