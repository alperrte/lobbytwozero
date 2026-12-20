package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.community.domain.entity.PostLike;
import com.ltz.community.domain.entity.PostLikeId;
import com.ltz.community.domain.enums.PostVote;

/** Gönderi oyları (yukarı/aşağı). Ekleme, çevirme ve silme tek ifadeli koşullu sorgulardır; eşzamanlı isteklerde sayaçlar iki kez değişmez. */
public interface PostLikeRepository extends JpaRepository<PostLike, PostLikeId> {

	/**
	 * Beğeniyi (yukarı oy) ekler; kullanıcının bu gönderide zaten bir oyu varsa hiçbir şey yapmaz. Eklenen satır sayısını
	 * (0 veya 1) döndürür.
	 */
	@Modifying
	@Query(value = """
			insert into post_likes (post_id, user_id, created_at)
			values (:postId, :userId, :createdAt)
			on conflict (post_id, user_id) do nothing
			""", nativeQuery = true)
	int insertIfAbsent(@Param("postId") UUID postId, @Param("userId") UUID userId,
			@Param("createdAt") Instant createdAt);

	/** Oyu ekler; kullanıcının bu gönderide zaten bir oyu varsa (yönü ne olursa olsun) hiçbir şey yapmaz. 0 veya 1 döner. */
	@Modifying
	@Query(value = """
			insert into post_likes (post_id, user_id, created_at, vote)
			values (:postId, :userId, :createdAt, :vote)
			on conflict (post_id, user_id) do nothing
			""", nativeQuery = true)
	int insertVoteIfAbsent(@Param("postId") UUID postId, @Param("userId") UUID userId,
			@Param("createdAt") Instant createdAt, @Param("vote") String vote);

	/**
	 * Mevcut oyu yalnız yönü farklıysa çevirir; satır kilidi altında tek ifadedir (eşzamanlı çevirmeler sayaçları iki kez
	 * değiştiremez). Değişen satır sayısını (0 veya 1) döndürür.
	 */
	@Modifying
	@Query("update PostLike l set l.vote = :vote where l.id.postId = :postId and l.id.userId = :userId and l.vote <> :vote")
	int changeVote(@Param("postId") UUID postId, @Param("userId") UUID userId, @Param("vote") PostVote vote);

	/** Verilen yöndeki oyu kaldırır; yoksa 0 döner. */
	@Modifying
	@Query("delete from PostLike l where l.id.postId = :postId and l.id.userId = :userId and l.vote = :vote")
	int deleteVote(@Param("postId") UUID postId, @Param("userId") UUID userId, @Param("vote") PostVote vote);

	/** Kullanıcının verilen gönderilerdeki oyları (sayfa başına tek sorgu). */
	@Query("select l.id.postId as postId, l.vote as vote from PostLike l where l.id.userId = :userId and l.id.postId in :postIds")
	List<VoteRow> findVotes(@Param("userId") UUID userId, @Param("postIds") Collection<UUID> postIds);

	/** Kullanıcının tek gönderideki oyu. */
	@Query("select l.vote from PostLike l where l.id.postId = :postId and l.id.userId = :userId")
	Optional<PostVote> findVote(@Param("postId") UUID postId, @Param("userId") UUID userId);

	/** Oy satırı izdüşümü. */
	interface VoteRow {
		UUID getPostId();

		PostVote getVote();
	}
}
