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
import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.infrastructure.persistence.repository.PostImageMeta;

/**
 * Gönderi varlıklarını API yanıtlarına çevirir. Görsel adresleri ve repost kaynağının spoiler kuralı burada belirlenir;
 * sorgu yapmaz, toplu veriyi (görseller, oylar, forum) çağıran {@code PostViewAssembler} verir.
 */
@Component
public class PostMapper {

	/** Yazma uçlarının (oluşturma/düzenleme) yanıtı: sayaçsız, görselsiz temel gönderi alanları. */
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

	/** Görsel varlığını yanıta çevirir; baytlar yanıta girmez, içerik {@code url} üzerinden ayrı uçtan okunur. */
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

	/**
	 * Okuma görünümü: gönderi, görselleri, çağıranın oyu ({@code myVote}; {@code likedByMe} yukarı oydan türetilir),
	 * repost kaynağı ve forum özeti. {@code lastActivityAt} yalnız forum konusunda verilir (bkz. {@link PostViewResponse});
	 * diğer gönderilerde null.
	 */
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

	/**
	 * Erişilebilir orijinal gönderinin repost kaynağı görünümü. Easter egg türlü içerik spoiler sayılır: gövdesi ve
	 * görselleri gösterilmez, yalnız {@code spoiler = true} bayrağıyla var olduğu bildirilir.
	 */
	public RepostSourceResponse toSource(Post original, List<PostImageMeta> images) {
		boolean spoiler = original.getContentType() == GameContentType.EASTER_EGGS;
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

	/** Görsel meta verisini (bayt içermeyen sorgu izdüşümü) yanıta çevirir; liste görünümlerinde baytlar okunmaz. */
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

	/** Görselin bayt içeriğini sunan uç ({@code PostImageController}) için göreli adres. */
	private String imageUrl(UUID postId, UUID imageId) {
		return "/api/v1/community/posts/" + postId + "/images/" + imageId;
	}
}
