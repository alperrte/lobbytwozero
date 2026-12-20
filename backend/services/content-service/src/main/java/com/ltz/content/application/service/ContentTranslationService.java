package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.TranslationRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.entity.ContentTranslationId;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.exception.ContentTranslationNotFoundException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Çoklu dil (CONT-15): içeriğin Türkçe ve İngilizce çevirileri. İlk dildeki çeviri {@code PATCH /contents/{id}} ile düzenlenir;
 * bu servis diğer dildeki çeviriyi ekler/tamamen değiştirir ya da siler. İlk dildeki çeviri silinemez. Yayımlanmış içerikte
 * çeviri de yayın kurallarını (başlık en az 5, gövde en az 30 karakter) sağlamalıdır.
 */
@Service
public class ContentTranslationService {

	private final ContentRepository contentRepository;
	private final ContentTranslationRepository translationRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final ContentAuditRecorder audit;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentTranslationService(ContentRepository contentRepository,
			ContentTranslationRepository translationRepository, ContentAccess contentAccess,
			ContentViewAssembler viewAssembler, ContentAuditRecorder audit, CurrentUserPort currentUser, Clock clock) {
		this.audit = audit;
		this.contentRepository = contentRepository;
		this.translationRepository = translationRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Verilen dildeki çeviriyi ekler ya da tamamen değiştirir (PUT) ve içeriği çevrilmiş dil görünümüyle döndürür. İçerik
	 * satırı kilitli yüklenir; çeviri, içerik zamanı ve denetim kaydı tek transaction'da yazılır.
	 *
	 * @throws InvalidContentRequestException dil desteklenmiyorsa, dil içeriğin ilk dili ise (o dil PATCH ile düzenlenir)
	 *         ya da başlık boşsa (400)
	 * @throws com.ltz.content.domain.exception.PublishRequirementsNotMetException içerik yayımlanmışsa ve yeni metin
	 *         yayın kurallarını sağlamıyorsa (422)
	 */
	@Transactional
	public ContentResponse putTranslation(UUID contentId, String locale, TranslationRequest request) {
		Content content = editableOwned(contentId, locale);
		if (content.getDefaultLocale().equals(locale)) {
			throw new InvalidContentRequestException(
					"The original language is edited with PATCH on the content, not as a translation.");
		}
		String title = request.title().strip();
		if (title.isEmpty()) {
			throw new InvalidContentRequestException(ContentService.BLANK_TITLE_MESSAGE);
		}
		String summary = ContentService.clean(request.summary());
		String body = ContentService.clean(request.body());
		// Yayımlanmış içerikte yeni metin kaydedilmeden önce yayın kuralı denetlenir: kuralı bozan çeviri hiç yazılmaz.
		if (content.isPublished()) {
			ContentPublishRules.requirePublishable(locale, title, body, viewAssembler.hasImage(contentId));
		}
		ContentTranslationId id = new ContentTranslationId(contentId, locale);
		ContentTranslation translation = translationRepository.findById(id)
				.orElseGet(() -> ContentTranslation.of(contentId, locale, title, summary, body));
		translation.rewrite(title, summary, body);
		translationRepository.save(translation);
		touch(content);
		audit.recordIfAudited(content, ContentAuditAction.TRANSLATION_PUT);
		return viewAssembler.assemble(content, locale);
	}

	/**
	 * Diğer dildeki çeviriyi siler ve içeriği ilk dil görünümüyle döndürür.
	 *
	 * @throws InvalidContentRequestException dil desteklenmiyorsa ya da ilk dildeki çeviri silinmek isteniyorsa (400)
	 * @throws ContentTranslationNotFoundException o dilde çeviri yoksa (404)
	 */
	@Transactional
	public ContentResponse deleteTranslation(UUID contentId, String locale) {
		Content content = editableOwned(contentId, locale);
		if (content.getDefaultLocale().equals(locale)) {
			throw new InvalidContentRequestException("The original language translation cannot be deleted.");
		}
		ContentTranslationId id = new ContentTranslationId(contentId, locale);
		if (!translationRepository.existsById(id)) {
			throw new ContentTranslationNotFoundException();
		}
		translationRepository.deleteById(id);
		// Silme hemen yazılır; ardından kurulan görünüm çeviri listesini veritabanından okur.
		translationRepository.flush();
		touch(content);
		audit.recordIfAudited(content, ContentAuditAction.TRANSLATION_DELETE);
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Çeviri işlemleri için içeriği hazırlar: dil önce denetlenir (veritabanına gitmeden), sonra içerik satır kilidiyle
	 * yüklenir ve çağıranın yönetebildiği, düzenlenebilir durumda olduğu doğrulanır.
	 */
	private Content editableOwned(UUID contentId, String locale) {
		if (!ContentService.SUPPORTED_LOCALES.contains(locale)) {
			throw new InvalidContentRequestException(ContentService.UNSUPPORTED_LOCALE_MESSAGE);
		}
		Content content = contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId());
		ContentAccess.requireEditable(content, currentUser.hasAdminRole());
		return content;
	}

	/** İçeriğin değişiklik zamanını günceller; çeviri değişimi içeriği "düzenlenmiş" yapar. */
	private void touch(Content content) {
		content.touch(Instant.now(clock));
		contentRepository.save(content);
	}
}
