package com.ltz.community.application.mapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.community.api.dto.response.PostImageResponse;
import com.ltz.community.api.dto.response.PostResponse;
import com.ltz.community.api.dto.response.ForumSummaryResponse;
import com.ltz.community.api.dto.response.PostViewResponse;
import com.ltz.community.api.dto.response.RepostSourceResponse;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.entity.PostImage;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.infrastructure.persistence.repository.PostImageMeta;

@Component
public class PostMapper {

	public PostResponse toResponse(Post post) {
		return new PostResponse(
				post.getId(),
				post.getAuthorId(),
				post.getGameId(),
				post.getForumId(),
				post.getCategory(),
				post.getBody(),
				post.getStatus(),
				post.getCreatedAt(),
				post.getUpdatedAt(),
				post.getContentType(),
				post.getTitle());
	}

	public PostImageResponse toResponse(PostImage image) {
		return new PostImageResponse(
				image.getId(),
				image.getPostId(),
				image.getMimeType(),
				image.getSizeBytes(),
				image.getWidth(),
				image.getHeight(),
				image.getSortOrder(),
				imageUrl(image.getPostId(), image.getId()),
				image.getCreatedAt());
	}

	/** {@code lastActivityAt} yalnız forum konusunda verilir (bkz. {@link PostViewResponse}); diğer gönderilerde null. */
	public PostViewResponse toView(Post post, List<PostImageMeta> images, PostVote myVote,
			RepostSourceResponse repostOf, Instant lastActivityAt, ForumSummaryResponse forum) {
		return new PostViewResponse(
				post.getId(),
				post.getAuthorId(),
				post.getGameId(),
				post.getForumId(),
				post.getCategory(),
				post.getBody(),
				post.getStatus(),
				post.getCreatedAt(),
				post.getUpdatedAt(),
				post.getLikeCount(),
				post.getCommentCount(),
				myVote == PostVote.UP,
				images.stream().map(this::toResponse).toList(),
				repostOf,
				post.getContentType(),
				post.getTitle(),
				post.getDownvoteCount(),
				myVote,
				lastActivityAt,
				forum);
	}

	/** Orijinal gönderi erişilebilirse sahibi ve içeriğiyle, değilse içeriksiz iskelet olarak. */
	public RepostSourceResponse toSource(Post original, List<PostImageMeta> images) {
        boolean spoiler = original.getContentType() == com.ltz.community.domain.enums.GameContentType.EASTER_EGGS;
		return new RepostSourceResponse(
				original.getId(),
				true,
				original.getAuthorId(),
				original.getGameId(),
				original.getCategory(),
                spoiler ? null : original.getBody(),
                original.getCreatedAt(),
                spoiler ? List.of() : images.stream().map(this::toResponse).toList(),
                spoiler);
	}

	public PostImageResponse toResponse(PostImageMeta image) {
		return new PostImageResponse(
				image.getId(),
				image.getPostId(),
				image.getMimeType(),
				image.getSizeBytes(),
				image.getWidth(),
				image.getHeight(),
				image.getSortOrder(),
				imageUrl(image.getPostId(), image.getId()),
				image.getCreatedAt());
	}

	private String imageUrl(UUID postId, UUID imageId) {
		return "/api/v1/community/posts/" + postId + "/images/" + imageId;
	}
}
