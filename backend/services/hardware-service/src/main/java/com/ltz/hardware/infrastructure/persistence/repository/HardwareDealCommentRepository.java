package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareDealComment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface HardwareDealCommentRepository extends JpaRepository<HardwareDealComment, UUID> {
    /** Root comments; a removed root stays as a placeholder only while it still has visible replies. */
    @Query(value = "select c from HardwareDealComment c where c.postId = :postId and c.parentId is null "
            + "and (c.status = 'VISIBLE' or exists (select 1 from HardwareDealComment r "
            + "where r.parentId = c.id and r.status = 'VISIBLE')) order by c.createdAt asc, c.id asc",
            countQuery = "select count(c) from HardwareDealComment c where c.postId = :postId and c.parentId is null "
            + "and (c.status = 'VISIBLE' or exists (select 1 from HardwareDealComment r "
            + "where r.parentId = c.id and r.status = 'VISIBLE'))")
    Page<HardwareDealComment> findRoots(UUID postId, Pageable pageable);

    @Query("select c from HardwareDealComment c where c.parentId in :parentIds and c.status = 'VISIBLE' "
            + "order by c.createdAt asc, c.id asc")
    List<HardwareDealComment> findReplies(Collection<UUID> parentIds);

    Optional<HardwareDealComment> findByIdAndPostId(UUID id, UUID postId);

    long countByParentId(UUID parentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from HardwareDealComment c where c.id = :id and c.postId = :postId "
            + "and c.authorId = :authorId and c.status <> 'DELETED'")
    Optional<HardwareDealComment> findOwnedForUpdate(UUID id, UUID postId, UUID authorId);
}
