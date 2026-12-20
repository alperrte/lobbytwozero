package com.ltz.community.domain.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.ltz.community.domain.enums.ModerationAction;
import com.ltz.community.domain.enums.ModerationTargetType;

/**
 * Yönetim panelinden yapılan moderasyon işleminin değiştirilemez denetim kaydı (V185). Bugün yalnız forum yönetimi
 * işlemleri için yazılır; gönderi ve yorum kararları Admin Service'te tutulur. Satır yalnız eklenir; güncellenmez
 * ve silinmez (hesap silmede yalnız {@code actor_id} anonimleştirilir).
 */
@Entity
@Immutable
@Table(name = "community_moderation_actions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ModerationAuditEntry {

	public static final int REASON_MAX_LENGTH = 500;

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "target_type", nullable = false, updatable = false, length = 16)
	private ModerationTargetType targetType;

	@Column(name = "target_id", nullable = false, updatable = false)
	private UUID targetId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 16)
	private ModerationAction action;

	@Column(nullable = false, updatable = false, length = REASON_MAX_LENGTH)
	private String reason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	/** Yeni denetim kaydı kurar; {@code reason} zorunlu gerekçedir ve çağıran tarafından kırpılmış verilir. */
	public static ModerationAuditEntry of(UUID actorId, ModerationTargetType targetType, UUID targetId,
			ModerationAction action, String reason, Instant now) {
		ModerationAuditEntry entry = new ModerationAuditEntry();
		entry.actorId = actorId;
		entry.targetType = targetType;
		entry.targetId = targetId;
		entry.action = action;
		entry.reason = reason;
		entry.createdAt = now;
		return entry;
	}
}
