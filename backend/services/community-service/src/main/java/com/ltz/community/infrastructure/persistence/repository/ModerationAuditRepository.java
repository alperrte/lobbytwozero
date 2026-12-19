package com.ltz.community.infrastructure.persistence.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ltz.community.domain.entity.ModerationAuditEntry;
import com.ltz.community.domain.enums.ModerationTargetType;

public interface ModerationAuditRepository extends JpaRepository<ModerationAuditEntry, UUID> {

	/** İçeriğin moderasyon geçmişi, yeniden eskiye (en çok 50 kayıt). */
	List<ModerationAuditEntry> findTop50ByTargetTypeAndTargetIdOrderByCreatedAtDesc(ModerationTargetType targetType,
			UUID targetId);
}
