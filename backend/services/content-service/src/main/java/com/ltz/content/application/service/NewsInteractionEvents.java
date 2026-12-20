package com.ltz.content.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.content.application.port.DomainEventPublisher;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentComment;

/**
 * Haber etkileşimlerinin bildirim olayları (Community COM-18 ile aynı mantık). Olaylar çağıranın transaction'ında outbox'a
 * yazılır ve notification-service'e iletilir; bildirim metni ve gösterimi notification-service'tedir. Yük yalnız kimlik taşır
 * (yorum/haber metni ve görünen ad yok). Kişinin kendi haberine yaptığı etkileşim, aşağı oy ve silinmiş hesaba ait haber
 * için olay yazılmaz; alıcı yoksa olay yazılmaz.
 */
@Component
public class NewsInteractionEvents {

	public static final String EVENT_NEWS_UPVOTED = "NewsUpvoted";
	public static final String EVENT_NEWS_COMMENTED = "NewsCommented";
	static final String AGGREGATE_CONTENT = "CONTENT";
	static final String AGGREGATE_COMMENT = "COMMENT";
	private static final String CONTENT_ID = "contentId";
	private static final String ACTOR_ID = "actorId";

	private final DomainEventPublisher eventPublisher;

	public NewsInteractionEvents(DomainEventPublisher eventPublisher) {
		this.eventPublisher = eventPublisher;
	}

	/**
	 * Habere yukarı oy: alıcı haberin sahibidir. Kendi haberine oy ve silinmiş yazar için olay yok. Olay, oyu yazan
	 * transaction'ın outbox'ına yazılır; transaction geri alınırsa olay da yazılmamış olur.
	 */
	public void newsUpvoted(Content content, UUID actorId) {
		if (!notifiable(content.getAuthorId(), actorId)) {
			return;
		}
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put(CONTENT_ID, content.getId());
		payload.put(ACTOR_ID, actorId);
		payload.put("recipientId", content.getAuthorId());
		eventPublisher.publish(AGGREGATE_CONTENT, content.getId(), EVENT_NEWS_UPVOTED, payload);
	}

	/**
	 * Habere yorum ya da yanıt: alıcılar haberin sahibi ve (yanıtsa) üst yorumun yazarıdır; yorumu yazan ve tekrarlar
	 * çıkarılır. {@code parentAuthorId} alıcıya "yorumuna yanıt" gösterilmesi içindir.
	 *
	 * @param parent yanıtlanan yorum; kök yorumda null (görünür değilse alıcı sayılmaz)
	 */
	public void newsCommented(Content content, ContentComment comment, ContentComment parent) {
		UUID actorId = comment.getAuthorId();
		List<UUID> recipients = new ArrayList<>();
		addRecipient(recipients, content.getAuthorId(), actorId);
		// Silinmiş ya da kaldırılmış üst yorumun yazarı bilgilendirilmez: yorumu artık kimse göremez.
		if (parent != null && parent.isVisible()) {
			addRecipient(recipients, parent.getAuthorId(), actorId);
		}
		if (recipients.isEmpty()) {
			return;
		}
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("commentId", comment.getId());
		payload.put(CONTENT_ID, content.getId());
		payload.put("parentCommentId", comment.getParentId());
		payload.put("parentAuthorId", parent == null ? null : parent.getAuthorId());
		payload.put(ACTOR_ID, actorId);
		payload.put("recipientIds", recipients);
		payload.put("isReply", parent != null);
		eventPublisher.publish(AGGREGATE_COMMENT, comment.getId(), EVENT_NEWS_COMMENTED, payload);
	}

	/** Alıcı bildirim almaya uygunsa ve listede yoksa ekler (haber sahibi ile üst yorum yazarı aynı kişi olabilir). */
	private static void addRecipient(List<UUID> recipients, UUID candidate, UUID actorId) {
		if (notifiable(candidate, actorId) && !recipients.contains(candidate)) {
			recipients.add(candidate);
		}
	}

	/** Alıcı var, etkileşimi yapan kişi değil ve silinmiş (anonimleştirilmiş) hesap değil. */
	private static boolean notifiable(UUID recipient, UUID actorId) {
		return recipient != null && !recipient.equals(actorId) && !recipient.equals(AccountErasureService.ERASED_ACCOUNT);
	}
}
