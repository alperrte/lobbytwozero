package com.ltz.community.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.community.domain.entity.Comment;

/** Yorum erişimi: liste sorguları {@code CommentSpecifications} ile kurulur; burada yalnız toplu sayım sorguları vardır. */
public interface CommentRepository extends JpaRepository<Comment, UUID>, JpaSpecificationExecutor<Comment> {

	/** Verilen üst yorumların doğrudan, herkese açık (VISIBLE) yanıt sayıları; sayfa başına tek sorgu. */
	@Query("""
			select c.parentCommentId as parentId, count(c) as total
			from Comment c
			where c.parentCommentId in :parentIds and c.status = com.ltz.community.domain.enums.CommentStatus.VISIBLE
			group by c.parentCommentId
			""")
	List<ReplyCount> countVisibleReplies(@Param("parentIds") Collection<UUID> parentIds);

	/** Verilen gönderilerin en yeni herkese açık (VISIBLE) yorum/yanıt zamanı; sayfa başına tek sorgu (forum "son etkinlik"). */
	@Query("""
			select c.postId as postId, max(c.createdAt) as lastAt
			from Comment c
			where c.postId in :postIds and c.status = com.ltz.community.domain.enums.CommentStatus.VISIBLE
			group by c.postId
			""")
	List<LastComment> findLastVisibleCommentTimes(@Param("postIds") Collection<UUID> postIds);

	/** Gönderi başına en yeni görünür yorum zamanı izdüşümü. */
	interface LastComment {
		UUID getPostId();

		Instant getLastAt();
	}
}
