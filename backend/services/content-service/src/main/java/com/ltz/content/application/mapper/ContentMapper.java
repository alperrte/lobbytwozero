package com.ltz.content.application.mapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.content.api.dto.response.CampaignResponse;
import com.ltz.content.api.dto.response.CategoryResponse;
import com.ltz.content.api.dto.response.ContentCardResponse;
import com.ltz.content.api.dto.response.ContentImageResponse;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.api.dto.response.ContentSourceResponse;
import com.ltz.content.api.dto.response.InteractionResponse;
import com.ltz.content.api.dto.response.ManagedContentCardResponse;
import com.ltz.content.application.port.ContentFeedPort.Card;
import com.ltz.content.application.port.ContentFeedPort.Cover;
import com.ltz.content.application.port.ContentFeedPort.ManagedCard;
import com.ltz.content.application.port.ContentInteractionPort.Counts;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentCategory;
import com.ltz.content.domain.entity.ContentImage;
import com.ltz.content.domain.entity.ContentSource;
import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.CampaignStatus;
import com.ltz.content.domain.enums.VoteDirection;
import com.ltz.content.infrastructure.persistence.repository.ContentImageMeta;

/**
 * Entity ve port kayıtlarını API yanıtlarına çevirir. Yalnız dönüşüm yapar: yetki, görünürlük ve sorgu kararları servis
 * katmanındadır. Kampanya durumu okuma anında hesaplanır (saklanmaz); bu yüzden saat bu sınıfa enjekte edilir.
 */
@Component
public class ContentMapper {

	private static final String ENGLISH_LOCALE = "en";

	/** Gateway üzerinden görünen içerik yolunun öneki; görsel adresi {@code <önek><içerikId>/images/<görselId>} biçimindedir. */
	private static final String CONTENTS_URL_PREFIX = "/api/v1/content/contents/";

	private static final String IMAGES_URL_SEGMENT = "/images/";

	private final Clock clock;

	/** @param clock kampanya durumunun hesaplandığı anı veren saat (testte sabitlenebilir) */
	public ContentMapper(Clock clock) {
		this.clock = clock;
	}


	/**
	 * Detay yanıtı. Metin {@code translation} dilindedir (servis, istenen dil yoksa ilk dili seçer); görseller yalnız üst
	 * veriyle ({@link ContentImageMeta}) gelir, baytlar ayrı uçtan sunulur. Kampanya durumu şu anki saatle hesaplanır.
	 */
	public ContentResponse toResponse(Content content, ContentTranslation translation, List<ContentImageMeta> images,
			List<String> categories, List<ContentSource> sources, List<String> availableLocales,
			InteractionResponse interaction) {
		return new ContentResponse(
				content.getId(),
				content.getAuthorId(),
				content.getType(),
				content.getStatus(),
				translation.getId().locale(),
				translation.getTitle(),
				translation.getSummary(),
				translation.getBody(),
				images.stream().map(this::toResponse).toList(),
				content.getCreatedAt(),
				content.getUpdatedAt(),
				content.getGameId(),
				categories,
				sources.stream().map(source -> new ContentSourceResponse(source.getTitle(), source.getUrl(),
						source.getSourceDate())).toList(),
				content.isFeatured(),
				content.getPublishedAt(),
				availableLocales,
				content.getRemovedAt(),
				content.getRemovedReason(),
				content.getEventId(),
				campaign(content.getCampaignStartsAt(), content.getCampaignEndsAt(), Instant.now(clock)),
				interaction,
				content.getSourcePublicationDate());
	}

	/** Sayaçlar ve çağıranın oyu; içerik sayaç haritasında yoksa ({@code counts} null) sıfır sayaç döner. */
	public static InteractionResponse interaction(Counts counts, VoteDirection myVote) {
		Counts value = counts == null ? Counts.NONE : counts;
		return new InteractionResponse(value.upvotes(), value.downvotes(), value.score(), value.comments(), myVote);
	}


	/** {@code now}, akış filtresiyle aynı andır: kampanya durumu filtreyle çelişmez. {@code cover} yoksa null'dır. */
	public ContentCardResponse toCard(Card card, List<String> categories, Cover cover, Instant now,
			InteractionResponse interaction) {
		return new ContentCardResponse(
				card.id(),
				card.authorId(),
				card.type(),
				card.locale(),
				card.title(),
				card.summary(),
				card.gameId(),
				categories,
				cover == null ? null : imageUrl(card.id(), cover.imageId()),
				card.featured(),
				card.publishedAt(),
				card.eventId(),
				campaign(card.campaignStartsAt(), card.campaignEndsAt(), now),
				altText(cover, card.locale()),
				interaction);
	}


	/**
	 * Yönetim listesi kartı: akış kartına ek olarak durum, zamanlar ve kaldırma bilgisi taşır. {@code cover} yoksa kapak
	 * alanları null'dır; {@code now} kampanya durumunu hesaplar.
	 */
	public ManagedContentCardResponse toManagedCard(ManagedCard managed, List<String> categories, Cover cover,
			Instant now, InteractionResponse interaction) {
		Card card = managed.card();
		return new ManagedContentCardResponse(card.id(), card.authorId(), card.type(), managed.status(), card.locale(),
				card.title(), card.summary(), card.gameId(), card.eventId(),
				campaign(card.campaignStartsAt(), card.campaignEndsAt(), now), categories,
				cover == null ? null : imageUrl(card.id(), cover.imageId()), altText(cover, card.locale()), card.featured(),
				managed.createdAt(), managed.updatedAt(), card.publishedAt(), managed.removedAt(), managed.removalReason(),
				interaction);
	}

	/** Bitiş anı yoksa içerik kampanya değildir (null); varsa durum {@code now} anına göre hesaplanır. */
	private static CampaignResponse campaign(Instant startsAt, Instant endsAt, Instant now) {
		return endsAt == null ? null : new CampaignResponse(startsAt, endsAt, CampaignStatus.of(startsAt, endsAt, now));
	}

	/** Gösterilen dildeki alternatif metin; o dilde yoksa diğer dildeki, ikisi de yoksa null. */
	private static String altText(Cover cover, String locale) {
		if (cover == null) {
			return null;
		}
		boolean english = ENGLISH_LOCALE.equals(locale);
		String preferred = english ? cover.altEn() : cover.altTr();
		String fallback = english ? cover.altTr() : cover.altEn();
		return preferred != null ? preferred : fallback;
	}

	/** Kategori listesi öğesi. */
	public CategoryResponse toResponse(ContentCategory category) {
		return new CategoryResponse(category.getCode(), category.getKind(), category.getNameTr(), category.getNameEn());
	}

	/** Yeni yüklenen görselin yanıtı (entity'den; baytlar yanıta konmaz, yalnız {@code contentUrl} döner). */
	public ContentImageResponse toResponse(ContentImage image) {
		return new ContentImageResponse(
				image.getId(),
				image.getContentId(),
				image.getMimeType(),
				image.getSizeBytes(),
				image.getWidth(),
				image.getHeight(),
				image.getSortOrder(),
				imageUrl(image.getContentId(), image.getId()),
				image.getCreatedAt(),
				image.getAltTr(),
				image.getAltEn());
	}

	/** Detay yanıtındaki görsel öğesi; baytları yüklemeyen {@link ContentImageMeta} projeksiyonundan kurulur. */
	private ContentImageResponse toResponse(ContentImageMeta image) {
		return new ContentImageResponse(
				image.getId(),
				image.getContentId(),
				image.getMimeType(),
				image.getSizeBytes(),
				image.getWidth(),
				image.getHeight(),
				image.getSortOrder(),
				imageUrl(image.getContentId(), image.getId()),
				image.getCreatedAt(),
				image.getAltTr(),
				image.getAltEn());
	}

	/** Görsel baytlarının adresi (gateway biçimi); yayımlanmış içeriğin görseli herkese açıktır. */
	private static String imageUrl(UUID contentId, UUID imageId) {
		return CONTENTS_URL_PREFIX + contentId + IMAGES_URL_SEGMENT + imageId;
	}
}
