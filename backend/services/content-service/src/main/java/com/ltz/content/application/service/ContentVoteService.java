package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.response.VoteStateResponse;
import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.ContentInteractionPort.Counts;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.VoteDirection;

/**
 * Habere yukarı/aşağı oy (Topluluk oylamasıyla aynı kurallar). Kişi başına içerik başına tek oy: aynı oyun tekrarı değişiklik
 * yapmaz, karşı oy önceki oyu değiştirir, kaldırma oyu geri alır. Yalnız yayımlanmış içerik oylanır. Yukarı oy bildirimi kişinin
 * o habere ilk yukarı oyunda bir kez üretilir (geri alıp yeniden vermek, ya da tekrarlanan istek ikinci bildirim üretmez); aşağı
 * oy ve kendi haberine oy bildirim üretmez.
 */
@Service
public class ContentVoteService {

	private final ContentInteractionGuard guard;
	private final ContentInteractionPort interactions;
	private final NewsInteractionEvents events;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentVoteService(ContentInteractionGuard guard, ContentInteractionPort interactions, NewsInteractionEvents events,
			CurrentUserPort currentUser, Clock clock) {
		this.guard = guard;
		this.interactions = interactions;
		this.events = events;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Oyu yazar ya da değiştirir ve güncel oy durumunu döndürür. Oy, sayaç güncellemesi ve (varsa) bildirim olayı tek
	 * transaction'dadır; içerik satırı kilitli olduğundan eşzamanlı oylar sayaçları bozmaz. Oturum yoksa 401, içerik yoksa ya
	 * da çağıran için görünmezse 404, içerik yayımlanmamışsa 409 döner.
	 */
	@Transactional
	public VoteStateResponse vote(UUID contentId, VoteDirection direction) {
		UUID userId = currentUser.requireUserId();
		// Kilit, oy yazımı ve sayaç güncellemesinden önce alınır; aynı içeriğe eşzamanlı oylar sıraya girer.
		Content content = guard.lockPublished(contentId, userId);
		Instant now = Instant.now(clock);
		Optional<VoteDirection> previous = interactions.putVote(contentId, userId, direction, now);
		// Bildirim yalnız yeni bir yukarı oyda, başkasının haberinde ve kişinin o habere ilk yukarı oyunda üretilir;
		// markUpvoteNotified en sonda çağrılır ki yalnız bildirimi gerçekten üretecek istek kaydı yazsın.
		if (direction == VoteDirection.UP && previous.orElse(null) != VoteDirection.UP
				&& !content.isOwnedBy(userId) && interactions.markUpvoteNotified(contentId, userId, now)) {
			events.newsUpvoted(content, userId);
		}
		return state(contentId, direction);
	}

	/**
	 * Kişinin oyunu geri alır (oyu yoksa etkisizdir) ve güncel durumu döndürür. Geri alınan yukarı oy için daha önce üretilmiş
	 * bildirim kaydı silinmez; aynı kişi yeniden yukarı oy verirse ikinci bildirim üretilmez.
	 */
	@Transactional
	public VoteStateResponse removeVote(UUID contentId) {
		UUID userId = currentUser.requireUserId();
		guard.lockPublished(contentId, userId);
		interactions.removeVote(contentId, userId);
		return state(contentId, null);
	}

	/** Sayaçları yeniden okuyup yanıtı kurar; {@code myVote} çağıranın yazma sonrası oyudur (kaldırmada null). */
	private VoteStateResponse state(UUID contentId, VoteDirection myVote) {
		Counts counts = interactions.counts(contentId);
		return new VoteStateResponse(contentId, myVote, counts.upvotes(), counts.downvotes(), counts.score());
	}
}
