package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.ManagedContentRequest;
import com.ltz.content.api.dto.response.ManagedContentCardResponse;
import com.ltz.content.api.dto.response.ManagedContentPageResponse;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.ContentFeedPort;
import com.ltz.content.application.port.ContentFeedPort.Cover;
import com.ltz.content.application.port.ContentFeedPort.ManagedCard;
import com.ltz.content.application.port.ContentFeedPort.ManagedCriteria;
import com.ltz.content.application.port.ContentFeedPort.Position;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.enums.ManagedScope;
import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.InvalidContentQueryException;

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

	public ManagedContentService(ContentFeedPort feed, ContentMapper contentMapper, CurrentUserPort currentUser,
			Clock clock) {
		this.feed = feed;
		this.contentMapper = contentMapper;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public ManagedContentPageResponse list(ManagedContentRequest request) {
		int limit = request.limit() == null ? ContentFeedService.DEFAULT_LIMIT : request.limit();
		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır.
		List<ManagedCard> rows = feed.findManaged(criteria(request, limit + 1));
		boolean hasMore = rows.size() > limit;
		List<ManagedCard> cards = hasMore ? rows.subList(0, limit) : rows;

		List<UUID> ids = cards.stream().map(managed -> managed.card().id()).toList();
		Map<UUID, List<String>> categories = feed.categoryCodes(ids);
		Map<UUID, Cover> covers = feed.covers(ids);
		Instant now = Instant.now(clock);
		List<ManagedContentCardResponse> items = cards.stream()
				.map(managed -> contentMapper.toManagedCard(managed,
						categories.getOrDefault(managed.card().id(), List.of()), covers.get(managed.card().id()), now))
				.toList();
		String nextCursor = null;
		if (hasMore) {
			ManagedCard last = cards.getLast();
			nextCursor = PublishedCursor.encodeCreated(last.createdAt(), last.card().id());
		}
		return new ManagedContentPageResponse(items, nextCursor);
	}

	/** Kapsam yetkisini uygular: {@code OWN} yalnız çağıranın içeriği, {@code OFFICIAL} yalnız yöneticiye duyurular. */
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

	private void requireOfficialScope(ContentType requestedType) {
		if (!currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		if (requestedType != null && requestedType != ContentType.ANNOUNCEMENT) {
			throw new InvalidContentQueryException("The official scope lists announcements only.");
		}
	}
}
