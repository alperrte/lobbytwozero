package com.ltz.community.application.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.request.CommentPageRequest;
import com.ltz.community.api.dto.response.CommentPageResponse;
import com.ltz.community.api.dto.response.CommentResponse;
import com.ltz.community.application.mapper.CommentMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.application.service.TimeIdCursor.Position;
import com.ltz.community.domain.entity.Comment;
import com.ltz.community.domain.enums.CommentStatus;
import com.ltz.community.domain.exception.CommentNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.CommentRepository;
import com.ltz.community.infrastructure.persistence.repository.CommentSpecifications;
import com.ltz.community.infrastructure.persistence.repository.ReplyCount;

/**
 * Yorum ve yanıt listeleri (misafire açık). Yorumları görmek, gönderiyi görmekle aynı kurala bağlıdır: gönderi
 * silinmiş veya çağıran için görünmezse 404 döner. Sayfalama keyset tabanlı ve eskiden yenidir; yanıtlar üst
 * yorum başına ayrı uçtan okunur, bu yüzden iç içe derinlik sorgu maliyetini artırmaz.
 */
@Service
public class CommentFeedService {

	static final int DEFAULT_LIMIT = 20;

	private final CommentRepository commentRepository;
	private final PostAccess postAccess;
	private final CommentMapper commentMapper;
	private final BlockPolicy blockPolicy;
	private final CurrentUserPort currentUser;

	public CommentFeedService(CommentRepository commentRepository, PostAccess postAccess, CommentMapper commentMapper,
			BlockPolicy blockPolicy, CurrentUserPort currentUser) {
		this.commentRepository = commentRepository;
		this.postAccess = postAccess;
		this.commentMapper = commentMapper;
		this.blockPolicy = blockPolicy;
		this.currentUser = currentUser;
	}

	/**
	 * Gönderinin üst düzey yorumlarını eskiden yeniye keyset sayfalar. Gönderi çağıran için görünür olmalıdır (aksi halde
	 * 404); engelleme ilişkisi olan yazarların yorumları sonuçtan çıkarılır. Geçersiz imleç 400 döner.
	 */
	@Transactional(readOnly = true)
	public CommentPageResponse listComments(UUID postId, CommentPageRequest request) {
		UUID viewerId = currentUser.findUserId().orElse(null);
		postAccess.loadViewable(postId, viewerId);
		Position after = request.cursor() == null ? null : TimeIdCursor.decode(request.cursor());
		return page(CommentSpecifications.topLevelOf(postId, blockPolicy.counterparts(viewerId),
				after == null ? null : after.createdAt(), after == null ? null : after.id()), limit(request));
	}

	/**
	 * Bir yorumun doğrudan yanıtlarını eskiden yeniye keyset sayfalar. Üst yorum gizliyse, gönderisi görünmüyorsa ya da
	 * yazarıyla çağıran arasında engelleme varsa 404 döner (varlık sızdırılmaz).
	 */
	@Transactional(readOnly = true)
	public CommentPageResponse listReplies(UUID commentId, CommentPageRequest request) {
		Comment parent = requireNotHidden(commentId);
		UUID viewerId = currentUser.findUserId().orElse(null);
		postAccess.loadViewable(parent.getPostId(), viewerId);
		postAccess.requireNotBlocked(viewerId, parent.getAuthorId(), CommentNotFoundException::new);
		Position after = request.cursor() == null ? null : TimeIdCursor.decode(request.cursor());
		return page(CommentSpecifications.repliesOf(commentId, blockPolicy.counterparts(viewerId),
				after == null ? null : after.createdAt(), after == null ? null : after.id()), limit(request));
	}

	/**
	 * Tek yorum (bildirimden yoruma derin bağlantı). Erişim kuralları yanıt listesiyle aynıdır: gizlenmiş (HIDDEN) yorum,
	 * görüntülenemeyen gönderi ve çağıranla arasında engelleme olan yazar 404'tür. Silinmiş yorum, listelerdeki gibi
	 * içeriksiz ve yazarsız iskelet olarak döner (istemci "silinmiş" durumunu gösterebilsin).
	 */
	@Transactional(readOnly = true)
	public CommentResponse getComment(UUID commentId) {
		Comment comment = requireNotHidden(commentId);
		UUID viewerId = currentUser.findUserId().orElse(null);
		postAccess.loadViewable(comment.getPostId(), viewerId);
		postAccess.requireNotBlocked(viewerId, comment.getAuthorId(), CommentNotFoundException::new);
		int replyCount = commentRepository.countVisibleReplies(List.of(commentId)).stream()
				.mapToInt(count -> Math.toIntExact(count.getTotal())).sum();
		return commentMapper.toResponse(comment, replyCount);
	}

	/** Yorumu yükler; yoksa ya da moderasyonla gizlenmişse (HIDDEN) 404. Silinmiş yorum iskelet olarak görünür kalır. */
	private Comment requireNotHidden(UUID commentId) {
		return commentRepository.findById(commentId)
				.filter(found -> found.getStatus() != CommentStatus.HIDDEN)
				.orElseThrow(CommentNotFoundException::new);
	}

	/** İstekte sayfa boyutu yoksa {@value #DEFAULT_LIMIT} kullanılır (üst sınırı istek doğrulaması koyar). */
	private static int limit(CommentPageRequest request) {
		return request.limit() == null ? DEFAULT_LIMIT : request.limit();
	}

	/**
	 * Belirtime uyan yorumları eskiden yeniye sıralayıp tek sayfa üretir; sonraki sayfa imleci son yorumun
	 * (oluşturma zamanı, kimlik) konumundan oluşur ve yalnız sayfa doluysa verilir.
	 */
	private CommentPageResponse page(Specification<Comment> specification, int limit) {
		// limit + 1 satır okunur: fazla satır varsa sonraki sayfa vardır (ayrı COUNT sorgusu yok).
		List<Comment> rows = commentRepository.findBy(specification,
				query -> query.sortBy(CommentSpecifications.oldestFirst()).limit(limit + 1).all());
		boolean hasMore = rows.size() > limit;
		List<Comment> comments = hasMore ? rows.subList(0, limit) : rows;

		// Sayfadaki yorumların yanıt sayıları tek sorguda gelir.
		Map<UUID, Integer> replyCounts = comments.isEmpty() ? Map.of()
				: commentRepository.countVisibleReplies(comments.stream().map(Comment::getId).toList()).stream()
						.collect(Collectors.toMap(ReplyCount::getParentId, count -> Math.toIntExact(count.getTotal())));
		List<CommentResponse> items = comments.stream()
				.map(comment -> commentMapper.toResponse(comment, replyCounts.getOrDefault(comment.getId(), 0)))
				.toList();
		String nextCursor = null;
		if (hasMore) {
			Comment last = comments.getLast();
			nextCursor = TimeIdCursor.encode(last.getCreatedAt(), last.getId());
		}
		return new CommentPageResponse(items, nextCursor);
	}
}
