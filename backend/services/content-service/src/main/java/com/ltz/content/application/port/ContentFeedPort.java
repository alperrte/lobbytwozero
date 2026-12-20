package com.ltz.content.application.port;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ltz.content.domain.enums.CampaignStatus;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

/**
 * Herkese açık içerik akışı (CONT-01/12/13): yalnız yayımlanmış ve silinmemiş içerik listelenir. Sıralama yayınlanma zamanına
 * göre yeniden eskiye, eşitlikte {@code id} azalan; sayfalama keyset imleciyle yapılır (COUNT yok).
 */
public interface ContentFeedPort {

	/**
	 * Sorgu kriteri. {@code searchPattern} hazır LIKE desenidir (küçük harf, kaçışlı); {@code locale} gösterilecek dildir
	 * (çeviri yoksa içeriğin ilk dili kullanılır). {@code from} dahil, {@code to} hariç yayınlanma zamanıdır.
	 * {@code categoryCodes} boş değilse içerik bu kategorilerden herhangi birine sahip olmalıdır; {@code matchGameIds}
	 * yalnız arama varken kullanılır ve aramayı "metin içerir YA DA bu oyunlardan birine bağlı" yapar.
	 */
	record Criteria(String searchPattern, List<String> categoryCodes, UUID gameId, ContentType type, Boolean featured,
			Instant from, Instant to, String locale, Position after, int limit, Linked linked, List<UUID> matchGameIds) {

		public Criteria {
			categoryCodes = categoryCodes == null ? List.of() : List.copyOf(categoryCodes);
			matchGameIds = matchGameIds == null ? List.of() : List.copyOf(matchGameIds);
		}

		/**
		 * Tek kategori kodlu ve {@code matchGameIds} içermeyen kısa kurucu. Üretim kodu ({@code ContentFeedService}) tam kurucuyu
		 * çağırır; bu biçim yalnız testlerde ve eski çağıranlarda sorgu kurmayı kolaylaştırır.
		 */
		public Criteria(String searchPattern, String categoryCode, UUID gameId, ContentType type, Boolean featured,
				Instant from, Instant to, String locale, Position after, int limit, Linked linked) {
			this(searchPattern, categoryCode == null ? List.of() : List.of(categoryCode), gameId, type, featured, from, to,
					locale, after, limit, linked, List.of());
		}
	}

	/** Etkinlik ve kampanya filtreleri; {@code now} kampanya durumunun hesaplandığı andır. {@link #none()} filtresizdir. */
	record Linked(UUID eventId, CampaignStatus campaignStatus, Instant now) {

		/** Etkinlik ya da kampanya filtresi olmayan sorgu. */
		public static Linked none() {
			return new Linked(null, null, null);
		}
	}

	/**
	 * Yönetim listesi kriteri (silinmemiş içerik, her durumda): {@code authorId} doluysa yalnız o yazarın içeriği;
	 * null ise yazar filtresi yoktur (yalnız {@code type} ile birlikte kullanılır). Sıra oluşturulma zamanına göredir.
	 */
	record ManagedCriteria(UUID authorId, ContentType type, ContentStatus status, String locale, Position after,
			int limit) {
	}

	/** Yönetim listesi kartı: akış kartına ek olarak durum ve zamanlar. Taslakta {@code card.publishedAt} null'dır. */
	record ManagedCard(Card card, ContentStatus status, Instant createdAt, Instant updatedAt, Instant removedAt,
			String removalReason) {
	}

	/** Kapak görseli ve alternatif metinleri. */
	record Cover(UUID imageId, String altTr, String altEn) {
	}

	/** Keyset imleci: bu konumdan daha eski kayıtlar getirilir. */
	record Position(Instant publishedAt, UUID id) {
	}

	/** Liste kartı; gösterilen dildeki başlık ve özet ({@code locale} gerçekten sunulan dildir). */
	record Card(UUID id, UUID authorId, ContentType type, String locale, String title, String summary, UUID gameId,
			boolean featured, Instant publishedAt, UUID eventId, Instant campaignStartsAt, Instant campaignEndsAt) {
	}

	/** En çok {@code limit} kart döndürür; çağıran sonraki sayfa var mı diye {@code limit + 1} ister. */
	List<Card> find(Criteria criteria);

	/** Verilen içeriklerin kategori kodları (içerik kimliğine göre, kategori sırasında). */
	Map<UUID, List<String>> categoryCodes(Collection<UUID> contentIds);

	/** Verilen içeriklerin ilk (en küçük sıra numaralı) görseli; görseli olmayan içerik haritada yoktur. */
	Map<UUID, Cover> covers(Collection<UUID> contentIds);

	/** En çok {@code limit} yönetim kartı döndürür (en yeni oluşturulan önce). */
	List<ManagedCard> findManaged(ManagedCriteria criteria);
}
