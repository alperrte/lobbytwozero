package com.ltz.content.infrastructure.persistence.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.content.domain.entity.ContentModerationAction;

/**
 * Değişmez içerik moderasyon kayıtları (moderatör/yönetici kararları). Yalnız eklenir ve okunur; tek güncelleme, hesap silinirken
 * karar verenin kimliğinin anonimleştirilmesidir.
 */
public interface ContentModerationActionRepository extends JpaRepository<ContentModerationAction, UUID> {

	/** İçeriğin moderasyon geçmişi, en yeni karar önce. */
	List<ContentModerationAction> findByContentIdOrderByCreatedAtDescIdDesc(UUID contentId);

	/** Hesap silme: değişmez kayıtta yalnız karar veren referansı anonimleştirilir; karar, rol, gerekçe ve zaman korunur. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update ContentModerationAction a set a.actorId = :replacement where a.actorId = :accountId")
	int replaceActor(@Param("accountId") UUID accountId, @Param("replacement") UUID replacement);
}
