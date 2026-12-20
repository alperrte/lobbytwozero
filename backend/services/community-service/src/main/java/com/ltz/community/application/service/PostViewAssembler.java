package com.ltz.community.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.ltz.community.api.dto.response.ForumSummaryResponse;
import com.ltz.community.api.dto.response.PostViewResponse;
import com.ltz.community.api.dto.response.RepostSourceResponse;
import com.ltz.community.application.mapper.PostMapper;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.PostStatus;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.infrastructure.persistence.repository.CommentRepository;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.PostImageMeta;
import com.ltz.community.infrastructure.persistence.repository.PostImageRepository;
import com.ltz.community.infrastructure.persistence.repository.PostLikeRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * Gönderi listesini okuma görünümüne çevirir. Sayfadaki tüm gönderiler için görseller, çağıranın beğenileri ve repost
 * kaynakları, forum konularının forum özeti ve son yorum zamanı toplu sorgulanır; gönderi başına ayrı sorgu yapılmaz (N+1 yok). Repost kaynağının görünürlüğü her
 * okumada yeniden hesaplanır: silinmiş, gizlenmiş ya da gizli bir forumdaki orijinalin içeriği repost üzerinden sızmaz.
 */
@Component
public class PostViewAssembler {

	private final PostRepository postRepository;
	private final PostImageRepository postImageRepository;
	private final PostLikeRepository postLikeRepository;
	private final ForumRepository forumRepository;
	private final CommentRepository commentRepository;
	private final BlockPolicy blockPolicy;
	private final PostMapper postMapper;

	public PostViewAssembler(PostRepository postRepository, PostImageRepository postImageRepository,
			PostLikeRepository postLikeRepository, ForumRepository forumRepository, CommentRepository commentRepository,
			BlockPolicy blockPolicy, PostMapper postMapper) {
		this.postRepository = postRepository;
		this.postImageRepository = postImageRepository;
		this.postLikeRepository = postLikeRepository;
		this.forumRepository = forumRepository;
		this.commentRepository = commentRepository;
		this.blockPolicy = blockPolicy;
		this.postMapper = postMapper;
	}

	/** {@code viewerId} misafir için null'dır; bu durumda {@code likedByMe} false, {@code myVote} null'dır. */
	public List<PostViewResponse> assemble(List<Post> posts, UUID viewerId) {
		if (posts.isEmpty()) {
			return List.of();
		}
		Map<UUID, Post> originals = loadAccessibleOriginals(posts, viewerId);
		List<UUID> postIds = posts.stream().map(Post::getId).toList();
		List<UUID> imageOwnerIds = Stream.concat(postIds.stream(), originals.keySet().stream()).toList();
		Map<UUID, List<PostImageMeta>> imagesByPost = postImageRepository.findByPostIdInOrderBySortOrderAsc(imageOwnerIds)
				.stream().collect(Collectors.groupingBy(PostImageMeta::getPostId));
		Map<UUID, PostVote> votesByPost = viewerId == null ? Map.of()
				: postLikeRepository.findVotes(viewerId, postIds).stream()
						.collect(Collectors.toMap(PostLikeRepository.VoteRow::getPostId, PostLikeRepository.VoteRow::getVote));
		Map<UUID, Instant> lastComments = lastCommentTimes(posts);
		Map<UUID, ForumSummaryResponse> forums = forumSummaries(posts);
		return posts.stream()
				.map(post -> postMapper.toView(post, imagesByPost.getOrDefault(post.getId(), List.of()),
						votesByPost.get(post.getId()), source(post, originals, imagesByPost),
						lastActivity(post, lastComments), forumOf(post, forums)))
				.toList();
	}

	/** Sayfadaki forum konularının forumları (tek sorgu; konu yoksa sorgu yok). */
	private Map<UUID, ForumSummaryResponse> forumSummaries(List<Post> posts) {
		Set<UUID> forumIds = posts.stream().map(Post::getForumId).filter(Objects::nonNull).collect(Collectors.toSet());
		if (forumIds.isEmpty()) {
			return Map.of();
		}
		return forumRepository.findAllById(forumIds).stream().collect(Collectors.toMap(Forum::getId,
				forum -> new ForumSummaryResponse(forum.getId(), forum.getSlug(), forum.getTitle(), forum.getGameId())));
	}

	/** Gönderi bir forum konusuysa önceden yüklenmiş forum özetini verir, değilse null. */
	private static ForumSummaryResponse forumOf(Post post, Map<UUID, ForumSummaryResponse> forums) {
		return post.getForumId() == null ? null : forums.get(post.getForumId());
	}

	/** Yalnız forum konuları için: sayfadaki konuların en yeni görünür yorum zamanı (tek sorgu; konu yoksa sorgu yok). */
	private Map<UUID, Instant> lastCommentTimes(List<Post> posts) {
		List<UUID> topicIds = posts.stream().filter(Post::isForumTopic).map(Post::getId).toList();
		if (topicIds.isEmpty()) {
			return Map.of();
		}
		return commentRepository.findLastVisibleCommentTimes(topicIds).stream()
				.collect(Collectors.toMap(CommentRepository.LastComment::getPostId,
						CommentRepository.LastComment::getLastAt));
	}

	/** Konunun açılışı ya da daha yeniyse son görünür yorumu; forum dışı gönderide null. */
	private static Instant lastActivity(Post post, Map<UUID, Instant> lastComments) {
		if (!post.isForumTopic()) {
			return null;
		}
		Instant lastComment = lastComments.get(post.getId());
		return lastComment != null && lastComment.isAfter(post.getCreatedAt()) ? lastComment : post.getCreatedAt();
	}

	/** Repost ise kaynağı (erişilebilirse içerikle, değilse "kullanılamıyor" iskeleti); repost değilse null. */
	private RepostSourceResponse source(Post post, Map<UUID, Post> originals, Map<UUID, List<PostImageMeta>> images) {
		if (!post.isRepost()) {
			return null;
		}
		Post original = originals.get(post.getRepostOfId());
		return original == null ? RepostSourceResponse.unavailable(post.getRepostOfId())
				: postMapper.toSource(original, images.getOrDefault(original.getId(), List.of()));
	}

	/** Sayfadaki repost'ların, herkese açık (VISIBLE, forumu görünür ve yazarıyla çağıran arasında engelleme olmayan) orijinalleri; tek seferde yüklenir. */
	private Map<UUID, Post> loadAccessibleOriginals(List<Post> posts, UUID viewerId) {
		Set<UUID> originalIds = posts.stream().filter(Post::isRepost).map(Post::getRepostOfId)
				.collect(Collectors.toSet());
		if (originalIds.isEmpty()) {
			return Map.of();
		}
		Set<UUID> blockedAuthors = blockPolicy.counterparts(viewerId);
		List<Post> visible = postRepository.findAllById(originalIds).stream()
				.filter(original -> original.getStatus() == PostStatus.VISIBLE)
				.filter(original -> !blockedAuthors.contains(original.getAuthorId()))
				.toList();
		Set<UUID> forumIds = visible.stream().map(Post::getForumId).filter(Objects::nonNull)
				.collect(Collectors.toSet());
		Set<UUID> visibleForums = forumIds.isEmpty() ? Set.of()
				: forumRepository.findAllById(forumIds).stream().filter(Forum::isVisible).map(Forum::getId)
						.collect(Collectors.toSet());
		return visible.stream()
				.filter(original -> original.getForumId() == null || visibleForums.contains(original.getForumId()))
				.collect(Collectors.toMap(Post::getId, original -> original));
	}
}
