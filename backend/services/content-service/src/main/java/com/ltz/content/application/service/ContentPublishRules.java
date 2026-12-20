package com.ltz.content.application.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Yayın için gereken asgari içerik kuralları (MVP kararı, LTZ-NIS-CONT-01): başlık en az 5, gövde en az 30 karakter; baştaki
 * ve sondaki boşluklar sayılmaz. 2026-12-19 (Haberler → Topluluk): içerikte en az bir görsel varsa gövde için asgari uzunluk
 * uygulanmaz (gövde boş da olabilir); görselsiz içerikte 30 karakter kuralı aynen geçerlidir. "Görsel var" bilgisi istemciden
 * alınmaz, yalnız sunucudaki {@code content_images} satırlarından gelir (satırlar yalnız doğrulanmış yükleme ile oluşur; boş
 * ya da geçersiz görsel kaydı V102 kısıtlarıyla engellenir). Bu kurallar yalnız yayın sırasında (ve yayımlanmış içeriğin
 * düzenlenmesinde) uygulanır ve taslak kaydetmeyi engellemez: taslakta yalnız başlık zorunludur, özet ve gövde boş olabilir
 * (bkz. {@code ContentTranslation}). Özet için asgari uzunluk yoktur.
 */
public final class ContentPublishRules {

	public static final int MIN_TITLE_LENGTH = 5;
	public static final int MIN_BODY_LENGTH = 30;

	public enum Issue {
		TITLE_TOO_SHORT,
		BODY_TOO_SHORT
	}

	private ContentPublishRules() {
	}

	/** Görselsiz içerik için yayını engelleyen eksiklerin listesi; boşsa içerik yayınlanabilir. */
	public static List<Issue> check(String title, String body) {
		return check(title, body, false);
	}

	/** Yayını engelleyen eksiklerin listesi; {@code hasImage} doğruysa gövde uzunluğu denetlenmez. */
	public static List<Issue> check(String title, String body, boolean hasImage) {
		List<Issue> issues = new ArrayList<>();
		if (lengthOf(title) < MIN_TITLE_LENGTH) {
			issues.add(Issue.TITLE_TOO_SHORT);
		}
		if (!hasImage && lengthOf(body) < MIN_BODY_LENGTH) {
			issues.add(Issue.BODY_TOO_SHORT);
		}
		return issues;
	}

	/** Görselsiz içerik için {@link #issuesFor(String, String, String, boolean)}. */
	public static List<String> issuesFor(String locale, String title, String body) {
		return issuesFor(locale, title, body, false);
	}

	/** {@link #check} sonucunu {@code <dil>:<kod>} biçimli dizelere çevirir (ör. {@code tr:BODY_TOO_SHORT}). */
	public static List<String> issuesFor(String locale, String title, String body, boolean hasImage) {
		return check(title, body, hasImage).stream().map(issue -> locale + ":" + issue.name()).toList();
	}

	private static int lengthOf(String text) {
		return text == null ? 0 : text.strip().length();
	}
}
