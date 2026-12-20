package com.ltz.admin.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ModerationDeliveryStore {
    /**
     * {@code targetType} POST, COMMENT (Community) ya da NEWS, NEWS_COMMENT (Content); {@code action} HIDE, RESTORE ya da
     * DISMISS. {@code sourceService} kararın gideceği servis; {@code actorId}, {@code actorRole} ve {@code reason} Content'in
     * istediği karar bilgileridir (rol denetim kaydından okunur).
     */
    public record Pending(UUID id, UUID caseId, String targetType, UUID targetId, String action, Instant createdAt,
                          long version, String sourceService, UUID actorId, String actorRole, String reason) {
        /** Community kararı (karar veren bilgisi gönderilmez). */
        public Pending(UUID id, UUID caseId, String targetType, UUID targetId, String action, Instant createdAt,
                long version) {
            this(id, caseId, targetType, targetId, action, createdAt, version, "community-service", null, null, null);
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger(ModerationDeliveryStore.class);

    private final JdbcTemplate jdbc;
    private final int maxAttempts;

    public ModerationDeliveryStore(JdbcTemplate jdbc,
            @Value("${ltz.admin.moderation.max-attempts:20}") int maxAttempts) {
        this.jdbc = jdbc;
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    /** Teslim edilmeyi bekleyen ve zamanı gelmiş en az bir karar var mı (sır eksikliği uyarısı için). */
    public boolean hasDue() {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from moderation_actions
                              where apply_status='PENDING_APPLY' and next_attempt_at<=now())
                """, Boolean.class));
    }

    @Transactional
    public Optional<Pending> claim() {
        return jdbc.query("""
                with candidate as (
                    select id from moderation_actions
                    where apply_status='PENDING_APPLY' and next_attempt_at<=now()
                    order by next_attempt_at,id limit 1 for update skip locked
                )
                update moderation_actions a set next_attempt_at=now()+interval '1 minute',version=a.version+1
                from candidate, moderation_cases c
                where a.id=candidate.id and c.id=a.case_id
                returning a.id,a.case_id,c.target_type,c.target_id,a.action,a.created_at,a.version,c.source_service,
                    a.actor_id,a.reason,(select l.actor_role from audit_logs l where l.request_id=a.id) as actor_role
                """, (row, _) -> new Pending(row.getObject("id", UUID.class), row.getObject("case_id", UUID.class),
                        row.getString("target_type"), row.getObject("target_id", UUID.class), row.getString("action"),
                        row.getTimestamp("created_at").toInstant(), row.getLong("version"), row.getString("source_service"),
                        row.getObject("actor_id", UUID.class), row.getString("actor_role"), row.getString("reason")))
                .stream().findFirst();
    }

    @Transactional
    public void applied(Pending pending) {
        // Serialize with moderator requests, which lock the case before checking for pending actions.
        jdbc.queryForObject("select id from moderation_cases where id=? for update", UUID.class, pending.caseId());
        if (jdbc.update("""
                update moderation_actions set apply_status='APPLIED',version=version+1
                where id=? and version=? and apply_status='PENDING_APPLY'
                """, pending.id(), pending.version()) == 1) {
            String status = switch (pending.action()) {
                case "HIDE" -> "RESOLVED";
                case "DISMISS" -> "DISMISSED";
                default -> "OPEN";
            };
            jdbc.update("update moderation_cases set status=?,version=version+1 where id=?", status, pending.caseId());
        }
    }

    /**
     * Alıcı kararı kalıcı olarak reddetti (ör. Content 4xx: resmî duyuruda yetersiz rol): yeniden denenmez, karar FAILED olur
     * ve vaka yeni karar kabul eder.
     */
    public void reject(Pending pending) {
        if (jdbc.update("""
                update moderation_actions set apply_status='FAILED',version=version+1
                where id=? and version=? and apply_status='PENDING_APPLY'
                """, pending.id(), pending.version()) == 1) {
            LOG.warn("Moderation decision {} was rejected by {}; the case accepts a new decision", pending.id(),
                    pending.sourceService());
        }
    }

    /** Her claim version'ı artırır; version bu karar için yapılan deneme sayısıdır. Sınır aşılırsa karar FAILED olur. */
    public void defer(Pending pending) {
        if (pending.version() >= maxAttempts) {
            if (jdbc.update("""
                    update moderation_actions set apply_status='FAILED',version=version+1
                    where id=? and version=? and apply_status='PENDING_APPLY'
                    """, pending.id(), pending.version()) == 1) {
                LOG.error("Community moderation decision {} failed after {} attempts; the case accepts a new decision",
                        pending.id(), pending.version());
            }
            return;
        }
        long seconds = 30L << Math.min(7L, pending.version() - 1);
        jdbc.update("""
                update moderation_actions set next_attempt_at=?
                where id=? and version=? and apply_status='PENDING_APPLY'
                """, Timestamp.from(Instant.now().plusSeconds(seconds)), pending.id(), pending.version());
    }
}
