package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.ContentFeedRequest;
import com.ltz.content.api.dto.response.CategoryResponse;
import com.ltz.content.api.dto.response.ContentCardResponse;
import com.ltz.content.api.dto.response.ContentPageResponse;
import com.ltz.content.application.mapper.ContentMapper;
import com.ltz.content.application.port.ContentFeedPort;
import com.ltz.content.application.port.ContentFeedPort.Card;
import com.ltz.content.application.port.ContentFeedPort.Cover;
import com.ltz.content.application.port.ContentFeedPort.Criteria;
import com.ltz.content.application.port.ContentFeedPort.Linked;
import com.ltz.content.application.port.ContentFeedPort.Position;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.ContentInteractionPort.Counts;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.VoteDirection;
import com.ltz.content.domain.exception.InvalidContentQueryException;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryRepository;

/**
 * Herkese açık okuma tarafı (CONT-01/02/03/11/12/13): yalnız yayımlanmış ve silinmemiş içerik listelenir; taslak, kaldırılmış
 * ve silinmiş içerik hiçbir koşulda akışta görünmez. Arama içerik metninde "içerir" biçimindedir (büyük/küçük harf duyarsız).
 */
@Service
public class ContentFeedService {

	static final int DEFAULT_LIMIT = 20;
	static final int MIN_SEARCH_LENGTH = 2;

	private final ContentFeedPort feed;
	private final ContentCategoryRepository categoryRepository;
	private final ContentMapper contentMapper;
	private final Clock clock;
	private final ContentInteractionPort interactions;
	private final CurrentUserPort currentUser;

	public ContentFeedService(ContentFeedPort feed, ContentCategoryRepository categoryRepository,
			ContentMapper contentMapper, Clock clock, ContentInteractionPort interactions, CurrentUserPort currentUser) {
		this.clock = clock;
		this.interactions = interactions;
		this.currentUser = currentUser;
		this.feed = feed;
		this.categoryRepository = categoryRepository;
		this.contentMapper = contentMapper;
	}

	/**
	 * Herkese açık akışın bir sayfasını döndürür (yayınlanma zamanına göre yeniden eskiye, keyset sayfalama). Misafir de
	 * çağırabilir; oturum varsa kartlara çağıranın oyu eklenir.
	 *
	 * @throws InvalidContentQueryException tarih aralığı ters ise, arama metni çok kısaysa ya da imleç bozuksa (400)
	 */
	@Transactional(readOnly = true)
	public ContentPageResponse list(ContentFeedRequest request) {
		int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
		if (request.from() != null && request.to() != null && !request.from().isBefore(request.to())) {
			throw new InvalidContentQueryException("The 'from' date must be before the 'to' date.");
		}
		Position after = request.cursor() == null ? null : PublishedCursor.decode(request.cursor());
		Instant now = Instant.now(clock);
		// Sorgu kriteri tek nesnede toplanır; limit + 1 istenir (aşağıdaki sayfa sonu denetimi için).
		Criteria criteria = new Criteria(searchPattern(request.q()), categoryCodes(request), request.gameId(), request.type(),
				request.featured(), request.from(), request.to(), request.locale() == null ? Content.DEFAULT_LOCALE
						: request.locale(), after, limit + 1, new Linked(request.eventId(), request.campaignStatus(), now),
				request.matchGameIds() == null ? List.of() : request.matchGameIds().stream().distinct().toList());

		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır (ayrı COUNT sorgusu yok).
		List<Card> rows = feed.find(criteria);
		boolean hasMore = rows.size() > limit;
		List<Card> cards = hasMore ? rows.subList(0, limit) : rows;

		// Kategori, kapak, sayaç ve oylar kart başına değil, sayfa için toplu okunur (N+1 sorgu olmaz).
		List<UUID> ids = cards.stream().map(Card::id).toList();
		Map<UUID, List<String>> categories = feed.categoryCodes(ids);
		Map<UUID, Cover> covers = feed.covers(ids);
		Map<UUID, Counts> counts = interactions.counts(ids);
		Map<UUID, VoteDirection> myVotes = currentUser.findUserId().map(userId -> interactions.votesOf(userId, ids))
				.orElse(Map.of());
		List<ContentCardResponse> items = cards.stream()
				.map(card -> contentMapper.toCard(card, categories.getOrDefault(card.id(), List.of()), covers.get(card.id()),
						now, ContentMapper.interaction(counts.get(card.id()), myVotes.get(card.id()))))
				.toList();
		// Sonraki sayfa imleci, bu sayfanın son kartından (fazla okunan satır hariç) üretilir.
		String nextCursor = null;
		if (hasMore) {
			Card last = cards.getLast();
			nextCursor = PublishedCursor.encode(last.publishedAt(), last.id());
		}
		return new ContentPageResponse(items, nextCursor);
	}

	/** Tek kategori ({@code category}) ve çoklu kategori ({@code categories}) birleşimi; tekrarlar elenir. */
	private static List<String> categoryCodes(ContentFeedRequest request) {
		List<String> codes = new ArrayList<>();
		if (request.category() != null && !request.category().isBlank()) {
			codes.add(request.category());
		}
		if (request.categories() != null) {
			codes.addAll(request.categories());
		}
		return codes.stream().distinct().toList();
	}

	/** Kategori listesini görüntüleme sırasına ({@code sort_order}) göre döndürür; herkese açıktır. */
	@Transactional(readOnly = true)
	public List<CategoryResponse> listCategories() {
		return categoryRepository.findAllByOrderBySortOrderAsc().stream().map(contentMapper::toResponse).toList();
	}

	/**
	 * Boşluklar kırpılır; boş metin "arama yok" sayılır, tek karakterlik arama reddedilir (gürültü ve taramayı sınırlar). LIKE
	 * özel karakterleri ({@code %}, {@code _}) ve kaçış karakteri ({@code !}) kaçırılır; metin kullanıcı girdisidir ve SQL'e
	 * yalnız bağlı parametre olarak girer. Büyük/küçük harf katlaması burada <b>yapılmaz</b>: sorgu hem sütunu hem deseni
	 * veritabanının {@code lower()} fonksiyonuyla katlar. Java'nın {@code toLowerCase} sonucu (ör. {@code İ} → {@code i} +
	 * birleştirici nokta) veritabanınınkinden ({@code İ} → {@code i}) farklı olduğundan, iki ayrı katlama Türkçe {@code İ}
	 * içeren aramaları kaçırırdı.
	 */
	public static String searchPattern(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String text = raw.strip();
		if (text.length() < MIN_SEARCH_LENGTH) {
			throw new InvalidContentQueryException("The search text must be at least " + MIN_SEARCH_LENGTH + " characters long.");
		}
		// Kaçış karakteri ('!') önce kaçırılmalıdır; sonradan eklenen kaçışların yeniden kaçırılması önlenir.
		String escaped = text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return "%" + escaped + "%";
	}
}
