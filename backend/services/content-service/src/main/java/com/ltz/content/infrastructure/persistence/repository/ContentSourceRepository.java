package com.ltz.content.infrastructure.persistence.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.content.domain.entity.ContentSource;

/** İçeriğin kaynak bağlantıları (https adresi, isteğe bağlı başlık); içerik başına sıra numarasıyla tutulur. */
public interface ContentSourceRepository extends JpaRepository<ContentSource, UUID> {

	/** İçeriğin kaynaklarını kullanıcının verdiği sırayla getirir. */
	List<ContentSource> findByContentIdOrderBySortOrderAsc(UUID contentId);

	/** İçeriğin tüm kaynaklarını siler (kaynak listesi yeniden yazılırken ve içerik silinirken); silinen satır sayısını döndürür. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from ContentSource s where s.contentId = :contentId")
	int deleteByContentId(@Param("contentId") UUID contentId);
}
