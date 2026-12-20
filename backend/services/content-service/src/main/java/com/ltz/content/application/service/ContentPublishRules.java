package com.ltz.content.application.service;

import java.util.ArrayList;
import java.util.List;

import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.PublishIssue;
import com.ltz.content.domain.exception.PublishRequirementsNotMetException;

/**
 * Yayın için gereken asgari içerik kuralları (MVP kararı, LTZ-NIS-CONT-01): başlık en az 5, gövde en az 30 karakter; baştaki
 * ve sondaki boşluklar sayılmaz. İçerikte en az bir görsel varsa gövde için asgari uzunluk uygulanmaz (gövde boş da olabilir);
 * görselsiz içerikte 30 karakter kuralı aynen geçerlidir. "Görsel var" bilgisi istemciden alınmaz, yalnız sunucudaki
 * {@code content_images} satırlarından gelir (satırlar yalnız doğrulanmış yükleme ile oluşur; boş ya da geçersiz görsel kaydı
 * V102 kısıtlarıyla engellenir). Bu kurallar yalnız yayın sırasında (ve yayımlanmış içeriğin düzenlenmesinde) uygulanır ve
 * taslak kaydetmeyi engellemez: taslakta yalnız başlık zorunludur, özet ve gövde boş olabilir (bkz. {@code ContentTranslation}).
 * Özet için asgari uzunluk yoktur.
 *
 * <p>Kuralın tek uygulayıcısı {@code requirePublishable} metotlarıdır: yayınlama, yayımlanmış içeriğin düzenlenmesi, çeviri
 * ekleme ve son görselin silinmesi aynı denetimi buradan geçirir, böylece kural bir yerde değiştiğinde hepsi birlikte değişir.
 */
public final class ContentPublishRules {

	public static final int MIN_TITLE_LENGTH = 5;
	public static final int MIN_BODY_LENGTH = 30;

	private ContentPublishRules() {
	}

	/**
	 * Yayını engelleyen eksiklerin listesi; boşsa çeviri yayınlanabilir. {@code hasImage} doğruysa gövde uzunluğu
	 * denetlenmez; başlık kuralı görselden bağımsız her zaman uygulanır.
	 */
	public static List<PublishIssue> check(String title, String body, boolean hasImage) {
		List<PublishIssue> issues = new ArrayList<>();
		if (lengthOf(title) < MIN_TITLE_LENGTH) {
			issues.add(PublishIssue.TITLE_TOO_SHORT);
		}
		if (!hasImage && lengthOf(body) < MIN_BODY_LENGTH) {
			issues.add(PublishIssue.BODY_TOO_SHORT);
		}
		return issues;
	}

	/** {@link #check} sonucunu {@code <dil>:<kod>} biçimli dizelere çevirir (ör. {@code tr:BODY_TOO_SHORT}). */
	public static List<String> issuesFor(String locale, String title, String body, boolean hasImage) {
		return check(title, body, hasImage).stream().map(issue -> locale + ":" + issue.name()).toList();
	}

	/**
	 * İçeriğin bütün çevirilerini yayın kuralına göre denetler; ilk eksikte durmaz, bütün dillerin eksiklerini tek
	 * hatada toplar (kullanıcı hepsini bir seferde görsün). {@code hasImage} içerik düzeyindedir: görsel
	 * her dilin gövde kuralını birlikte gevşetir.
	 *
	 * @throws PublishRequirementsNotMetException en az bir çeviride eksik varsa (422, {@code issues} listesiyle)
	 */
	public static void requirePublishable(List<ContentTranslation> translations, boolean hasImage) {
		List<String> issues = new ArrayList<>();
		for (ContentTranslation translation : translations) {
			issues.addAll(issuesFor(translation.getId().locale(), translation.getTitle(), translation.getBody(), hasImage));
		}
		if (!issues.isEmpty()) {
			throw new PublishRequirementsNotMetException(issues);
		}
	}

	/**
	 * Henüz kaydedilmemiş tek bir çeviri metnini denetler (yayımlanmış içeriğe çeviri eklerken ya da ilk dildeki metni
	 * düzenlerken): değişiklik veritabanına yazılmadan önce çağrılır, kuralı bozan metin hiç kaydedilmez.
	 *
	 * @throws PublishRequirementsNotMetException metin kuralı sağlamıyorsa (422)
	 */
	public static void requirePublishable(String locale, String title, String body, boolean hasImage) {
		List<String> issues = issuesFor(locale, title, body, hasImage);
		if (!issues.isEmpty()) {
			throw new PublishRequirementsNotMetException(issues);
		}
	}

	/** Boşluklar atıldıktan sonraki uzunluk; null 0 sayılır. */
	private static int lengthOf(String text) {
		return text == null ? 0 : text.strip().length();
	}
}
