package com.ltz.content.application.service;

import org.springframework.stereotype.Component;

import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.exception.PublishRequirementsNotMetException;
import com.ltz.content.infrastructure.persistence.repository.ContentImageRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Yayımlanmış içeriğin yayın kurallarını görsel değişikliğinden sonra korur ({@link ContentPublishRules}): görselli bir haber
 * kısa gövdeyle yayımlanabildiği için son görselin silinmesi, gövdesi 30 karakterden kısa bir yayını kurala aykırı bırakırdı.
 * Bu durumda silme reddedilir (422, {@code issues}); çağıranın transaction'ı geri alınır.
 */
@Component
public class PublishedContentGuard {

	private final ContentImageRepository imageRepository;
	private final ContentTranslationRepository translationRepository;

	public PublishedContentGuard(ContentImageRepository imageRepository,
			ContentTranslationRepository translationRepository) {
		this.imageRepository = imageRepository;
		this.translationRepository = translationRepository;
	}

	/**
	 * İçerik yayımlanmışsa ve artık görseli yoksa bütün çevirilerin görselsiz yayın kuralını sağlamasını ister. Görsel silme
	 * işleminden <b>sonra</b> (silme flush edilmiş olarak) çağrılır ki {@code hasValidImage} güncel durumu görsün; taslakta
	 * ve hâlâ görseli olan içerikte etkisizdir.
	 *
	 * @throws PublishRequirementsNotMetException görselsiz kalan yayında kurala uymayan çeviri varsa; çağıranın
	 *         transaction'ı geri alınır ve silinen görsel geri gelir
	 */
	public void requirePublishableAfterImageChange(Content content) {
		if (!content.isPublished() || imageRepository.hasValidImage(content.getId())) {
			return;
		}
		// Görsel kalmadı: gövde için görselli içeriğe tanınan muafiyet bitti, her dil 30 karakter kuralına tabidir.
		ContentPublishRules.requirePublishable(translationRepository.findByIdContentId(content.getId()), false);
	}
}
