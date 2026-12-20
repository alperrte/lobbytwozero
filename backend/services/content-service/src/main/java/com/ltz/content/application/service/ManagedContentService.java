package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.ManagedContentRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.api.dto.response.ManagedContentCardResponse;
import com.ltz.content.api.dto.response.ManagedContentPageResponse;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.ContentFeedPort;
import com.ltz.content.application.port.ContentFeedPort.Cover;
import com.ltz.content.application.port.ContentFeedPort.ManagedCard;
import com.ltz.content.application.port.ContentFeedPort.ManagedCriteria;
import com.ltz.content.application.port.ContentFeedPort.Position;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.ContentInteractionPort.Counts;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.enums.ManagedScope;
import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.InvalidContentQueryException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * Yönetim listesi (CONT-08): kullanıcının silinmemiş kendi içerikleri (taslak, yayımlanmış, moderatörce kaldırılmış) ya da,
 * yalnız {@code ADMIN} için, bütün resmî duyurular. Yazar her zaman doğrulanmış token'dan gelir; istekle başka yazar
 * seçilemez.
 */
@Service
public class ManagedContentService {

	private final ContentFeedPort feed;
	private final ContentMapper contentMapper;
	private final CurrentUserPort currentUser;
	private final Clock clock;
	private final ContentInteractionPort interactions;
	private final ContentRepository contentRepository;
	private final ContentViewAssembler viewAssembler;

	public ManagedContentService(ContentFeedPort feed, ContentMapper contentMapper, CurrentUserPort currentUser,
			Clock clock, ContentInteractionPort interactions, ContentRepository contentRepository,
			ContentViewAssembler viewAssembler) {
		this.interactions = interactions;
		this.contentRepository = contentRepository;
		this.viewAssembler = viewAssembler;
		this.feed = feed;
		this.contentMapper = contentMapper;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Yönetim listesinin bir sayfasını döndürür (en yeni oluşturulan önce, keyset sayfalama). Kapsam yetkisi
	 * {@link #criteria} içinde uygulanır.
	 *
	 * @throws AdministratorRequiredException resmî kapsamı yönetici olmayan isterse (403)
	 * @throws InvalidContentQueryException resmî kapsamda duyuru dışı tür istenirse ya da imleç bozuksa (400)
	 */
	@Transactional(readOnly = true)
	public ManagedContentPageResponse list(ManagedContentRequest request) {
		int limit = request.limit() == null ? ContentFeedService.DEFAULT_LIMIT : request.limit();
		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır.
		List<ManagedCard> rows = feed.findManaged(criteria(request, limit + 1));
		boolean hasMore = rows.size() > limit;
		List<ManagedCard> cards = hasMore ? rows.subList(0, limit) : rows;

		// Sayfadaki bütün kartlar için kategori, kapak ve sayaçlar kart başına değil, toplu (tek sorgu) okunur.
		List<UUID> ids = cards.stream().map(managed -> managed.card().id()).toList();
		Map<UUID, List<String>> categories = feed.categoryCodes(ids);
		Map<UUID, Cover> covers = feed.covers(ids);
		Map<UUID, Counts> counts = interactions.counts(ids);
		Instant now = Instant.now(clock);
		// Yönetim listesinde çağıranın kendi oyu gösterilmez (null).
		List<ManagedContentCardResponse> items = cards.stream()
				.map(managed -> contentMapper.toManagedCard(managed,
						categories.getOrDefault(managed.card().id(), List.of()), covers.get(managed.card().id()), now,
						ContentMapper.interaction(counts.get(managed.card().id()), null)))
				.toList();
		// Sonraki sayfa imleci, bu sayfanın son kartından (fazla okunan satır hariç) üretilir.
		String nextCursor = null;
		if (hasMore) {
			ManagedCard last = cards.getLast();
			nextCursor = PublishedCursor.encodeCreated(last.createdAt(), last.card().id());
		}
		return new ManagedContentPageResponse(items, nextCursor);
	}

	/**
	 * Çağıranın verilen türdeki en son kaydedilmiş taslağı (Haber Paylaş ekranı açılınca geri yüklenir); yoksa boş. Yalnız
	 * kendi taslağı döner: yazar her zaman doğrulanmış token'dan gelir. Resmî duyuru taslağı yalnız yöneticiye döner.
	 *
	 * @throws AdministratorRequiredException duyuru taslağını yönetici olmayan isterse (403)
	 */
	@Transactional(readOnly = true)
	public Optional<ContentResponse> latestDraft(ContentType type) {
		UUID userId = currentUser.requireUserId();
		if (type == ContentType.ANNOUNCEMENT && !currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		return contentRepository
				.findFirstByAuthorIdAndTypeAndStatusAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(userId, type,
						ContentStatus.DRAFT)
				.map(content -> viewAssembler.assemble(content, content.getDefaultLocale()));
	}

	/**
	 * Kapsam yetkisini uygular: {@code OWN} yalnız çağıranın içeriği, {@code OFFICIAL} yalnız yöneticiye duyurular. Yazar
	 * filtresi isteğe değil, doğrulanmış kimliğe bağlanır; resmî kapsamda yazar filtresi kalkar ve tür duyuruya sabitlenir.
	 */
	private ManagedCriteria criteria(ManagedContentRequest request, int fetchSize) {
		UUID userId = currentUser.requireUserId();
		UUID authorFilter = userId;
		ContentType type = request.type();
		if (request.scope() == ManagedScope.OFFICIAL) {
			requireOfficialScope(type);
			authorFilter = null;
			type = ContentType.ANNOUNCEMENT;
		}
		Position after = request.cursor() == null ? null : PublishedCursor.decodeCreated(request.cursor());
		String locale = request.locale() == null ? Content.DEFAULT_LOCALE : request.locale();
		return new ManagedCriteria(authorFilter, type, request.status(), locale, after, fetchSize);
	}

	/** Resmî kapsam yalnız yöneticiye açıktır ve yalnız duyuruları listeler; başka tür istenmesi tutarsız istektir. */
	private void requireOfficialScope(ContentType requestedType) {
		if (!currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		if (requestedType != null && requestedType != ContentType.ANNOUNCEMENT) {
			throw new InvalidContentQueryException("The official scope lists announcements only.");
		}
	}
}
