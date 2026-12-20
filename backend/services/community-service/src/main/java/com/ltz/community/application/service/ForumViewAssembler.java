package com.ltz.community.application.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.mapper.ForumMapper;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.infrastructure.persistence.repository.ForumFollowRepository;

/**
 * Forum listesini görünüme çevirir. Sayfadaki tüm forumların takipçi sayıları ve çağıranın takipleri iki toplu sorguyla
 * okunur (forum başına ayrı sorgu yok); misafirde takip sorgusu hiç yapılmaz.
 */
@Component
public class ForumViewAssembler {

	private final ForumFollowRepository followRepository;
	private final ForumMapper forumMapper;

	public ForumViewAssembler(ForumFollowRepository followRepository, ForumMapper forumMapper) {
		this.followRepository = followRepository;
		this.forumMapper = forumMapper;
	}

	/** {@code viewerId} misafir için null'dır; bu durumda {@code followedByMe} her zaman false'tur. */
	public List<ForumResponse> assemble(List<Forum> forums, UUID viewerId) {
		if (forums.isEmpty()) {
			return List.of();
		}
		List<UUID> forumIds = forums.stream().map(Forum::getId).toList();
		Map<UUID, Long> followers = followRepository.countFollowers(forumIds).stream()
				.collect(Collectors.toMap(ForumFollowRepository.FollowerCount::getForumId,
						ForumFollowRepository.FollowerCount::getFollowers));
		Set<UUID> followed = viewerId == null ? Set.of()
				: Set.copyOf(followRepository.findFollowedAmong(viewerId, forumIds));
		return forums.stream()
				.map(forum -> forumMapper.toResponse(forum, followers.getOrDefault(forum.getId(), 0L),
						followed.contains(forum.getId())))
				.toList();
	}

	/** Tek forum için {@link #assemble(List, UUID)} kısayolu. */
	public ForumResponse assemble(Forum forum, UUID viewerId) {
		return assemble(List.of(forum), viewerId).getFirst();
	}
}
