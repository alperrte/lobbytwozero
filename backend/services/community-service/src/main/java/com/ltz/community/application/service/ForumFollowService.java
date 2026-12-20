package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.response.ForumFollowResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.ForumFollowRepository;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;

/**
 * Forum takibi. Takip arkadaşlıktan bağımsızdır ve yalnız Community'ye aittir. İki işlem de idempotenttir: tekrar
 * takip mükerrer satır üretmez ({@code on conflict do nothing}), takip yokken bırakmak hata değildir. Yalnız görünür
 * forum takip edilebilir; gizli forumun takibi bırakılabilir (moderatör dışındakilere gizli forum 404'tür). Gizlenen
 * forumun takip satırları korunur ve forum yeniden açılınca takip geri gelir.
 */
@Service
public class ForumFollowService {

	private final ForumRepository forumRepository;
	private final ForumFollowRepository followRepository;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ForumFollowService(ForumRepository forumRepository, ForumFollowRepository followRepository,
			CurrentUserPort currentUser, Clock clock) {
		this.forumRepository = forumRepository;
		this.followRepository = followRepository;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** Görünür bir forumu takip eder (idempotent). Forum yoksa ya da gizliyse 404. Yanıt güncel takipçi sayısını taşır. */
	@Transactional
	public ForumFollowResponse follow(UUID forumId) {
		UUID userId = currentUser.requireUserId();
		Forum forum = forumRepository.findById(forumId).filter(Forum::isVisible)
				.orElseThrow(ForumNotFoundException::new);
		followRepository.insertIfAbsent(forum.getId(), userId, Instant.now(clock));
		return new ForumFollowResponse(forum.getId(), true, followRepository.countByForumId(forum.getId()));
	}

	/**
	 * Takibi bırakır (idempotent). Forum yoksa 404; gizli forum yalnız moderatör rolündeki çağıran için bulunur,
	 * diğerlerine de 404 döner.
	 */
	@Transactional
	public ForumFollowResponse unfollow(UUID forumId) {
		UUID userId = currentUser.requireUserId();
		Forum forum = forumRepository.findById(forumId)
				.filter(found -> found.isVisible() || currentUser.hasModeratorRole())
				.orElseThrow(ForumNotFoundException::new);
		followRepository.deleteFollow(forum.getId(), userId);
		return new ForumFollowResponse(forum.getId(), false, followRepository.countByForumId(forum.getId()));
	}
}
