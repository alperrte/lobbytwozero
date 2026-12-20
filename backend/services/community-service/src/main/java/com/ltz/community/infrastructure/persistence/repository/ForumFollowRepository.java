package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.ltz.community.domain.entity.ForumFollow;
import com.ltz.community.domain.entity.ForumFollowId;

/** Forum takipleri: ekleme {@code on conflict do nothing} ile idempotenttir; sayımlar sayfa başına tek sorguyla toplu okunur. */
public interface ForumFollowRepository extends JpaRepository<ForumFollow, ForumFollowId> {

	/** Takibi ekler; kullanıcı forumu zaten takip ediyorsa hiçbir şey yapmaz. Eklenen satır sayısını (0 veya 1) döndürür. */
	@Modifying
	@Query(value = """
			insert into forum_follows (forum_id, user_id, created_at)
			values (:forumId, :userId, :createdAt)
			on conflict (forum_id, user_id) do nothing
			""", nativeQuery = true)
	int insertIfAbsent(@Param("forumId") UUID forumId, @Param("userId") UUID userId,
			@Param("createdAt") Instant createdAt);

	/** Takibi kaldırır; takip yoksa 0 döner. */
	@Modifying
	@Query("delete from ForumFollow f where f.id.forumId = :forumId and f.id.userId = :userId")
	int deleteFollow(@Param("forumId") UUID forumId, @Param("userId") UUID userId);

	/** Verilen forumların takipçi sayıları (sayfa başına tek sorgu; takipçisi olmayan forum sonuçta yer almaz). */
	@Query("select f.id.forumId as forumId, count(f) as followers from ForumFollow f where f.id.forumId in :forumIds group by f.id.forumId")
	List<FollowerCount> countFollowers(@Param("forumIds") Collection<UUID> forumIds);

	/** Kullanıcının verilen forumlardan takip ettikleri (sayfa başına tek sorgu). */
	@Query("select f.id.forumId from ForumFollow f where f.id.userId = :userId and f.id.forumId in :forumIds")
	List<UUID> findFollowedAmong(@Param("userId") UUID userId, @Param("forumIds") Collection<UUID> forumIds);

	/** Tek forumun takipçi sayısı. */
	@Query("select count(f) from ForumFollow f where f.id.forumId = :forumId")
	long countByForumId(@Param("forumId") UUID forumId);

	/** Takipçi sayısı izdüşümü. */
	interface FollowerCount {
		UUID getForumId();

		long getFollowers();
	}
}
