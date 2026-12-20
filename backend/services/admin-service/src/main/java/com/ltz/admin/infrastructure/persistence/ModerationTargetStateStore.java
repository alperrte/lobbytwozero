package com.ltz.admin.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Hardware hedeflerinin bilinen son görünürlük kararı ({@code moderation_target_states}). Vaka, hedefin hardware'daki
 * gerçek durumunu bu kayıttan izler: vaka henüz yokken gelen karar kaybolmaz, rapor vakayı açtığında uygulanır.
 * Olaylar farklı sırada ulaşırsa {@code decided_at}'i daha yeni olan karar kazanır; böylece nihai durum varış
 * sırasından bağımsızdır. Tüm metotlar çağıranın işlemi içinde çalışır.
 */
@Repository
@RequiredArgsConstructor
public class ModerationTargetStateStore {
    private static final String SOURCE = ModerationSource.HARDWARE.service();

    private final JdbcTemplate jdbc;

    /**
     * Aynı hedefe ait vaka ve karar işlemlerini işlem sonuna kadar sıraya sokar. Rapor ile karar olayı eşzamanlı
     * gelirse biri diğerinin kaydını görmeden işlem bitiremez; kilit anahtarı yalnız hedef kimliğinden türetilir.
     */
    public void lock(TargetType targetType, UUID targetId) {
        jdbc.queryForList("select pg_advisory_xact_lock(hashtextextended(?, 165))",
                SOURCE + ":" + targetType.name() + ":" + targetId);
    }

    /**
     * Kararı kaydeder ve kayıtlı karardan daha yeniyse {@code true} döner. Eşit ya da daha eski zamanlı karar
     * (gecikmeyle ulaşan eski olay) kaydı değiştirmez ve {@code false} döner.
     */
    public boolean record(TargetType targetType, UUID targetId, Action action, Instant decidedAt) {
        return jdbc.update("""
                insert into moderation_target_states(id,source_service,target_type,target_id,action,decided_at)
                values (?,?,?,?,?,?)
                on conflict (source_service,target_type,target_id) do update
                set action=excluded.action,decided_at=excluded.decided_at,updated_at=now(),
                    version=moderation_target_states.version+1
                where excluded.decided_at > moderation_target_states.decided_at
                """, UUID.randomUUID(), SOURCE, targetType.name(), targetId, action.name(),
                Timestamp.from(decidedAt)) == 1;
    }

    /**
     * Hedefin son bilinen kararı HIDE ise, bekleyen admin kararı olmayan OPEN ya da DISMISSED vakayı RESOLVED yapar:
     * içerik hardware'da gizliyken vaka açık görünmemelidir. Bekleyen karar varsa, karar uygulandığında aynı kontrol
     * yeniden yapılır.
     */
    public void resolveIfHidden(UUID caseId) {
        jdbc.update("""
                update moderation_cases c set status='RESOLVED',version=c.version+1
                where c.id=? and c.status in ('OPEN','DISMISSED')
                  and exists(select 1 from moderation_target_states s
                             where s.source_service=c.source_service and s.target_type=c.target_type
                               and s.target_id=c.target_id and s.action='HIDE')
                  and not exists(select 1 from moderation_actions a
                                 where a.case_id=c.id and a.apply_status='PENDING_APPLY')
                """, caseId);
    }
}
