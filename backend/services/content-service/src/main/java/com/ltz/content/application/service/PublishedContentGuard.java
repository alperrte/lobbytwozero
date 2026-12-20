package com.ltz.content.application.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentTranslation;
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

	/** İçerik yayımlanmışsa ve artık görseli yoksa bütün çevirilerin görselsiz yayın kuralını sağlamasını ister. */
	public void requirePublishableAfterImageChange(Content content) {
		if (!content.isPublished() || imageRepository.hasValidImage(content.getId())) {
			return;
		}
		List<String> issues = new ArrayList<>();
		for (ContentTranslation translation : translationRepository.findByIdContentId(content.getId())) {
			issues.addAll(ContentPublishRules.issuesFor(translation.getId().locale(), translation.getTitle(),
					translation.getBody(), false));
		}
		if (!issues.isEmpty()) {
			throw new PublishRequirementsNotMetException(issues);
		}
	}
}
