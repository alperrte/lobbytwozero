package com.ltz.social.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.social.domain.entity.OutboxEvent;

/** {@code outbox_events} tablosu: diğer servislere gönderilecek olaylar. */
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Hesap silme: yükünde hesabın kimliği geçen tüm olaylar (her durumda). Olay yükleri yalnız kimlik taşıdığından
     * bu kayıtlar kişisel veri sayılır.
     */
    @Modifying
    @Query(value = """
            delete from outbox_events
            where payload ->> 'senderId' = :accountId or payload ->> 'receiverId' = :accountId
               or payload ->> 'userLowId' = :accountId or payload ->> 'userHighId' = :accountId
               or payload ->> 'blockerId' = :accountId or payload ->> 'blockedId' = :accountId""",
            nativeQuery = true)
    int deleteReferencing(@Param("accountId") String accountId);

    /**
     * Zamanı gelmiş bekleyen ve kurtarma bekleyen (FAILED) olayları kilitleyerek okur. {@code SKIP LOCKED}, birden
     * fazla relay örneğinin aynı olayı aynı anda almasını önler.
     */
    @Query(value = """
            select * from outbox_events
            where status in ('PENDING', 'FAILED') and next_attempt_at <= :now and event_type in (:eventTypes)
            order by next_attempt_at, id
            limit :limit
            for update skip locked""", nativeQuery = true)
    List<OutboxEvent> lockDue(@Param("now") Instant now, @Param("eventTypes") Collection<String> eventTypes,
                              @Param("limit") int limit);

    /**
     * Saklama süresi dolanlar: teslim edilmiş tüm olaylar ve teslim edilemeden eskiyen bildirim olayları. Engel ve
     * arkadaşlık olayları teslim edilene kadar silinmez (tüketici yansımaları bunlara bağlıdır).
     */
    @Modifying
    @Query(value = """
            delete from outbox_events
            where (status = 'SENT' and sent_at < :cutoff)
               or (event_type in (:notificationTypes) and occurred_at < :cutoff)""", nativeQuery = true)
    int deleteExpired(@Param("cutoff") Instant cutoff,
                      @Param("notificationTypes") Collection<String> notificationTypes);
}
