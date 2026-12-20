package com.ltz.content.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.content.domain.entity.ContentComment;

import jakarta.persistence.LockModeType;

/** Haber yorumları (V200). Okumalar her zaman içerik kimliğiyle sınırlıdır (IDOR: başka içeriğin yorumu bu yoldan okunmaz). */
public interface ContentCommentRepository extends JpaRepository<ContentComment, UUID> {

	Optional<ContentComment> findByIdAndContentId(UUID id, UUID contentId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from ContentComment c where c.id = :id and c.contentId = :contentId")
	Optional<ContentComment> findForUpdate(@Param("id") UUID id, @Param("contentId") UUID contentId);

	/** Admin moderasyon kararı için (yorum kimliğiyle; haber kimliği karardan değil, satırdan okunur). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from ContentComment c where c.id = :id")
	Optional<ContentComment> findByIdForUpdate(@Param("id") UUID id);

	/** Eskiden yeniye ilk sayfa. */
	@Query("select c from ContentComment c where c.contentId = :contentId order by c.createdAt asc, c.id asc")
	List<ContentComment> firstPage(@Param("contentId") UUID contentId, Limit limit);

	/** Eskiden yeniye, verilen konumdan sonraki sayfa (keyset). */
	@Query("select c from ContentComment c where c.contentId = :contentId and (c.createdAt > :afterAt"
			+ " or (c.createdAt = :afterAt and c.id > :afterId)) order by c.createdAt asc, c.id asc")
	List<ContentComment> pageAfter(@Param("contentId") UUID contentId, @Param("afterAt") Instant afterAt,
			@Param("afterId") UUID afterId, Limit limit);

	/** Yazarınca silinmiş ya da kaldırılmış yorumların görünür yanıtı var mı (yer tutucu gösterilsin mi). */
	@Query("select c.parentId from ContentComment c where c.parentId in :parentIds"
			+ " and c.status = com.ltz.content.domain.enums.CommentStatus.VISIBLE")
	List<UUID> parentsWithVisibleReplies(@Param("parentIds") List<UUID> parentIds);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from ContentComment c where c.contentId = :contentId")
	int deleteByContentId(@Param("contentId") UUID contentId);
}
