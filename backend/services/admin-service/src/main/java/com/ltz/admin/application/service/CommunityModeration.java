package com.ltz.admin.application.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Community raporlarının moderasyon vakaları. Hedef gönderi ya da yorumdur. Kararlar: HIDE ve DISMISS açık vakada,
 * RESTORE gizlenmiş (RESOLVED) vakada verilir. DISMISS içeriği değiştirmez, vakayı DISMISSED yapar; aynı hedefe yeni
 * rapor gelirse vaka yeniden OPEN olur.
 */
@Service
public class CommunityModeration {
    public enum Action { HIDE, RESTORE, DISMISS }
    /** Community: {@code POST}, {@code COMMENT}; Content (V164): {@code NEWS} haber, {@code NEWS_COMMENT} haber yorumu. */
    public enum TargetType { POST, COMMENT, NEWS, NEWS_COMMENT }

    public static final String COMMUNITY_SOURCE = "community-service";
    public static final String CONTENT_SOURCE = "content-service";

    /**
     * {@code postId} yalnız gönderi vakasında doludur (geriye uyumluluk); yorum vakasında {@code null}. {@code sourceService}
     * raporun geldiği servis; {@code contextId} haber yorumu vakasında yorumun ait olduğu haberdir, diğerlerinde {@code null}.
     */
    public record Case(UUID id, TargetType targetType, UUID targetId, UUID postId, UUID authorId, int reportCount,
                       String status, String pendingAction, String failedAction, String sourceService, UUID contextId) { }
    public record Decision(UUID id, String applyStatus) { }

    private final JdbcTemplate jdbc;

    public CommunityModeration(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Community raporu (gönderi ya da yorum). */
    @Transactional
    public boolean report(UUID eventId, UUID reportId, TargetType targetType, UUID targetId, UUID authorId,
            Instant occurredAt) {
        return report(eventId, reportId, COMMUNITY_SOURCE, targetType, targetId, authorId, null, occurredAt);
    }

    /** Rapor vakaya dönüşür; aynı hedefin yeni raporu sayacı artırır ve reddedilmiş vakayı yeniden açar. */
    @Transactional
    public boolean report(UUID eventId, UUID reportId, String sourceService, TargetType targetType, UUID targetId,
            UUID authorId, UUID contextId, Instant occurredAt) {
        if (jdbc.update("""
                insert into inbox_events(event_id,event_type,producer,report_id)
                values (?,'ContentReported',?,?) on conflict do nothing
                """, eventId, sourceService, reportId) == 0) return false;
        jdbc.update("""
                insert into moderation_cases(id,source_service,target_type,target_id,target_author_id,context_id,
                                             created_at,last_reported_at)
                values (?,?,?,?,?,?,?,?)
                on conflict(source_service,target_type,target_id) do update
                set report_count=moderation_cases.report_count+1,version=moderation_cases.version+1,
                    status=case when moderation_cases.status='DISMISSED' then 'OPEN' else moderation_cases.status end,
                    last_reported_at=greatest(moderation_cases.last_reported_at,excluded.last_reported_at)
                """, UUID.randomUUID(), sourceService, targetType.name(), targetId, authorId, contextId,
                Timestamp.from(occurredAt), Timestamp.from(occurredAt));
        return true;
    }

    public List<Case> cases(int page) {
        // failed_action: son karar teslim edilemeyip FAILED olduysa o karar; moderatör yeniden karar verebilir.
        return jdbc.query("""
                select c.*, a.action as pending_action,
                    (select l.action from (
                        select action, apply_status from moderation_actions
                        where case_id=c.id order by created_at desc limit 1
                    ) l where l.apply_status='FAILED') as failed_action
                from moderation_cases c
                left join moderation_actions a on a.case_id=c.id and a.apply_status='PENDING_APPLY'
                order by c.last_reported_at desc,c.id limit 20 offset ?
                """, (row, _) -> readCase(row), 20L * page);
    }

    @Transactional
    public Decision decide(UUID caseId, UUID actorId, String role, Action action, String reason) {
        Case target = jdbc.query("""
                select c.*, null as pending_action, null as failed_action from moderation_cases c where id=? for update
                """, (row, _) -> readCase(row), caseId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (target.authorId().equals(actorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Moderators cannot decide on their own content");
        }
        if (!allowed(action, target.status())
                || Boolean.TRUE.equals(jdbc.queryForObject("""
                        select exists(select 1 from moderation_actions where case_id=? and apply_status='PENDING_APPLY')
                        """, Boolean.class, caseId))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Action conflicts with the current case state");
        }
        UUID decisionId = UUID.randomUUID();
        jdbc.update("""
                insert into moderation_actions(id,case_id,actor_id,action,reason,next_attempt_at,created_at)
                values (?,?,?,?,?,now(),clock_timestamp())
                """, decisionId, caseId, actorId, action.name(), reason);
        jdbc.update("""
                insert into audit_logs(id,actor_id,actor_role,action,target_type,target_id,reason,request_id,created_at)
                values (?,?,?,?,?,?,?,?,now())
                """, UUID.randomUUID(), actorId, role, action.name(), target.targetType().name(), target.targetId(),
                reason, decisionId);
        return new Decision(decisionId, "PENDING_APPLY");
    }

    /** Gizleme ve rapor reddi açık vakada, geri açma gizlenmiş vakada verilir. */
    private static boolean allowed(Action action, String status) {
        return switch (action) {
            case HIDE, DISMISS -> "OPEN".equals(status);
            case RESTORE -> "RESOLVED".equals(status);
        };
    }

    private static Case readCase(ResultSet row) throws SQLException {
        TargetType type = TargetType.valueOf(row.getString("target_type"));
        UUID targetId = row.getObject("target_id", UUID.class);
        return new Case(row.getObject("id", UUID.class), type, targetId, type == TargetType.POST ? targetId : null,
                row.getObject("target_author_id", UUID.class), row.getInt("report_count"),
                row.getString("status"), row.getString("pending_action"), row.getString("failed_action"),
                row.getString("source_service"), row.getObject("context_id", UUID.class));
    }
}
