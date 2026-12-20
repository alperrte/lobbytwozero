package com.ltz.community.application.service;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.PostStatus;
import com.ltz.community.domain.exception.PostAccessDeniedException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * Gönderiye erişim kuralları: silinmiş gönderi herkes için yok sayılır; sahibi olmayan kullanıcıya
 * VISIBLE dışındaki (ör. moderasyonla gizlenmiş) gönderinin varlığı sızdırılmaz; çağıranla yazarı arasında engelleme
 * (COM-21) varsa gönderi hiç yokmuş gibi davranılır.
 */
@Component
public class PostAccess {

	private final PostRepository postRepository;
	private final ForumRepository forumRepository;
	private final BlockPolicy blockPolicy;

	public PostAccess(PostRepository postRepository, ForumRepository forumRepository, BlockPolicy blockPolicy) {
		this.postRepository = postRepository;
		this.forumRepository = forumRepository;
		this.blockPolicy = blockPolicy;
	}

	/**
	 * Gönderiyi sahibi için yükler. Silinmiş ya da başkasına ait ama görünmeyen gönderi 404, başkasının görünür gönderisi
	 * 403 döner (IDOR denetimi).
	 */
	public Post loadOwned(UUID postId, UUID userId) {
		return requireOwned(postRepository.findById(postId), userId);
	}

	/** Eşzamanlı görsel işlemlerini sıraya sokmak için satır kilidiyle yükler. */
	public Post loadOwnedForUpdate(UUID postId, UUID userId) {
		return requireOwned(postRepository.findByIdForUpdate(postId), userId);
	}

	/**
	 * Sahibi her durumda (silinmemişse), diğer kullanıcılar yalnız VISIBLE gönderiyi görebilir. Gizli (HIDDEN) bir
	 * forumun konusu kimseye (sahibine dahil) görünmez.
	 */
	public Post loadViewable(UUID postId, UUID userId) {
		Post post = postRepository.findById(postId)
				.filter(found -> found.getStatus() != PostStatus.DELETED)
				.orElseThrow(PostNotFoundException::new);
		if (!post.isOwnedBy(userId) && post.getStatus() != PostStatus.VISIBLE) {
			throw new PostNotFoundException();
		}
		if (post.getForumId() != null && !forumRepository.existsByIdAndStatus(post.getForumId(), ForumStatus.VISIBLE)) {
			throw new PostNotFoundException();
		}
		requireNotBlocked(userId, post.getAuthorId(), PostNotFoundException::new);
		return post;
	}

	/**
	 * Çağıran ile içerik sahibi arasında (iki yönde) engelleme varsa içeriğin varlığı sızdırılmadan "bulunamadı"
	 * hatası fırlatılır. Misafir ve kendi içeriği için kural uygulanmaz.
	 */
	public void requireNotBlocked(UUID viewerId, UUID authorId, Supplier<? extends RuntimeException> notFound) {
		if (blockPolicy.isBlocked(viewerId, authorId)) {
			throw notFound.get();
		}
	}

	/**
	 * Yalnız herkese açık (VISIBLE) gönderi: gizli içerik sahibine bile görünmez; diğer kurallar {@link #loadViewable}
	 * ile aynıdır (silinmiş, gizli forum, engelleme).
	 */
	public Post loadPublished(UUID postId, UUID userId) {
		Post post = loadViewable(postId, userId);
		if (post.getStatus() != PostStatus.VISIBLE) {
			throw new PostNotFoundException();
		}
		return post;
	}

	/** Etkileşim (beğeni, yorum) yalnız herkese açık gönderiye yapılır; gizli içerik sahibine bile etkileşime kapalıdır. */
	public Post loadInteractable(UUID postId, UUID userId) {
		return loadPublished(postId, userId);
	}

	/**
	 * Silinmiş gönderi için 404; sahibi ise gönderi; sahibi değilse gönderi VISIBLE değilse 404 (varlık sızdırılmaz),
	 * VISIBLE ise 403.
	 */
	private Post requireOwned(Optional<Post> found, UUID userId) {
		Post post = found
				.filter(candidate -> candidate.getStatus() != PostStatus.DELETED)
				.orElseThrow(PostNotFoundException::new);
		if (post.isOwnedBy(userId)) {
			return post;
		}
		if (post.getStatus() != PostStatus.VISIBLE) {
			throw new PostNotFoundException();
		}
		throw new PostAccessDeniedException();
	}
}
