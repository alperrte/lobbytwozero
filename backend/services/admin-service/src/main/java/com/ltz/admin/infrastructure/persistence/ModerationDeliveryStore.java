package com.ltz.admin.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.DeliveryFailure;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ModerationDeliveryStore {
    /**
     * {@code sourceService} kararın teslim edileceği servis; {@code targetType} vakanın hedef türü; {@code action} HIDE,
     * RESTORE ya da DISMISS. {@code actorId}, {@code actorRole} ve {@code reason} Content'in istediği karar
     * bilgileridir (rol denetim kaydından okunur); Community ve Hardware teslimi bunları kullanmaz.
     */
    public record Pending(UUID id, UUID caseId, String sourceService, String targetType, UUID targetId, String action,
                          Instant createdAt, long version, UUID actorId, String actorRole, String reason) {
        /** Karar veren bilgisi taşımayan karar (Community ve Hardware teslimi). */
        public Pending(UUID id, UUID caseId, String sourceService, String targetType, UUID targetId, String action,
                Instant createdAt, long version) {
            this(id, caseId, sourceService, targetType, targetId, action, createdAt, version, null, null, null);
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger(ModerationDeliveryStore.class);

    private final JdbcTemplate jdbc;
    private final ModerationTargetStateStore states;
    private final int maxAttempts;

    public ModerationDeliveryStore(JdbcTemplate jdbc, ModerationTargetStateStore states,
            @Value("${ltz.admin.moderation.max-attempts:20}") int maxAttempts) {
        this.jdbc = jdbc;
        this.states = states;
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
                returning a.id,a.case_id,c.source_service,c.target_type,c.target_id,a.action,a.created_at,a.version,
                    a.actor_id,a.reason,(select l.actor_role from audit_logs l where l.request_id=a.id) as actor_role
                """, (row, _) -> new Pending(row.getObject("id", UUID.class), row.getObject("case_id", UUID.class),
                        row.getString("source_service"), row.getString("target_type"),
                        row.getObject("target_id", UUID.class), row.getString("action"),
                        row.getTimestamp("created_at").toInstant(), row.getLong("version"),
                        row.getObject("actor_id", UUID.class), row.getString("actor_role"), row.getString("reason")))
                .stream().findFirst();
    }

    /**
     * Teslim edilen kararı APPLIED yapar ve vaka durumunu karara göre günceller. Hardware hedefinde HIDE ve RESTORE
     * hedefin son görünürlük kararı olarak da kaydedilir (hardware kararı şimdi uyguladı); böylece daha önce verilmiş
     * ama gecikmeyle ulaşan {@code ModerationDecisionApplied} olayı vakayı geri çeviremez. Hardware'da DISMISS
     * uygulanırken içerik başka yoldan gizlenmişse vaka DISMISSED değil RESOLVED olur.
     */
    @Transactional
    public void applied(Pending pending) {
        boolean hardware = ModerationSource.HARDWARE.service().equals(pending.sourceService());
        // Hedef kilidi vaka kilidinden önce alınır; rapor ve karar olayı işlemleri de aynı sırayı izler (kilitlenme olmaz).
        if (hardware) states.lock(TargetType.valueOf(pending.targetType()), pending.targetId());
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
            if (hardware) syncHardwareState(pending);
        }
    }

    private void syncHardwareState(Pending pending) {
        TargetType targetType = TargetType.valueOf(pending.targetType());
        Action action = Action.valueOf(pending.action());
        if (action == Action.DISMISS) {
            states.resolveIfHidden(pending.caseId());
        } else {
            states.record(targetType, pending.targetId(), action, Instant.now());
        }
    }

    /**
     * Her claim version'ı artırır; version bu karar için yapılan deneme sayısıdır. Geçici hatada karar artan
     * beklemeyle yeniden denenir; sınır aşılırsa {@code ATTEMPTS_EXHAUSTED} nedeniyle FAILED olur.
     */
    public void defer(Pending pending) {
        if (pending.version() >= maxAttempts) {
            if (fail(pending, DeliveryFailure.ATTEMPTS_EXHAUSTED)) {
                LOG.error("Moderation decision {} for {} failed after {} attempts; the case accepts a new decision",
                        pending.id(), pending.sourceService(), pending.version());
            }
            return;
        }
        long seconds = 30L << Math.min(7L, pending.version() - 1);
        jdbc.update("""
                update moderation_actions set next_attempt_at=?
                where id=? and version=? and apply_status='PENDING_APPLY'
                """, Timestamp.from(Instant.now().plusSeconds(seconds)), pending.id(), pending.version());
    }

    /**
     * Hedef servis kararı kalıcı bir iş kuralıyla reddetti (ör. pasif ürünün incelemesi geri yüklenemez ya da Content
     * resmî duyuruda yetersiz rolü 4xx ile reddetti): yeniden denemek sonuç vermeyeceği için karar deneme hakkı
     * beklenmeden nedeniyle birlikte FAILED olur. Vaka durumu değişmez; moderatör nedeni görür ve koşul düzelince
     * yeni karar verebilir.
     */
    public void reject(Pending pending, DeliveryFailure reason) {
        if (fail(pending, reason)) {
            LOG.warn("Moderation decision {} for {} was rejected permanently ({})",
                    pending.id(), pending.sourceService(), reason);
        }
    }

    private boolean fail(Pending pending, DeliveryFailure reason) {
        return jdbc.update("""
                update moderation_actions set apply_status='FAILED',failure_code=?,version=version+1
                where id=? and version=? and apply_status='PENDING_APPLY'
                """, reason.name(), pending.id(), pending.version()) == 1;
    }
}
