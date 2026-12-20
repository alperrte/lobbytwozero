package com.ltz.community.application.mapper;

import org.springframework.stereotype.Component;

import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.domain.entity.Forum;

/** Forum varlığını yanıta çevirir; takipçi sayısı ve çağıranın takip durumu dışarıdan verilir. */
@Component
public class ForumMapper {

	/** Takip bilgileri çağıran tarafından toplu hesaplanır (bkz. {@code ForumViewAssembler}). */
	public ForumResponse toResponse(Forum forum, long followerCount, boolean followedByMe) {
		return new ForumResponse(
				forum.getId(),
				forum.getGameId(),
				forum.getSlug(),
				forum.getTitle(),
				forum.getDescription(),
				forum.getStatus(),
				forum.getCreatedAt(),
				forum.getUpdatedAt(),
				followerCount,
				followedByMe);
	}
}
