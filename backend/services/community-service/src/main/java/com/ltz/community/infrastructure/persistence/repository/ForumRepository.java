package com.ltz.community.infrastructure.persistence.repository;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.enums.ForumStatus;

/** Forum erişimi; herkese açık liste sorgusu {@code ForumSpecifications} ile kurulur. */
public interface ForumRepository extends JpaRepository<Forum, UUID>, JpaSpecificationExecutor<Forum> {

	/** Slug başka bir forumda kullanılıyor mu (benzersizlik ön denetimi; kesin güvence veritabanı UNIQUE kısıtındadır). */
	boolean existsBySlug(String slug);

	/** Oyunun forumu var mı (gizli forum da sayılır; V187 ile oyun başına tek forum). */
	boolean existsByGameId(UUID gameId);

	/** Forum verilen durumda mı (ör. konunun forumu görünür mü) kontrolü; satırı yüklemeden yalnız varlığı sorar. */
	boolean existsByIdAndStatus(UUID id, ForumStatus status);

	/** Yönetim paneli: verilen durumlardaki forumlar (gizliler dahil), yeniden eskiye. */
	Slice<Forum> findByStatusInOrderByCreatedAtDescIdDesc(Collection<ForumStatus> statuses, Pageable pageable);
}
