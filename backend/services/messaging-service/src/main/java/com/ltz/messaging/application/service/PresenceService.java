package com.ltz.messaging.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.ltz.messaging.application.port.BlockCheckPort;
import com.ltz.messaging.application.port.BlockCheckUnavailableException;
import com.ltz.messaging.application.port.FriendCheckPort;
import com.ltz.messaging.application.port.FriendCheckUnavailableException;
import com.ltz.messaging.application.port.MessageStreamPort;
import com.ltz.messaging.domain.entity.ConversationMember;
import com.ltz.messaging.domain.exception.MessagingErrorCode;
import com.ltz.messaging.domain.exception.MessagingException;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationMemberRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Çevrimiçi durumu ve "yazıyor" sinyali. Sohbette aktif üyelere, arkadaş listesinde arkadaşlara görünür; iki kişi
 * arasında herhangi yönde engel varsa birbirlerini görmezler. Engel durumu öğrenilemezse hiçbir şey gösterilmez
 * (fail-closed, hata üretmeden: bunlar yardımcı bilgidir). Network çağrısı sırasında DB transaction'ı açık tutulmaz.
 */
@Slf4j
@Service
public class PresenceService {

    /** İstemci sohbet başına en çok 3 sn'de bir sinyal yollar. */
    private static final int TYPING_PER_MINUTE = 60;

    private final ConversationAccessPolicy access;
    private final ConversationMemberRepository members;
    private final BlockCheckPort blocks;
    private final FriendCheckPort friends;
    private final PresenceTracker tracker;
    private final MessageStreamPort streams;
    private final FixedWindowRateLimiter typingLimiter;

    public PresenceService(ConversationAccessPolicy access, ConversationMemberRepository members,
                           BlockCheckPort blocks, PresenceTracker tracker, MessageStreamPort streams,
                           JdbcTemplate jdbc, Clock clock, FriendCheckPort friends) {
        this.friends = friends;
        this.access = access;
        this.members = members;
        this.blocks = blocks;
        this.tracker = tracker;
        this.streams = streams;
        this.typingLimiter = new FixedWindowRateLimiter("typing", () -> TYPING_PER_MINUTE, jdbc, clock);
    }

    /** Sohbetin, şu an çevrimiçi olan diğer üyeleri. */
    public List<UUID> onlineMembers(UUID viewer, UUID conversationId) {
        tracker.seen(viewer);
        List<UUID> online = otherMembers(viewer, conversationId).stream().filter(tracker::isOnline).toList();
        return visibleTo(viewer, online);
    }

    /** Sorulanlardan şu an çevrimiçi olan arkadaşlar. Arkadaşlık öğrenilemezse "çevrimdışı" denmez, hata döner. */
    public List<UUID> onlineFriends(UUID viewer, List<UUID> userIds) {
        tracker.seen(viewer);
        List<UUID> online = userIds.stream()
                .distinct()
                .filter(other -> !other.equals(viewer) && tracker.isOnline(other))
                .toList();
        if (online.isEmpty()) {
            return online;
        }
        try {
            Set<UUID> known = friends.friendsAmong(viewer, online);
            return online.stream().filter(known::contains).toList();
        } catch (FriendCheckUnavailableException exception) {
            throw new MessagingException(MessagingErrorCode.PRESENCE_UNAVAILABLE, exception);
        }
    }

    /** "Yazıyor" sinyalini engel olmayan diğer üyelere iletir; sık gönderilirse reddedilir. */
    public void typing(UUID actor, UUID conversationId) {
        List<UUID> others = otherMembers(actor, conversationId);
        if (!typingLimiter.tryAcquire(actor)) {
            throw new MessagingException(MessagingErrorCode.TOO_MANY_TYPING_SIGNALS);
        }
        tracker.seen(actor);
        TypingEventView payload = new TypingEventView(conversationId, actor);
        Map<UUID, TypingEventView> recipients = visibleTo(actor, others).stream()
                .collect(Collectors.toMap(userId -> userId, userId -> payload));
        if (!recipients.isEmpty()) {
            streams.publishEvent(MessageStreamPort.TYPING_EVENT, recipients);
        }
    }

    @Scheduled(fixedDelay = 60_000)
    public void evictExpired() {
        typingLimiter.evictExpired();
    }

    private List<UUID> otherMembers(UUID userId, UUID conversationId) {
        access.requireMember(conversationId, userId);
        return members.findActiveMembers(conversationId).stream()
                .map(ConversationMember::getUserId)
                .filter(other -> !other.equals(userId))
                .toList();
    }

    /** Aralarında engel olmayanlar; engel sorgulanamıyorsa hiç kimse (durum sızdırılmaz). */
    private List<UUID> visibleTo(UUID userId, List<UUID> others) {
        if (others.isEmpty()) {
            return others;
        }
        try {
            Set<UUID> blocked = blocks.blockedAmong(userId, others);
            return others.stream().filter(other -> !blocked.contains(other)).toList();
        } catch (BlockCheckUnavailableException exception) {
            log.debug("Block check unavailable, presence hidden: {}", exception.getMessage());
            return List.of();
        }
    }
}
