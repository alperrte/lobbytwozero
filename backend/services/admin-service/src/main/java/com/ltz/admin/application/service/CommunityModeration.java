package com.ltz.admin.application.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.ModerationEventType;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import com.ltz.admin.infrastructure.persistence.ModerationTargetStateStore;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Community raporlarının moderasyon vakaları. Hedef gönderi ya da yorumdur. Kararlar: HIDE ve DISMISS açık vakada,
 * RESTORE gizlenmiş (RESOLVED) vakada verilir. DISMISS içeriği değiştirmez, vakayı DISMISSED yapar; aynı hedefe yeni
 * rapor gelirse vaka yeniden OPEN olur.
 *
 * <p>Content'in haber ve haber yorumu raporları da Community kurallarıyla vaka olur.
 *
 * <p>HW-13/HW-14: Hardware'ın donanım incelemesi ve indirim gönderisi raporları da aynı tabloda vaka olur. Community
 * kuralları değişmez; hardware vakalarına iki ek kural uygulanır: reddedilmiş vaka yalnız ret kararından sonra
 * verilmiş raporla yeniden açılır ve vaka, hedefin hardware'da bilinen son görünürlük kararını izler
 * ({@link ModerationTargetStateStore}).
 */
@Service
public class CommunityModeration {

    public static final String COMMUNITY_SOURCE = ModerationSource.COMMUNITY.service();
    public static final String CONTENT_SOURCE = ModerationSource.CONTENT.service();

    /**
     * Tek bir {@code ContentReported} olayının vaka açmak için gereken alanları. {@code occurredAt} vaka sıralamasını,
     * {@code reportedAt} reddedilmiş hardware vakasının yeniden açılıp açılmayacağını belirler. {@code contextId} haber
     * yorumu vakasında yorumun ait olduğu haberdir, diğerlerinde {@code null}.
     */
    public record Report(UUID eventId, UUID reportId, ModerationSource source, TargetType targetType, UUID targetId,
                         UUID authorId, Instant occurredAt, Instant reportedAt, UUID contextId) {
        public Report(UUID eventId, UUID reportId, ModerationSource source, TargetType targetType, UUID targetId,
                      UUID authorId, Instant occurredAt, Instant reportedAt) {
            this(eventId, reportId, source, targetType, targetId, authorId, occurredAt, reportedAt, null);
        }
    }
    /**
     * {@code postId} yalnız gönderi vakasında doludur (geriye uyumluluk); diğer vakalarda {@code null}.
     * {@code failureReason} son karar FAILED olduysa nedenidir ({@code DeliveryFailure} adı); eski kayıtlarda ve
     * başarısız karar yokken {@code null}. {@code contextId} haber yorumu vakasında yorumun ait olduğu haberdir.
     */
    public record Case(UUID id, String sourceService, TargetType targetType, UUID targetId, UUID postId, UUID authorId,
                       int reportCount, String status, String pendingAction, String failedAction,
                       String failureReason, UUID contextId) { }
    public record Decision(UUID id, String applyStatus) { }

    private final JdbcTemplate jdbc;
    private final ModerationTargetStateStore states;

    public CommunityModeration(JdbcTemplate jdbc, ModerationTargetStateStore states) {
        this.jdbc = jdbc;
        this.states = states;
    }

    /** Community raporu (gönderi ya da yorum). */
    @Transactional
    public boolean report(UUID eventId, UUID reportId, TargetType targetType, UUID targetId, UUID authorId,
            Instant occurredAt) {
        return report(eventId, reportId, COMMUNITY_SOURCE, targetType, targetId, authorId, null, occurredAt);
    }

    /** Community ya da Content raporu; kaynak servis adıyla verilir. */
    @Transactional
    public boolean report(UUID eventId, UUID reportId, String sourceService, TargetType targetType, UUID targetId,
            UUID authorId, UUID contextId, Instant occurredAt) {
        ModerationSource source = ModerationSource.of(sourceService)
                .orElseThrow(() -> new IllegalArgumentException("Unknown moderation source: " + sourceService));
        return report(new Report(eventId, reportId, source, targetType, targetId, authorId, occurredAt, occurredAt,
                contextId));
    }

    /**
     * Raporu vakaya ekler. Aynı olay ya da rapor daha önce işlendiyse {@code false} döner. Community ve Content
     * vakasında reddedilmiş vaka her yeni raporla yeniden açılır (mevcut davranış). Hardware vakasında reddedilmiş vaka
     * yalnız rapor son ret kararından sonra verildiyse açılır; gecikmeyle teslim edilen eski rapor sayılır ama vakayı
     * açmaz. Hardware hedefi için vaka henüz yokken gelmiş gizleme kararı varsa vaka hemen RESOLVED olur.
     */
    @Transactional
    public boolean report(Report report) {
        boolean hardware = report.source() == ModerationSource.HARDWARE;
        if (hardware) states.lock(report.targetType(), report.targetId());
        if (jdbc.update("""
                insert into inbox_events(event_id,event_type,producer,report_id)
                values (?,?,?,?) on conflict do nothing
                """, report.eventId(), ModerationEventType.CONTENT_REPORTED.wireName(), report.source().service(),
                report.reportId()) == 0) return false;
        UUID caseId = jdbc.queryForObject("""
                insert into moderation_cases(id,source_service,target_type,target_id,target_author_id,context_id,
                                             created_at,last_reported_at)
                values (?,?,?,?,?,?,?,?)
                on conflict(source_service,target_type,target_id) do update
                set report_count=moderation_cases.report_count+1,version=moderation_cases.version+1,
                    status=case when moderation_cases.status='DISMISSED' and (not ? or ? > coalesce((
                            select max(created_at) from moderation_actions
                            where case_id=moderation_cases.id and action='DISMISS' and apply_status<>'FAILED'
                        ), '-infinity')) then 'OPEN' else moderation_cases.status end,
                    last_reported_at=greatest(moderation_cases.last_reported_at,excluded.last_reported_at)
                returning id
                """, UUID.class, UUID.randomUUID(), report.source().service(), report.targetType().name(),
                report.targetId(), report.authorId(), report.contextId(), Timestamp.from(report.occurredAt()),
                Timestamp.from(report.occurredAt()), hardware, Timestamp.from(report.reportedAt()));
        if (hardware) states.resolveIfHidden(caseId);
        return true;
    }

    public List<Case> cases(int page) {
        // failed_action: son karar teslim edilemeyip FAILED olduysa o karar; moderatör yeniden karar verebilir.
        // failure_reason: aynı kararın nedeni (deneme hakkı bitti ya da kalıcı iş kuralı reddi).
        return jdbc.query("""
                select c.*, a.action as pending_action, f.action as failed_action, f.failure_code as failure_reason
                from moderation_cases c
                left join moderation_actions a on a.case_id=c.id and a.apply_status='PENDING_APPLY'
                left join lateral (
                    select l.action, l.failure_code from (
                        select action, apply_status, failure_code from moderation_actions
                        where case_id=c.id order by created_at desc limit 1
                    ) l where l.apply_status='FAILED'
                ) f on true
                order by c.last_reported_at desc,c.id limit 20 offset ?
                """, (row, _) -> readCase(row), 20L * page);
    }

    @Transactional
    public Decision decide(UUID caseId, UUID actorId, String role, Action action, String reason) {
        Case target = jdbc.query("""
                select c.*, null as pending_action, null as failed_action, null as failure_reason
                from moderation_cases c where id=? for update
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
        return new Case(row.getObject("id", UUID.class), row.getString("source_service"), type, targetId,
                type == TargetType.POST ? targetId : null, row.getObject("target_author_id", UUID.class),
                row.getInt("report_count"), row.getString("status"), row.getString("pending_action"),
                row.getString("failed_action"), row.getString("failure_reason"),
                row.getObject("context_id", UUID.class));
    }
}
