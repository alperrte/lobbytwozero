package com.ltz.community.infrastructure.persistence;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.application.port.GameContentQuotaPort;
import com.ltz.community.application.service.GameIdentityGuard;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.enums.PostStatus;
import com.ltz.community.domain.exception.TooManyGameContentException;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/**
 * Oyun doğrulaması bittikten sonra kısa bir DB transaction'ında kullanıcı kotası ve kayıt atomik yürür. Yazar başına
 * advisory kilit, aynı yazarın eşzamanlı isteklerinin kotayı birlikte aşmasını önler.
 */
@Component
public class GameContentQuotaAdapter implements GameContentQuotaPort {

	/** Aynı easter egg'in art arda gönderilmesini (çift tıklama, yeniden deneme) tek kayda indiren pencere. */
	private static final Duration DUPLICATE_WINDOW = Duration.ofSeconds(120);

	private final JdbcTemplate jdbc;
	private final PostRepository postRepository;
	private final GameIdentityGuard identityGuard;

	public GameContentQuotaAdapter(JdbcTemplate jdbc, PostRepository postRepository, GameIdentityGuard identityGuard) {
		this.jdbc = jdbc;
		this.postRepository = postRepository;
		this.identityGuard = identityGuard;
	}

	/**
	 * Yazarın kilidini alır, kota denetimini ve kaydı aynı transaction'da yapar. Easter egg için son
	 * {@code DUPLICATE_WINDOW} içinde aynı yazar, oyun, başlık ve gövdeyle görünür bir kayıt varsa yenisi yazılmaz, o
	 * döndürülür. {@code since} sonrasında oluşturulan türlü içerik sayısı {@code maximum}'a ulaşmışsa 429; oyunun açık bir
	 * kimlik operasyonu varsa 409 döner.
	 */
	@Override
	@Transactional
	public Post saveWithinQuota(Post post, Instant since, int maximum) {
		UUID authorId = post.getAuthorId();
		// Transaction boyunca aynı yazarın tüm oluşturma isteklerini sıraya sokar; başka yazarlar bağımsız kalır.
		long lockKey = authorId.getMostSignificantBits() ^ authorId.getLeastSignificantBits();
		jdbc.query("select pg_advisory_xact_lock(?)", statement -> statement.setLong(1, lockKey), result -> { });
		if (post.getContentType() == GameContentType.EASTER_EGGS) {
			var duplicate = postRepository.findFirstByAuthorIdAndGameIdAndContentTypeAndTitleAndBodyAndStatusAndCreatedAtAfterOrderByCreatedAtDesc(
					authorId, post.getGameId(), post.getContentType(), post.getTitle(), post.getBody(),
					PostStatus.VISIBLE, post.getCreatedAt().minus(DUPLICATE_WINDOW));
			if (duplicate.isPresent()) {
				return duplicate.get();
			}
		}
		if (postRepository.countByAuthorIdAndContentTypeIsNotNullAndCreatedAtAfter(authorId, since) >= maximum) {
			throw new TooManyGameContentException();
		}
		identityGuard.requireWritable(post.getGameId()); // GAME-26: açık kimlik operasyonu olan oyuna içerik yazılmaz
		return postRepository.saveAndFlush(post);
	}
}
