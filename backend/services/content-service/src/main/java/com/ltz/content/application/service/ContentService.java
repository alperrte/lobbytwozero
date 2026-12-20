package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.CreateContentRequest;
import com.ltz.content.api.dto.request.UpdateContentRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.entity.ContentTranslationId;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.DraftLimitExceededException;
import com.ltz.content.domain.exception.DuplicateContentException;
import com.ltz.content.domain.exception.InvalidContentQueryException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.domain.exception.OfficialAnnouncementForbiddenException;
import com.ltz.content.domain.exception.PublishRequirementsNotMetException;
import com.ltz.content.domain.exception.TooManyContentsException;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryAssignmentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentCommentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentImageRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentSourceRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentTranslationRepository;

/**
 * Taslak oluşturma, düzenleme, silme ve detay okuma (CONT-05/06/07/08/18, CONT-02). Yazar yalnız doğrulanmış oturumdan alınır;
 * istemci yazarı, türü, dili ya da durumu değiştiremez. Taslak doğrulaması yayın doğrulamasından ayrıdır
 * ({@link ContentPublishRules}); yayımlanmış içerik düzenlenirken yayın kuralları yeniden denetlenir.
 */
@Service
public class ContentService {

	/** MVP kuralı: bir kullanıcı saatte en çok bu kadar yeni içerik oluşturabilir (silinenler dahil; silme kotayı sıfırlamaz). */
	static final int MAX_CREATIONS_PER_HOUR = 10;

	/** MVP kuralı: bir kullanıcının aynı anda en çok bu kadar etkin taslağı olabilir (sınırsız depolama büyümesini engeller). */
	static final int MAX_ACTIVE_DRAFTS = 20;

	/** İçerik Üreticisi rolü (CONT-17) için yüksek kotalar; normal kullanıcının yayımlama hakkı aynen korunur. */
	static final int CREATOR_MAX_CREATIONS_PER_HOUR = 30;

	/** İçerik Üreticisi rolü için etkin taslak sınırı. */
	static final int CREATOR_MAX_ACTIVE_DRAFTS = 50;

	/** Desteklenen diller (CONT-15). */
	static final Set<String> SUPPORTED_LOCALES = Set.of("tr", "en");

	/** Mükerrer içeriği engelleyen kısmi tekil indeksin adı (V101). */
	private static final String DUPLICATE_INDEX = "uq_contents_author_id_type_content_hash";
	private static final int MAX_CAUSE_DEPTH = 10;

	private final ContentRepository contentRepository;
	private final ContentTranslationRepository translationRepository;
	private final ContentImageRepository imageRepository;
	private final ContentCategoryAssignmentRepository assignmentRepository;
	private final ContentSourceRepository sourceRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final ContentFingerprint fingerprint;
	private final ContentAuditRecorder audit;
	private final CurrentUserPort currentUser;
	private final Clock clock;
	private final ContentInteractionPort interactions;
	private final ContentCommentRepository commentRepository;

	public ContentService(ContentRepository contentRepository, ContentTranslationRepository translationRepository,
			ContentImageRepository imageRepository, ContentCategoryAssignmentRepository assignmentRepository,
			ContentSourceRepository sourceRepository, ContentAccess contentAccess, ContentViewAssembler viewAssembler,
			ContentFingerprint fingerprint, ContentAuditRecorder audit, CurrentUserPort currentUser, Clock clock,
			ContentInteractionPort interactions, ContentCommentRepository commentRepository) {
		this.interactions = interactions;
		this.commentRepository = commentRepository;
		this.audit = audit;
		this.contentRepository = contentRepository;
		this.translationRepository = translationRepository;
		this.imageRepository = imageRepository;
		this.assignmentRepository = assignmentRepository;
		this.sourceRepository = sourceRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.fingerprint = fingerprint;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	@Transactional
	public ContentResponse createDraft(CreateContentRequest request) {
		UUID authorId = currentUser.requireUserId();
		if (request.type() == ContentType.ANNOUNCEMENT && !currentUser.hasAdminRole()) {
			throw new OfficialAnnouncementForbiddenException();
		}
		// Aynı yazarın eşzamanlı istekleri sıraya girer: kota sayımı ile kayıt arasına başka istek giremez.
		contentRepository.lockAuthorForCreation(authorId);
		Instant now = Instant.now(clock);
		requireWithinQuotas(authorId, now);

		String locale = request.locale() == null ? Content.DEFAULT_LOCALE : request.locale();
		String title = request.title().strip();
		String summary = clean(request.summary());
		String body = clean(request.body());
		String hash = fingerprint.of(locale, title, summary, body);
		if (contentRepository.existsByAuthorIdAndTypeAndContentHashAndDeletedAtIsNull(authorId, request.type(), hash)) {
			throw new DuplicateContentException();
		}

		Content content = saveUnique(Content.draft(authorId, request.type(), locale, hash, now));
		translationRepository.save(ContentTranslation.of(content.getId(), locale, title, summary, body));
		audit.recordIfAudited(content, ContentAuditAction.CREATE);
		return viewAssembler.assemble(content, locale);
	}

	/** Sahibi taslağını ya da yayımlanmış içeriğini düzenler (ilk dildeki metin); yayımlanmışsa yayın kuralları yeniden denetlenir. */
	@Transactional
	public ContentResponse updateContent(UUID contentId, UpdateContentRequest request) {
		Content content = contentAccess.loadManageable(contentId, currentUser.requireUserId());
		ContentAccess.requireEditRights(content, currentUser.hasAdminRole());
		if (!content.isEditableByOwner()) {
			throw new ContentNotEditableException();
		}
		ContentTranslation translation = translationRepository
				.findById(new ContentTranslationId(content.getId(), content.getDefaultLocale()))
				.orElseThrow(() -> new IllegalStateException("Content has no translation: " + content.getId()));
		Text next = mergeText(translation, request);
		if (!next.equals(Text.of(translation))) {
			if (content.isPublished()) {
				requirePublishable(content.getDefaultLocale(), next, viewAssembler.hasImage(content.getId()));
			}
			applyChange(content, translation, next);
			audit.recordIfAudited(content, ContentAuditAction.UPDATE);
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Sahibi içeriğini siler. Aynı transaction'da: {@code contents} satırına silme işareti konur (satır kalır, saatlik
	 * oluşturma kotası bu satırları saymaya devam eder); metin ({@code content_translations}), görsel baytları, kategori
	 * bağlantıları ve kaynaklar kalıcı olarak silinir; silinen metin için saklama süresi 0 gündür. Silinmiş içerik ve görselleri
	 * hiçbir yoldan okunamaz; ikinci silme 404 döner.
	 */
	@Transactional
	public void deleteContent(UUID contentId) {
		Content content = contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId());
		// Sahibin kendi kampanya haberini silmesi serbesttir; yalnız resmî duyuru yönetici rolü ister.
		ContentAccess.requireOfficialRights(content, currentUser.hasAdminRole());
		if (!content.isDeletableByOwner()) {
			throw new ContentNotEditableException();
		}
		audit.recordIfAudited(content, ContentAuditAction.DELETE);
		content.markDeleted(Instant.now(clock));
		contentRepository.save(content);
		imageRepository.deleteByContentId(contentId);
		translationRepository.deleteByContentId(contentId);
		assignmentRepository.deleteByContentId(contentId);
		sourceRepository.deleteByContentId(contentId);
		// Silinen haberin yorumları ve oyları da kalıcı olarak gider (silinmiş içerik hiçbir yoldan okunamaz).
		commentRepository.deleteByContentId(contentId);
		interactions.deleteForContent(contentId);
	}

	/**
	 * İçerik detayı (herkese açık): yayımlanmış içeriği misafir dahil herkes görür; taslağı ve diğer durumları yalnız sahibi
	 * (resmî duyuruda ayrıca her yönetici) görür, başkası için 404. {@code locale} istenen dildir; çeviri yoksa içeriğin ilk dili sunulur.
	 */
	@Transactional(readOnly = true)
	public ContentResponse getContent(UUID contentId, String locale) {
		if (locale != null && !SUPPORTED_LOCALES.contains(locale)) {
			throw new InvalidContentQueryException("The locale must be one of: tr, en.");
		}
		UUID viewerId = currentUser.findUserId().orElse(null);
		return viewAssembler.assemble(contentAccess.loadViewable(contentId, viewerId), locale);
	}

	private void requireWithinQuotas(UUID authorId, Instant now) {
		boolean creator = currentUser.hasContentCreatorRole();
		int hourlyLimit = creator ? CREATOR_MAX_CREATIONS_PER_HOUR : MAX_CREATIONS_PER_HOUR;
		int draftLimit = creator ? CREATOR_MAX_ACTIVE_DRAFTS : MAX_ACTIVE_DRAFTS;
		if (contentRepository.countByAuthorIdAndCreatedAtAfter(authorId, now.minus(Duration.ofHours(1))) >= hourlyLimit) {
			throw new TooManyContentsException();
		}
		if (contentRepository.countByAuthorIdAndStatusAndDeletedAtIsNull(authorId, ContentStatus.DRAFT) >= draftLimit) {
			throw new DraftLimitExceededException(draftLimit);
		}
	}

	/** Verilen alanları mevcut metinle birleştirir: verilmeyen alan korunur, boş özet/gövde alanı temizler. */
	private static Text mergeText(ContentTranslation current, UpdateContentRequest request) {
		if (request.title() == null && request.summary() == null && request.body() == null) {
			throw new InvalidContentRequestException("At least one of title, summary or body is required.");
		}
		String title = request.title() == null ? current.getTitle() : request.title().strip();
		if (title.isEmpty()) {
			throw new InvalidContentRequestException("The title must not be blank.");
		}
		return new Text(title,
				request.summary() == null ? current.getSummary() : clean(request.summary()),
				request.body() == null ? current.getBody() : clean(request.body()));
	}

	private static void requirePublishable(String locale, Text text, boolean hasImage) {
		var issues = ContentPublishRules.issuesFor(locale, text.title(), text.body(), hasImage);
		if (!issues.isEmpty()) {
			throw new PublishRequirementsNotMetException(issues);
		}
	}

	/** Mükerrer içeriği reddeder, yeni metni ve parmak izini kaydeder. */
	private void applyChange(Content content, ContentTranslation translation, Text next) {
		String hash = fingerprint.of(content.getDefaultLocale(), next.title(), next.summary(), next.body());
		if (!hash.equals(content.getContentHash()) && contentRepository
				.existsByAuthorIdAndTypeAndContentHashAndDeletedAtIsNullAndIdNot(content.getAuthorId(), content.getType(),
						hash, content.getId())) {
			throw new DuplicateContentException();
		}
		translation.rewrite(next.title(), next.summary(), next.body());
		translationRepository.save(translation);
		content.revise(hash, Instant.now(clock));
		saveUnique(content);
	}

	/** Yarışta (iki eşzamanlı istek) mükerrer içeriği veritabanının tekil indeksi yakalar; 409'a çevrilir. */
	private Content saveUnique(Content content) {
		try {
			return contentRepository.saveAndFlush(content);
		} catch (DataIntegrityViolationException exception) {
			if (violatesDuplicateIndex(exception)) {
				throw new DuplicateContentException(exception);
			}
			throw exception;
		}
	}

	private static boolean violatesDuplicateIndex(Throwable failure) {
		Throwable current = failure;
		for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH; depth++) {
			if (current.getMessage() != null && current.getMessage().contains(DUPLICATE_INDEX)) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	/** Bir çevirinin düzenlenebilir metni; değer eşitliğiyle "değişiklik var mı" sorusunu yanıtlar. */
	private record Text(String title, String summary, String body) {

		static Text of(ContentTranslation translation) {
			return new Text(translation.getTitle(), translation.getSummary(), translation.getBody());
		}
	}

	/** Boş/yalnız boşluk metin "yok" sayılır (null); aksi halde baştaki ve sondaki boşluklar kırpılır. */
	static String clean(String text) {
		if (text == null) {
			return null;
		}
		String stripped = text.strip();
		return stripped.isEmpty() ? null : stripped;
	}
}
