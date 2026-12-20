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

@Component
public class ContentMapper {

	private final Clock clock;

	public ContentMapper(Clock clock) {
		this.clock = clock;
	}

	public ContentResponse toResponse(Content content, ContentTranslation translation, List<ContentImageMeta> images,
			List<String> categories, List<ContentSource> sources, List<String> availableLocales) {
		return toResponse(content, translation, images, categories, sources, availableLocales, InteractionResponse.NONE);
	}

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

	/** Sayaçlar ve çağıranın oyu; içerik sayaç haritasında yoksa sıfır. */
	public static InteractionResponse interaction(Counts counts, VoteDirection myVote) {
		Counts value = counts == null ? Counts.NONE : counts;
		return new InteractionResponse(value.upvotes(), value.downvotes(), value.score(), value.comments(), myVote);
	}

	/** Etkileşim özeti olmadan (sayaçlar sıfır). */
	public ContentCardResponse toCard(Card card, List<String> categories, Cover cover, Instant now) {
		return toCard(card, categories, cover, now, InteractionResponse.NONE);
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

	public ManagedContentCardResponse toManagedCard(ManagedCard managed, List<String> categories, Cover cover,
			Instant now) {
		return toManagedCard(managed, categories, cover, now, InteractionResponse.NONE);
	}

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

	private static CampaignResponse campaign(Instant startsAt, Instant endsAt, Instant now) {
		return endsAt == null ? null : new CampaignResponse(startsAt, endsAt, CampaignStatus.of(startsAt, endsAt, now));
	}

	/** Gösterilen dildeki alternatif metin; o dilde yoksa diğer dildeki, ikisi de yoksa null. */
	private static String altText(Cover cover, String locale) {
		if (cover == null) {
			return null;
		}
		boolean english = "en".equals(locale);
		String preferred = english ? cover.altEn() : cover.altTr();
		String fallback = english ? cover.altTr() : cover.altEn();
		return preferred != null ? preferred : fallback;
	}

	public CategoryResponse toResponse(ContentCategory category) {
		return new CategoryResponse(category.getCode(), category.getKind(), category.getNameTr(), category.getNameEn());
	}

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
		return "/api/v1/content/contents/" + contentId + "/images/" + imageId;
	}
}
