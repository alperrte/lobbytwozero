package com.ltz.social.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.data.domain.Limit;

import com.ltz.social.application.port.EventDeliveryException;
import com.ltz.social.application.port.EventEnvelope;
import com.ltz.social.application.port.SocialEventPublisher;
import com.ltz.social.domain.entity.Friendship;
import com.ltz.social.domain.entity.FriendshipId;
import com.ltz.social.domain.entity.UserBlock;
import com.ltz.social.domain.entity.UserBlockId;
import com.ltz.social.domain.event.FriendshipChangedEvent;
import com.ltz.social.domain.event.SocialEvent;
import com.ltz.social.domain.event.UserBlockedEvent;
import com.ltz.social.infrastructure.persistence.repository.FriendshipRepository;
import com.ltz.social.infrastructure.persistence.repository.UserBlockRepository;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * Mevcut arkadaşlık ve engelleri user-service yansımasına (olay iletimi öncesinden kalan geçmiş ilişkiler) aktarır.
 * Outbox'a yazılmaz: yalnız user-service'e doğrudan gönderilir (community gibi diğer tüketiciler aynı engeli yeniden
 * almaz).
 * <p>
 * Tekrar çalıştırmak güvenlidir: her olay ilişkinin gerçek {@code created_at} zamanını taşır ve olay kimliği ilişkiden
 * türetilir. user-service yansıması yalnız daha yeni zamanlı olayı uygular; bu yüzden sonradan gelen bir kaldırma ya da
 * yeniden ekleme olayı aktarımla ezilmez, aynı aktarım ikinci kez çalışınca hiçbir şeyi değiştirmez. Kaldırılmış
 * ilişkiler
 * Social'da silindiği için aktarılmaz (kaldırma olayı zaten outbox ile iletilmiş olmalıdır).
 */
@Slf4j
public class UserProjectionBackfill {

    /**
     * Gönderilen ilişki sayıları; {@code complete} false ise teslim hatasıyla yarıda kesildi (tekrar çalıştırılabilir).
     */
    public record Result(int friendships, int blocks, boolean complete) {
    }

    private static final UUID NIL = new UUID(0L, 0L);
    private static final String PRODUCER = "social-service";

    private final FriendshipRepository friendships;
    private final UserBlockRepository blocks;
    private final SocialEventPublisher userPublisher;
    private final ObjectMapper objectMapper;
    private final int batchSize;

    public UserProjectionBackfill(FriendshipRepository friendships, UserBlockRepository blocks,
                                  SocialEventPublisher userPublisher, ObjectMapper objectMapper, int batchSize) {
        this.friendships = friendships;
        this.blocks = blocks;
        this.userPublisher = userPublisher;
        this.objectMapper = objectMapper;
        this.batchSize = batchSize;
    }

    /** Servis kimliği tanımlı mı; değilse yeniden denemek sonucu değiştirmez. */
    public boolean isConfigured() {
        return userPublisher.isReady();
    }

    /** Aktarımı bir kez çalıştırır. Teslim hatasında durur ve o ana kadarki sayıları döner. */
    public Result run() {
        if (!isConfigured()) {
            log.warn("User projection backfill skipped: service identity is not configured");
            return new Result(0, 0, false);
        }
        AtomicInteger sentFriendships = new AtomicInteger();
        AtomicInteger sentBlocks = new AtomicInteger();
        boolean complete = true;
        try {
            sendFriendships(sentFriendships);
            sendBlocks(sentBlocks);
            log.info("User projection backfill finished: friendships={}, blocks={}", sentFriendships, sentBlocks);
        } catch (EventDeliveryException exception) {
            complete = false;
            log.warn("User projection backfill stopped after friendships={}, blocks={}: {}", sentFriendships,
                    sentBlocks, exception.getMessage());
        }
        return new Result(sentFriendships.get(), sentBlocks.get(), complete);
    }

    /** Tüm arkadaşlıkları anahtar sırasıyla, {@code batchSize}'lık gruplar halinde gönderir. */
    private void sendFriendships(AtomicInteger sent) {
        List<Friendship> page = friendships.findBatchAfter(NIL, NIL, Limit.of(batchSize));
        while (!page.isEmpty()) {
            for (Friendship friendship : page) {
                FriendshipId id = friendship.getId();
                send(FriendshipChangedEvent.of(id.getUserLowId(), id.getUserHighId(),
                        FriendshipChangedEvent.Change.ADDED), friendship.getCreatedAt());
                sent.incrementAndGet();
            }
            FriendshipId last = page.get(page.size() - 1).getId();
            page = friendships.findBatchAfter(last.getUserLowId(), last.getUserHighId(), Limit.of(batchSize));
        }
    }

    /** Tüm engelleri aynı biçimde gönderir. */
    private void sendBlocks(AtomicInteger sent) {
        List<UserBlock> page = blocks.findBatchAfter(NIL, NIL, Limit.of(batchSize));
        while (!page.isEmpty()) {
            for (UserBlock block : page) {
                UserBlockId id = block.getId();
                send(new UserBlockedEvent(id.getBlockerId(), id.getBlockedId()), block.getCreatedAt());
                sent.incrementAndGet();
            }
            UserBlockId last = page.get(page.size() - 1).getId();
            page = blocks.findBatchAfter(last.getBlockerId(), last.getBlockedId(), Limit.of(batchSize));
        }
    }

    /** Bir ilişkiyi olay zarfına koyup user-service'e gönderir. */
    private void send(SocialEvent event, Instant occurredAt) {
        // Kararlı kimlik: aynı ilişki ve zaman için aynı olay (tüketici tekilleştirir);
        // yeniden kurulan ilişki farklı zamanla farklı kimlik alır.
        UUID eventId = UUID.nameUUIDFromBytes(
                ("projection-backfill|" + event.eventType() + "|" + event.aggregateId() + "|" + occurredAt)
                        .getBytes(StandardCharsets.UTF_8));
        userPublisher.publish(new EventEnvelope(eventId, event.eventType(), event.eventVersion(), occurredAt, PRODUCER,
                event.aggregateId(), objectMapper.writeValueAsString(event)));
    }
}
