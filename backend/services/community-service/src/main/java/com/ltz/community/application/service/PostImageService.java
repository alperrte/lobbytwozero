package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.transaction.support.TransactionOperations;

import com.ltz.community.application.port.ImageModeration;
import com.ltz.community.api.dto.response.PostImageContent;
import com.ltz.community.api.dto.response.PostImageResponse;
import com.ltz.community.application.mapper.PostMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.service.ImageSanitizer.SanitizedImage;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.entity.PostImage;
import com.ltz.community.domain.enums.PostStatus;
import com.ltz.community.domain.exception.PostImageLimitExceededException;
import com.ltz.community.domain.exception.PostImageNotFoundException;
import com.ltz.community.domain.exception.PostNotEditableException;
import com.ltz.community.infrastructure.persistence.repository.PostImageRepository;

/**
 * Gönderi görselleri: yükleme, okuma ve silme. Yükleme yalnız gönderinin sahibine ve yalnız VISIBLE, repost olmayan
 * gönderiye açıktır; görsel sunucuda doğrulanıp yeniden kodlanır ({@link ImageSanitizer}) ve veritabanında saklanır.
 * Eşzamanlı yüklemeler gönderi satır kilidiyle sıralanır, böylece görsel sınırı aşılamaz.
 */
@Service
public class PostImageService {

	private final PostImageRepository postImageRepository;
	private final PostAccess postAccess;
	private final ImageSanitizer imageSanitizer;
	private final PostMapper postMapper;
	private final CurrentUserPort currentUser;
	private final Clock clock;
	private final ImageModeration moderation;
	private final TransactionOperations transactions;

	public PostImageService(PostImageRepository postImageRepository, PostAccess postAccess,
			ImageSanitizer imageSanitizer, PostMapper postMapper, CurrentUserPort currentUser, Clock clock,
			ImageModeration moderation, TransactionOperations transactions) {
		this.moderation = moderation;
		this.transactions = transactions;
		this.postImageRepository = postImageRepository;
		this.postAccess = postAccess;
		this.imageSanitizer = imageSanitizer;
		this.postMapper = postMapper;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Gönderiye görsel ekler. Gönderi satırı kilitlenir; gönderi düzenlenemezse 409, gönderi başına görsel sınırı dolmuşsa
	 * 409, görsel geçersizse {@link ImageSanitizer} hataları döner. Yeni görsel ilk boş sıraya yerleşir.
	 */
	public PostImageResponse addImage(UUID postId, byte[] upload) {
		UUID owner = currentUser.requireUserId();
		transactions.executeWithoutResult(status -> requireSlots(postId, owner));
		SanitizedImage image = imageSanitizer.sanitize(upload);
		moderation.check(image.mimeType(), image.content());
		return transactions.execute(status -> {
			List<Integer> usedSlots = requireSlots(postId, owner);
			PostImage saved = postImageRepository.save(PostImage.attach(postId, image.content(), image.mimeType(),
					image.width(), image.height(), firstFreeSlot(usedSlots), Instant.now(clock)));
			return postMapper.toResponse(saved);
		});
	}

	private List<Integer> requireSlots(UUID postId, UUID owner) {
		Post post = postAccess.loadOwnedForUpdate(postId, owner);
		if (post.getStatus() != PostStatus.VISIBLE || post.isRepost()) {
			throw new PostNotEditableException();
		}
		List<Integer> usedSlots = postImageRepository.findSortOrdersByPostId(postId);
		if (usedSlots.size() >= PostImage.MAX_IMAGES_PER_POST) {
			throw new PostImageLimitExceededException(PostImage.MAX_IMAGES_PER_POST);
		}
		return usedSlots;
	}

	/** Görselin baytlarını döndürür; gönderi çağıran için görünür olmalıdır (aksi halde 404), görsel bu gönderiye ait olmalıdır. */
	@Transactional(readOnly = true)
	public PostImageContent getImage(UUID postId, UUID imageId) {
		postAccess.loadViewable(postId, currentUser.findUserId().orElse(null));
		PostImage image = postImageRepository.findByIdAndPostId(imageId, postId)
				.orElseThrow(PostImageNotFoundException::new);
		return new PostImageContent(image.getContent(), image.getMimeType());
	}

	/** Görseli siler; yalnız gönderinin sahibi silebilir (başkası 403, görünmeyen gönderi 404, görsel yoksa 404). */
	@Transactional
	public void deleteImage(UUID postId, UUID imageId) {
		postAccess.loadOwnedForUpdate(postId, currentUser.requireUserId());
		PostImage image = postImageRepository.findByIdAndPostId(imageId, postId)
				.orElseThrow(PostImageNotFoundException::new);
		postImageRepository.delete(image);
	}

	/** Kullanılmayan en küçük sıra numarasını bulur; silinen görselin boşluğu yeniden kullanılır. */
	private int firstFreeSlot(List<Integer> usedSlots) {
		Set<Integer> used = new HashSet<>(usedSlots);
		int slot = 0;
		while (used.contains(slot)) {
			slot++;
		}
		return slot;
	}
}
