package com.ltz.community.infrastructure.persistence.repository;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.enums.ForumStatus;

public interface ForumRepository extends JpaRepository<Forum, UUID>, JpaSpecificationExecutor<Forum> {

	boolean existsBySlug(String slug);

	/** Oyunun forumu var mı (gizli forum da sayılır; V187 ile oyun başına tek forum). */
	boolean existsByGameId(UUID gameId);

	boolean existsByIdAndStatus(UUID id, ForumStatus status);

	/** Yönetim paneli: verilen durumlardaki forumlar (gizliler dahil), yeniden eskiye. */
	Slice<Forum> findByStatusInOrderByCreatedAtDescIdDesc(Collection<ForumStatus> statuses, Pageable pageable);
}
