package com.ltz.content.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.api.dto.response.InteractionResponse;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.VoteDirection;
import com.ltz.content.infrastructure.persistence.repository.CategoryCode;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryAssignmentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentImageRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentSourceRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Bir içeriğin tam görünümünü toplar: çeviriler (istenen dil, yoksa içeriğin ilk dili), görsel bilgisi (baytlar olmadan),
 * kategori kodları ve kaynaklar. Her çağrı sabit sayıda sorgu yapar.
 */
@Component
public class ContentViewAssembler {

	private final ContentTranslationRepository translationRepository;
	private final ContentImageRepository imageRepository;
	private final ContentCategoryAssignmentRepository assignmentRepository;
	private final ContentSourceRepository sourceRepository;
	private final ContentMapper contentMapper;
	private final ContentInteractionPort interactions;
	private final CurrentUserPort currentUser;

	/** Etkileşim özeti olmadan (birim testleri için; sayaçlar sıfır döner). */
	public ContentViewAssembler(ContentTranslationRepository translationRepository, ContentImageRepository imageRepository,
			ContentCategoryAssignmentRepository assignmentRepository, ContentSourceRepository sourceRepository,
			ContentMapper contentMapper) {
		this(translationRepository, imageRepository, assignmentRepository, sourceRepository, contentMapper, null, null);
	}

	@Autowired
	public ContentViewAssembler(ContentTranslationRepository translationRepository, ContentImageRepository imageRepository,
			ContentCategoryAssignmentRepository assignmentRepository, ContentSourceRepository sourceRepository,
			ContentMapper contentMapper, ContentInteractionPort interactions, CurrentUserPort currentUser) {
		this.interactions = interactions;
		this.currentUser = currentUser;
		this.translationRepository = translationRepository;
		this.imageRepository = imageRepository;
		this.assignmentRepository = assignmentRepository;
		this.sourceRepository = sourceRepository;
		this.contentMapper = contentMapper;
	}

	/**
	 * İçeriğin tam yanıtını kurar. {@code preferredLocale} null ise ya da o dilde çeviri yoksa içeriğin ilk dilindeki
	 * çeviri sunulur. Çeviri, görsel, kategori ve kaynaklar ayrı sorgularla okunur (içerik başına sabit sorgu sayısı).
	 */
	public ContentResponse assemble(Content content, String preferredLocale) {
		List<ContentTranslation> translations = translationRepository.findByIdContentId(content.getId());
		ContentTranslation shown = pick(content, translations, preferredLocale);
		List<String> categories = assignmentRepository.findCodesByContentIds(List.of(content.getId())).stream()
				.map(CategoryCode::getCode).toList();
		return contentMapper.toResponse(content, shown,
				imageRepository.findByContentIdOrderBySortOrderAsc(content.getId()), categories,
				sourceRepository.findByContentIdOrderBySortOrderAsc(content.getId()),
				availableLocales(content, translations), interaction(content));
	}

	/** Yayımlanmış içeriğin sayaçları ve çağıranın oyu; diğer durumlarda sıfır. */
	private InteractionResponse interaction(Content content) {
		if (interactions == null || !content.isPublished()) {
			return InteractionResponse.NONE;
		}
		VoteDirection myVote = currentUser == null ? null
				: currentUser.findUserId().flatMap(userId -> interactions.voteOf(content.getId(), userId)).orElse(null);
		return ContentMapper.interaction(interactions.counts(content.getId()), myVote);
	}

	/**
	 * Yayın kuralı için içerikte en az bir geçerli görsel var mı ({@link ContentPublishRules}); bilgi yalnız sunucudaki
	 * görsel kayıtlarından gelir, istemci beyanı kullanılmaz.
	 */
	public boolean hasImage(UUID contentId) {
		return imageRepository.hasValidImage(contentId);
	}

	/** İlk dildeki çeviri her içerikte bulunmak zorundadır; yoksa veri tutarsızdır (500). */
	public ContentTranslation defaultTranslation(Content content, List<ContentTranslation> translations) {
		return translations.stream()
				.filter(translation -> translation.getId().locale().equals(content.getDefaultLocale()))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("Content has no translation: " + content.getId()));
	}

	/** İstenen dildeki çeviriyi seçer; istek yoksa ya da o dilde çeviri yoksa ilk dildeki çeviriye döner. */
	private ContentTranslation pick(Content content, List<ContentTranslation> translations, String preferredLocale) {
		if (preferredLocale != null) {
			for (ContentTranslation translation : translations) {
				if (translation.getId().locale().equals(preferredLocale)) {
					return translation;
				}
			}
		}
		return defaultTranslation(content, translations);
	}

	/** Çevirisi bulunan dillerin listesi: ilk dil başta, kalanlar alfabetik. */
	private static List<String> availableLocales(Content content, List<ContentTranslation> translations) {
		List<String> locales = new ArrayList<>(translations.stream().map(translation -> translation.getId().locale())
				.sorted(Comparator.naturalOrder()).toList());
		// İlk dil her zaman başta gelir.
		locales.remove(content.getDefaultLocale());
		locales.addFirst(content.getDefaultLocale());
		return locales;
	}
}
