package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.response.LikeStateResponse;
import com.ltz.community.api.dto.response.VoteStateResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.PostLikeRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * Gönderi oyları (COM-06; beğeni = yukarı oy, V184 ile aşağı oy). Bir kullanıcının bir gönderide en çok bir oyu vardır
 * (PK). İşlemler idempotenttir: aynı oyu tekrar vermek kayıt, sayaç ve bildirim üretmez; olmayan oyu kaldırmak sayacı
 * düşürmez. Yön değiştirme tek koşullu UPDATE'tir ({@code vote <> :yeni}); eşzamanlı istekler sayaçları iki kez
 * değiştiremez. Sayaçlar yalnız satır gerçekten eklendiğinde/çevrildiğinde/silindiğinde ve aynı transaction içinde
 * atomik güncellenir; bildirim olayı da aynı transaction'da outbox'a yazılır (geri alınan işlem bildirim üretmez).
 */
@Service
public class PostLikeService {

	private final PostRepository postRepository;
	private final PostLikeRepository postLikeRepository;
	private final PostAccess postAccess;
	private final InteractionEvents interactionEvents;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public PostLikeService(PostRepository postRepository, PostLikeRepository postLikeRepository, PostAccess postAccess,
			InteractionEvents interactionEvents, CurrentUserPort currentUser, Clock clock) {
		this.postRepository = postRepository;
		this.postLikeRepository = postLikeRepository;
		this.postAccess = postAccess;
		this.interactionEvents = interactionEvents;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Eski beğeni ucu: yukarı oy verir (aşağı oy varsa yukarıya çevrilir). Yalnız herkese açık (VISIBLE) gönderi
	 * beğenilebilir; diğer durumlar 404'tür (gizli içerik sızdırılmaz).
	 */
	@Transactional
	public LikeStateResponse like(UUID postId) {
		UUID userId = currentUser.requireUserId();
		applyVote(postId, userId, PostVote.UP);
		return new LikeStateResponse(postId, true, upvoteCount(postId));
	}

	/** Eski beğeni geri alma ucu: yalnız yukarı oyu kaldırır; aşağı oy bu uçla değişmez. */
	@Transactional
	public LikeStateResponse unlike(UUID postId) {
		UUID userId = currentUser.requireUserId();
		postAccess.loadViewable(postId, userId);
		if (postLikeRepository.deleteVote(postId, userId, PostVote.UP) == 1) {
			postRepository.decrementLikeCount(postId);
		}
		return new LikeStateResponse(postId, false, upvoteCount(postId));
	}

	/** Oy verir ya da yönünü değiştirir. Yalnız VISIBLE gönderiye oy verilir; diğer durumlar 404'tür. */
	@Transactional
	public VoteStateResponse vote(UUID postId, PostVote vote) {
		UUID userId = currentUser.requireUserId();
		applyVote(postId, userId, vote);
		return state(postId, vote);
	}

	/** Çağıranın oyunu (yönü ne olursa olsun) kaldırır; oy yoksa hiçbir şey değişmez. */
	@Transactional
	public VoteStateResponse removeVote(UUID postId) {
		UUID userId = currentUser.requireUserId();
		postAccess.loadViewable(postId, userId);
		if (postLikeRepository.deleteVote(postId, userId, PostVote.UP) == 1) {
			postRepository.decrementLikeCount(postId);
		} else if (postLikeRepository.deleteVote(postId, userId, PostVote.DOWN) == 1) {
			postRepository.decrementDownvoteCount(postId);
		}
		return state(postId, null);
	}

	/**
	 * Oyu uygular: gönderi etkileşime açık değilse 404; oy yoksa eklenir, ters yönde varsa çevrilir (ters sayaç düşer),
	 * aynı yönde varsa hiçbir şey değişmez. Sayaç ve bildirim olayı yalnız gerçek değişimde üretilir.
	 */
	private void applyVote(UUID postId, UUID userId, PostVote vote) {
		Post post = postAccess.loadInteractable(postId, userId);
		boolean inserted = postLikeRepository.insertVoteIfAbsent(postId, userId, Instant.now(clock), vote.name()) == 1;
		boolean changed = !inserted && postLikeRepository.changeVote(postId, userId, vote) == 1;
		if (changed) {
			decrement(postId, opposite(vote));
		}
		// Artırma koşulu VISIBLE'dır; gönderi bu arada gizlendi/silindiyse 0 satır etkilenir ve işlem geri alınır.
		if ((inserted || changed) && increment(postId, vote) == 0) {
			throw new PostNotFoundException();
		}
		// Bildirim yalnız oy gerçekten eklendiğinde ya da yön değiştiğinde üretilir (aynı oyu tekrarlamak üretmez).
		if (inserted || changed) {
			if (vote == PostVote.UP) {
				interactionEvents.postLiked(post, userId);
			} else {
				interactionEvents.postDownvoted(post, userId);
			}
		}
	}

	/** Yöne uygun sayacı atomik artırır; etkilenen satır sayısını (VISIBLE değilse 0) döndürür. */
	private int increment(UUID postId, PostVote vote) {
		return vote == PostVote.UP ? postRepository.incrementLikeCount(postId)
				: postRepository.incrementDownvoteCount(postId);
	}

	/** Yöne uygun sayacı atomik düşürür. */
	private void decrement(UUID postId, PostVote vote) {
		if (vote == PostVote.UP) {
			postRepository.decrementLikeCount(postId);
		} else {
			postRepository.decrementDownvoteCount(postId);
		}
	}

	/** Ters yön: yön çevrilirken önceki yönün sayacı düşürülür. */
	private static PostVote opposite(PostVote vote) {
		return vote == PostVote.UP ? PostVote.DOWN : PostVote.UP;
	}

	/** Güncel yukarı oy sayısını okur; gönderi yoksa 404. */
	private int upvoteCount(UUID postId) {
		return postRepository.findLikeCountById(postId).orElseThrow(PostNotFoundException::new);
	}

	/** Çağıranın oyunu ({@code myVote}, oy yoksa null) ve güncel yukarı/aşağı oy sayılarını yanıta çevirir. */
	private VoteStateResponse state(UUID postId, PostVote myVote) {
		PostRepository.VoteCounts counts = postRepository.findVoteCountsById(postId)
				.orElseThrow(PostNotFoundException::new);
		return new VoteStateResponse(postId, myVote, counts.getUpvoteCount(), counts.getDownvoteCount());
	}
}
