package com.ltz.content.infrastructure.persistence.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.content.domain.entity.ContentImage;

/**
 * İçerik görselleri (doğrulanmış, yeniden kodlanmış baytlar). Liste ve varlık sorguları baytları yüklemeden çalışır; baytlar
 * yalnız tek görsel okunurken gelir.
 */
public interface ContentImageRepository extends JpaRepository<ContentImage, UUID> {

	/** Görseli yalnız kendi içeriği altında bulur; başka içeriğin görseli bu yoldan okunmaz (IDOR). */
	Optional<ContentImage> findByIdAndContentId(UUID id, UUID contentId);

	/** İçeriğin görsel bilgisini baytlar olmadan, sıra numarasına göre getirir. */
	List<ContentImageMeta> findByContentIdOrderBySortOrderAsc(UUID contentId);

	/** Görsel baytlarını yüklemeden yalnız dolu sıra numaralarını döndürür. */
	@Query("select i.sortOrder from ContentImage i where i.contentId = :contentId")
	List<Integer> findSortOrdersByContentId(@Param("contentId") UUID contentId);

	/**
	 * Yayın kuralı için "içerikte görsel var mı" (bayt yüklemeden). Satırlar yalnız doğrulanmış yüklemeyle oluşur; V102
	 * kısıtları boş ({@code size_bytes >= 1}) ve boyutsuz görseli zaten engeller, koşul bunu sorguda da açıkça tekrarlar.
	 */
	@Query("select count(i) > 0 from ContentImage i where i.contentId = :contentId and i.sizeBytes > 0 and i.width > 0"
			+ " and i.height > 0")
	boolean hasValidImage(@Param("contentId") UUID contentId);

	/** İçeriğin tüm görsellerini siler (içerik kalıcı silinirken); silinen satır sayısını döndürür. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from ContentImage i where i.contentId = :contentId")
	int deleteByContentId(@Param("contentId") UUID contentId);
}
