package com.ltz.content.application.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.ltz.content.api.dto.request.ReplaceCategoriesRequest;
import com.ltz.content.api.dto.request.ReplaceSourcesRequest;
import com.ltz.content.api.dto.request.PublicationDateRequest;
import com.ltz.content.api.dto.request.SourceRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.port.GameCatalogPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentCategory;
import com.ltz.content.domain.entity.ContentCategoryAssignment;
import com.ltz.content.domain.entity.ContentSource;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.exception.GameNotAvailableException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryAssignmentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentSourceRepository;

/**
 * İçerik üst verisi: kategoriler (CONT-03), kaynaklar (CONT-16) ve ilişkili oyun (CONT-01/13). Hepsi yalnız sahibi için ve
 * yalnız taslak ya da yayımlanmış içerikte geçerlidir; kategori ve kaynak listeleri tamamen değiştirilir (boş liste temizler).
 * Oyun bağlantısı game-service'te doğrulanır; bu dış çağrı transaction dışında yapılır (bağlantı havuzu küçüktür), çakışma
 * {@code @Version} ile yakalanır.
 */
@Service
public class ContentMetadataService {

	/** Kaynak bağlantısı geçersiz olduğunda döner (şema, sunucu adı, kullanıcı bilgisi ya da uzunluk kuralı bozuk). */
	private static final String INVALID_SOURCE_LINK_MESSAGE = "A source link must be a valid https:// address.";

	private final ContentRepository contentRepository;
	private final ContentCategoryRepository categoryRepository;
	private final ContentCategoryAssignmentRepository assignmentRepository;
	private final ContentSourceRepository sourceRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final GameCatalogPort gameCatalog;
	private final ContentAuditRecorder audit;
	private final TransactionOperations transactions;
	private final CurrentUserPort currentUser;
	private final GameIdentityGuard identityGuard;
	private final Clock clock;

	public ContentMetadataService(ContentRepository contentRepository, ContentCategoryRepository categoryRepository,
			ContentCategoryAssignmentRepository assignmentRepository, ContentSourceRepository sourceRepository,
			ContentAccess contentAccess, ContentViewAssembler viewAssembler, GameCatalogPort gameCatalog,
			ContentAuditRecorder audit, TransactionOperations transactions, CurrentUserPort currentUser,
			GameIdentityGuard identityGuard, Clock clock) {
		this.audit = audit;
		this.transactions = transactions;
		this.contentRepository = contentRepository;
		this.categoryRepository = categoryRepository;
		this.assignmentRepository = assignmentRepository;
		this.sourceRepository = sourceRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.gameCatalog = gameCatalog;
		this.currentUser = currentUser;
		this.identityGuard = identityGuard;
		this.clock = clock;
	}

	/**
	 * İçeriğin kategorilerini tamamen değiştirir (boş liste hepsini kaldırır). Kampanya kategorisi bu uçtan atanamaz;
	 * kampanya içeriğinde ise kendiliğinden korunur.
	 *
	 * @throws InvalidContentRequestException kampanya kategorisi elle verilirse, sınır (en çok
	 *         {@link ContentCategoryAssignment#MAX_PER_CONTENT}) aşılırsa ya da bilinmeyen kod varsa (400)
	 */
	@Transactional
	public ContentResponse replaceCategories(UUID contentId, ReplaceCategoriesRequest request) {
		Content content = editableOwnedForUpdate(contentId);
		Set<String> codes = new LinkedHashSet<>(request.categories());
		// Kampanya kategorisi kampanya ucuna aittir: kampanya içeriğinde korunur, diğerlerinde elle atanamaz.
		if (content.isCampaign()) {
			codes.add(ContentCategory.CAMPAIGN_CODE);
		} else if (codes.contains(ContentCategory.CAMPAIGN_CODE)) {
			throw new InvalidContentRequestException("The CAMPAIGN category is assigned through the campaign endpoint.");
		}
		// Sınır, korunan kampanya kategorisi eklendikten sonra denetlenir; kategori sınıra dahildir.
		if (codes.size() > ContentCategoryAssignment.MAX_PER_CONTENT) {
			throw new InvalidContentRequestException(
					"At most " + ContentCategoryAssignment.MAX_PER_CONTENT + " categories are allowed.");
		}
		List<ContentCategory> categories = codes.isEmpty() ? List.of() : categoryRepository.findByCodeIn(codes);
		// Bulunan kategori sayısı istenenden azsa en az bir kod tanımsızdır.
		if (categories.size() != codes.size()) {
			throw new InvalidContentRequestException("One or more category codes are unknown.");
		}
		assignmentRepository.deleteByContentId(contentId);
		assignmentRepository.saveAll(categories.stream()
				.map(category -> ContentCategoryAssignment.of(contentId, category.getId())).toList());
		touch(content);
		audit.recordIfAudited(content, ContentAuditAction.CATEGORIES_REPLACE);
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Kaynak listesini tamamen değiştirir. Hem adı hem bağlantısı boş olan satır atlanır; sıra, gönderilen sırayı korur.
	 *
	 * @throws InvalidContentRequestException bağlantı geçerli bir https adresi değilse (400)
	 */
	@Transactional
	public ContentResponse replaceSources(UUID contentId, ReplaceSourcesRequest request) {
		Content content = editableOwnedForUpdate(contentId);
		List<ContentSource> sources = new ArrayList<>();
		for (SourceRequest source : request.sources()) {
			String title = source.title() == null || source.title().isBlank() ? null : source.title().strip();
			String url = source.url() == null || source.url().isBlank() ? null : requireSafeHttpsUrl(source.url());
			if (title != null || url != null) {
				sources.add(ContentSource.of(contentId, title, url, source.date(), sources.size()));
			}
		}
		sourceRepository.deleteByContentId(contentId);
		sourceRepository.saveAll(sources);
		touch(content);
		audit.recordIfAudited(content, ContentAuditAction.SOURCES_REPLACE);
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/** Haberin dayandığı kaynağın yayın tarihini yazar ya da temizler; yalnız gösterim içindir, yayın zamanını etkilemez. */
	@Transactional
	public ContentResponse replacePublicationDate(UUID contentId, PublicationDateRequest request) {
		Content content = editableOwnedForUpdate(contentId);
		content.setSourcePublicationDate(request.date());
		touch(content);
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Oyun game-service'te doğrulanır (transaction dışında); ardından bağlantı kısa bir yazmayla kaydedilir. Aynı oyuna
	 * yeniden bağlama etkisizdir ve katalog tekrar sorulmaz.
	 *
	 * @throws GameNotAvailableException oyun katalogda yok ya da yayında değilse (422)
	 * @throws com.ltz.content.domain.exception.GameIdentityException oyun kimliği operasyonu açıksa (409) ya da
	 *         koordinasyon doğrulanamazsa (503)
	 */
	public ContentResponse linkGame(UUID contentId, UUID gameId) {
		Content content = editableOwned(contentId);
		if (!gameId.equals(content.getGameId())) {
			if (!gameCatalog.isAvailable(gameId)) {
				throw new GameNotAvailableException();
			}
			content.linkGame(gameId, Instant.now(clock));
			transactions.executeWithoutResult(status -> {
				// GAME-26: açık kimlik operasyonu olan oyuna yeni ilişki yazılmaz. Denetim, yazımla aynı transaction'da yapılır
				// (bkz. GameIdentityGuard); böylece yeni ilişki, hazırlamanın referans sayımında ya görülür ya da engellenir.
				identityGuard.requireWritable(gameId);
				contentRepository.save(content);
				audit.recordIfAudited(content, ContentAuditAction.GAME_LINK);
			});
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Oyun bağlantısını kaldırır; bağlı oyun yoksa etkisizdir. İlişkiyi azalttığı için GAME-26 yazma engeline takılmaz.
	 */
	@Transactional
	public ContentResponse unlinkGame(UUID contentId) {
		Content content = editableOwnedForUpdate(contentId);
		if (content.unlinkGame(Instant.now(clock))) {
			contentRepository.save(content);
			audit.recordIfAudited(content, ContentAuditAction.GAME_UNLINK);
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/** Kilitsiz yükleme + düzenleme denetimi: dış servis çağrısı yapılacak (transaction dışı) akışlar için. */
	private Content editableOwned(UUID contentId) {
		return requireEditable(contentAccess.loadManageable(contentId, currentUser.requireUserId()));
	}

	/** Satır kilidiyle yükleme + düzenleme denetimi: tek transaction içinde yazan akışlar için. */
	private Content editableOwnedForUpdate(UUID contentId) {
		return requireEditable(contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId()));
	}

	/** Sahibin düzenleme hakkını ve içeriğin düzenlenebilir durumda olduğunu doğrular; içeriği döndürür. */
	private Content requireEditable(Content content) {
		ContentAccess.requireEditable(content, currentUser.hasAdminRole());
		return content;
	}

	/** İçeriğin değişiklik zamanını günceller; üst veri değişimi içeriği "düzenlenmiş" yapar. */
	private void touch(Content content) {
		content.touch(Instant.now(clock));
		contentRepository.save(content);
	}

	/**
	 * Kaynak bağlantısı yalnız {@code https://} olabilir, sunucu adı içermeli, kullanıcı bilgisi ({@code user:pass@}) ve
	 * boşluk taşımamalıdır. Adres yalnız saklanır ve gösterilir; sunucu ona hiçbir zaman istek atmaz.
	 */
	private static String requireSafeHttpsUrl(String raw) {
		String url = raw.strip();
		try {
			URI uri = new URI(url);
			boolean valid = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isBlank()
					&& uri.getUserInfo() == null && url.length() <= ContentSource.URL_MAX_LENGTH;
			if (!valid) {
				throw new InvalidContentRequestException(INVALID_SOURCE_LINK_MESSAGE);
			}
			return url;
		} catch (URISyntaxException exception) {
			// Boşluk gibi URI'de geçersiz karakterler ayrıştırmayı bozar; aynı hata, nedeni zincirde saklanarak döner.
			throw new InvalidContentRequestException(INVALID_SOURCE_LINK_MESSAGE, exception);
		}
	}
}
