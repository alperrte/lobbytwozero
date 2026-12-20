package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.ltz.content.api.dto.response.ContentImageContent;
import com.ltz.content.api.dto.response.ContentImageResponse;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.service.ImageSanitizer.SanitizedImage;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentImage;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.exception.ContentImageLimitExceededException;
import com.ltz.content.domain.exception.ContentImageNotFoundException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentImageRepository;

/**
 * İçerik görselleri (CONT-14). Ekleme ve silme yalnız sahibine ve yalnız taslak ya da yayımlanmış içeriğe açıktır; okuma,
 * yayımlanmış içerik için herkese (misafir dahil) açıktır, taslak görseline yalnız sahibi erişir (başkası için 404). Görsel
 * baytları ayrı bir media-service yerine bu servisin veritabanında tutulur.
 */
@Service
public class ContentImageService {

	private final ContentImageRepository imageRepository;
	private final ContentAccess contentAccess;
	private final ImageSanitizer imageSanitizer;
	private final ContentMapper contentMapper;
	private final ContentAuditRecorder audit;
	private final TransactionOperations transactions;
	private final CurrentUserPort currentUser;
	private final Clock clock;
	private final PublishedContentGuard publishedGuard;

	public ContentImageService(ContentImageRepository imageRepository, ContentAccess contentAccess,
			ImageSanitizer imageSanitizer, ContentMapper contentMapper, ContentAuditRecorder audit,
			TransactionOperations transactions, CurrentUserPort currentUser, Clock clock,
			PublishedContentGuard publishedGuard) {
		this.publishedGuard = publishedGuard;
		this.audit = audit;
		this.transactions = transactions;
		this.imageRepository = imageRepository;
		this.contentAccess = contentAccess;
		this.imageSanitizer = imageSanitizer;
		this.contentMapper = contentMapper;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Yetki ve sınır önce kilitsiz denetlenir; görsel <b>transaction dışında</b> işlenir (bağlantı havuzu küçüktür ve
	 * işleme sırası beklenebilir); kayıt sırasında içerik satır kilidiyle yeniden yüklenip aynı kurallar tekrar uygulanır.
	 * Alternatif metinler isteğe bağlıdır.
	 */
	public ContentImageResponse addImage(UUID contentId, byte[] upload, String altTr, String altEn) {
		UUID userId = currentUser.requireUserId();
		String turkish = cleanAltText(altTr);
		String english = cleanAltText(altEn);
		requireRoomForImage(requireEditable(contentAccess.loadManageable(contentId, userId)));
		SanitizedImage image = imageSanitizer.sanitize(upload);
		return transactions.execute(status -> {
			Content content = requireEditable(contentAccess.loadManageableForUpdate(contentId, userId));
			List<Integer> usedSlots = requireRoomForImage(content);
			ContentImage saved = imageRepository.save(ContentImage.attach(contentId, image.content(), image.mimeType(),
					image.width(), image.height(), firstFreeSlot(usedSlots), Instant.now(clock))
					.describedAs(turkish, english));
			audit.recordIfAudited(content, ContentAuditAction.IMAGE_ADD);
			return contentMapper.toResponse(saved);
		});
	}

	@Transactional(readOnly = true)
	public ContentImageContent getImage(UUID contentId, UUID imageId) {
		contentAccess.loadViewable(contentId, currentUser.findUserId().orElse(null));
		ContentImage image = imageRepository.findByIdAndContentId(imageId, contentId)
				.orElseThrow(ContentImageNotFoundException::new);
		return new ContentImageContent(image.getContent(), image.getMimeType());
	}

	@Transactional
	public void deleteImage(UUID contentId, UUID imageId) {
		Content content = requireEditable(
				contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId()));
		ContentImage image = imageRepository.findByIdAndContentId(imageId, contentId)
				.orElseThrow(ContentImageNotFoundException::new);
		imageRepository.delete(image);
		imageRepository.flush();
		// Görselli kısa haberin son görseli silinirse görselsiz yayın kuralı (gövde ≥ 30) yeniden uygulanır; aksi halde geri alınır.
		publishedGuard.requirePublishableAfterImageChange(content);
		audit.recordIfAudited(content, ContentAuditAction.IMAGE_DELETE);
	}

	private Content requireEditable(Content content) {
		ContentAccess.requireEditRights(content, currentUser.hasAdminRole());
		if (!content.isEditableByOwner()) {
			throw new ContentNotEditableException();
		}
		return content;
	}

	/** Dolu sıra numaralarını döndürür; içerikte yer yoksa 409. */
	private List<Integer> requireRoomForImage(Content content) {
		List<Integer> usedSlots = imageRepository.findSortOrdersByContentId(content.getId());
		if (usedSlots.size() >= ContentImage.MAX_IMAGES_PER_CONTENT) {
			throw new ContentImageLimitExceededException(ContentImage.MAX_IMAGES_PER_CONTENT);
		}
		return usedSlots;
	}

	/** Boş metin "yok" sayılır; alternatif metin düz metindir, kontrol karakteri içermez ve sınırlıdır. */
	private static String cleanAltText(String raw) {
		String text = ContentService.clean(raw);
		if (text == null) {
			return null;
		}
		if (text.length() > ContentImage.ALT_TEXT_MAX_LENGTH
				|| !text.matches(ContentTranslation.TITLE_ALLOWED_CHARACTERS)) {
			throw new InvalidContentRequestException("An alternative text must be at most "
					+ ContentImage.ALT_TEXT_MAX_LENGTH + " characters without control characters.");
		}
		return text;
	}

	private static int firstFreeSlot(List<Integer> usedSlots) {
		Set<Integer> used = new HashSet<>(usedSlots);
		int slot = 0;
		while (used.contains(slot)) {
			slot++;
		}
		return slot;
	}
}
