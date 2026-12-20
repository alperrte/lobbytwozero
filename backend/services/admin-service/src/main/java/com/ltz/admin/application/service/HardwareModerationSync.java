package com.ltz.admin.application.service;

import java.time.Instant;
import java.util.UUID;

import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.EventOutcome;
import com.ltz.admin.domain.enums.ModerationEventType;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import com.ltz.admin.infrastructure.persistence.ModerationTargetStateStore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hardware tarafında admin-service kuyruğu dışında uygulanmış gizleme ve geri açma kararlarını
 * ({@code ModerationDecisionApplied}) vaka durumuna yansıtır. Karar teslimi üretmez.
 */
@Service
@RequiredArgsConstructor
public class HardwareModerationSync {

    /** Hardware'da uygulanmış karar; {@code action} yalnız HIDE ya da RESTORE olur, {@code decidedAt} uygulama anıdır. */
    public record AppliedDecision(UUID eventId, TargetType targetType, UUID targetId, Action action,
                                  Instant decidedAt) { }

    private final JdbcTemplate jdbc;
    private final ModerationTargetStateStore states;

    /**
     * Aynı olay yeniden gelirse {@code DUPLICATE} döner. Karar önce hedefin son karar kaydına yazılır; böylece vaka
     * henüz yokken gelen karar kaybolmaz, rapor vakayı açtığında uygulanır ve {@code PROCESSED} döner. Kayıtlı karardan
     * daha eski karar (gecikmeyle ulaşan olay) vakayı değiştirmez. Daha yeni HIDE, bekleyen admin kararı olmayan OPEN
     * ya da DISMISSED vakayı RESOLVED; daha yeni RESTORE, RESOLVED vakayı OPEN yapar.
     */
    @Transactional
    public EventOutcome apply(AppliedDecision decision) {
        String source = ModerationSource.HARDWARE.service();
        if (jdbc.update("""
                insert into inbox_events(event_id,event_type,producer) values (?,?,?) on conflict do nothing
                """, decision.eventId(), ModerationEventType.DECISION_APPLIED.wireName(), source) == 0) {
            return EventOutcome.DUPLICATE;
        }
        states.lock(decision.targetType(), decision.targetId());
        if (!states.record(decision.targetType(), decision.targetId(), decision.action(), decision.decidedAt())) {
            return EventOutcome.PROCESSED;
        }
        var caseId = jdbc.queryForList("""
                select id from moderation_cases where source_service=? and target_type=? and target_id=? for update
                """, UUID.class, source, decision.targetType().name(), decision.targetId()).stream().findFirst();
        if (caseId.isEmpty()) return EventOutcome.PROCESSED;
        if (decision.action() == Action.HIDE) {
            states.resolveIfHidden(caseId.get());
        } else {
            jdbc.update("update moderation_cases set status='OPEN',version=version+1 where id=? and status='RESOLVED'",
                    caseId.get());
        }
        return EventOutcome.PROCESSED;
    }
}
