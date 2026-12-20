package com.ltz.community.application.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * GAME-26: oyuna bağlı gönderi/forum yazımı. Oyun kilidi ve açık kimlik operasyonu denetimi, kaydın yazıldığı aynı kısa
 * transaction'da yapılır; böylece "kimlik taşıma hazırlığı sayımı" ile yeni oyun ilişkisi birlikte başarılı olamaz. Dış servis
 * (game-service doğrulaması) çağrıları bu transaction'ın dışında kalır.
 */
@Service
public class GameLinkedWriter {

	private final PostRepository postRepository;
	private final ForumRepository forumRepository;
	private final GameIdentityGuard identityGuard;

	public GameLinkedWriter(PostRepository postRepository, ForumRepository forumRepository, GameIdentityGuard identityGuard) {
		this.postRepository = postRepository;
		this.forumRepository = forumRepository;
		this.identityGuard = identityGuard;
	}

	/** Gönderi bir oyuna bağlıysa (yeni veya değişen bağlantı) engel denetlenir; oyunsuz gönderi doğrudan yazılır. */
	@Transactional
	public Post savePost(Post post) {
		if (post.getGameId() != null) {
			identityGuard.requireWritable(post.getGameId());
		}
		return postRepository.save(post);
	}

	/** Forum oyuna bağlıysa {@link #savePost} ile aynı engel denetimi yapılır; kayıt anında flush edilir ki UNIQUE ihlali burada yakalansın. */
	@Transactional
	public Forum saveForum(Forum forum) {
		if (forum.getGameId() != null) {
			identityGuard.requireWritable(forum.getGameId());
		}
		return forumRepository.saveAndFlush(forum);
	}
}
