package com.ltz.community.application.service;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * Forum başlığından adres kısaltması (slug) üretir: Türkçe karakterler sadeleşir, {@code [a-z0-9]} ve tekil tire kalır
 * ({@code Forum.SLUG_PATTERN}, 3-80 karakter). Benzersizlik çağıranın denetimindedir; çakışmada {@link #withSuffix} kısa
 * rastgele bir ek verir.
 */
final class ForumSlugs {

	static final int MAX_LENGTH = 80;

	/** Çakışmada tabana eklenen rastgele ekin uzunluğu. */
	private static final int SUFFIX_LENGTH = 6;

	/** Bundan kısa kalan sade slug kullanışsız sayılır ve yerine {@link #FALLBACK} verilir. */
	private static final int MIN_LENGTH = 3;

	/** Eke yer bırakmak için taban kısaltma bu uzunlukta kesilir ({@code -} + {@value #SUFFIX_LENGTH} karakter ek). */
	static final int BASE_MAX_LENGTH = MAX_LENGTH - 1 - SUFFIX_LENGTH;

	private static final String FALLBACK = "forum";
	private static final String SUFFIX_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
	private static final RandomGenerator RANDOM = new SecureRandom();

	private ForumSlugs() {
	}

	/**
	 * Başlıktan taban slug üretir. Türkçe noktasız/noktalı i harfleri önce ASCII karşılığına çevrilir (NFD ayrıştırması
	 * bunları dönüştürmez), aksan işaretleri atılır, küçük harfe indirilir ve {@code [a-z0-9]} dışındaki her dizi tek
	 * tireye indirgenir. Sonuç {@link #BASE_MAX_LENGTH} karakterde kesilir; çok kısa kalırsa {@code forum} verilir.
	 * Benzersizlik burada sağlanmaz, çağıran servis çakışmayı {@link #withSuffix} ile çözer.
	 */
	static String fromTitle(String title) {
		String plain = Normalizer.normalize(title.replace('ı', 'i').replace('İ', 'I'), Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", "-");
		plain = trimDashes(plain);
		if (plain.length() > BASE_MAX_LENGTH) {
			plain = trimDashes(plain.substring(0, BASE_MAX_LENGTH));
		}
		return plain.length() < MIN_LENGTH ? FALLBACK : plain;
	}

	/** Baştaki ve sondaki tireleri atar (regex yok: geri izleme maliyeti doğmaz). */
	private static String trimDashes(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && value.charAt(start) == '-') {
			start++;
		}
		while (end > start && value.charAt(end - 1) == '-') {
			end--;
		}
		return value.substring(start, end);
	}

	/**
	 * Tabana {@code -xxxxxx} biçiminde rastgele bir ek getirir ({@link SecureRandom} ile küçük harf ve rakamdan oluşan
	 * {@value #SUFFIX_LENGTH} karakter). Çakışan slug için yeni bir aday üretmekte kullanılır; tahmin edilemez olması
	 * ardışık slug taramasını zorlaştırır.
	 */
	static String withSuffix(String base) {
		StringBuilder suffix = new StringBuilder(SUFFIX_LENGTH);
		for (int i = 0; i < SUFFIX_LENGTH; i++) {
			suffix.append(SUFFIX_ALPHABET.charAt(RANDOM.nextInt(SUFFIX_ALPHABET.length())));
		}
		return base + "-" + suffix;
	}
}
