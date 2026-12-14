package com.ltz.messaging.application.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.messaging.domain.entity.Conversation;
import com.ltz.messaging.domain.entity.ConversationMember;
import com.ltz.messaging.domain.entity.Message;
import com.ltz.messaging.infrastructure.config.MessageProperties;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationMemberRepository;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationRepository;
import com.ltz.messaging.infrastructure.persistence.repository.MessageRepository;

import lombok.RequiredArgsConstructor;

/**
 * Sohbet listesi (MSG-08) ve sohbet başına okunmamış sayısı (MSG-13). Yalnız kullanıcının aktif üyesi olduğu sohbetler,
 * son etkinlikten eskiye, keyset sayfalamayla listelenir; sabitlenenler ilk sayfanın başında ayrıca döner. Bir sayfa sabit sayıda sorguyla kurulur (N+1 yok): sohbetler,
 * üyelikler, son mesajlar, okunmamış sayıları, üye sayıları, birebir karşı taraflar ve (son mesajı kullanıcıya ait
 * sohbetler için) okundu durumunun aktif üyeleri; son mesajı görsel olan sohbetlerin görsel bilgisi de tek sorguyla
 * eklenir (MSG-17).
 */
@Service
@RequiredArgsConstructor
public class ConversationListService {

    private final ConversationRepository conversations;
    private final ConversationMemberRepository members;
    private final MessageRepository messages;
    private final MessageViews views;
    private final MessageProperties properties;

    @Transactional(readOnly = true)
    public long unreadTotal(UUID userId) {
        return members.countUnreadTotal(userId);
    }

    @Transactional(readOnly = true)
    public ConversationPageView list(UUID userId, Integer limit, String cursor) {
        int size = PageSizes.resolve(limit, properties.defaultConversationPageSize(),
                properties.maxConversationPageSize());
        Limit fetch = Limit.of(size + 1);
        List<Conversation> rows;
        if (cursor == null) {
            rows = conversations.findFirstPageOf(userId, fetch);
        } else {
            ActivityCursor after = ActivityCursor.decode(cursor);
            rows = conversations.findPageOfAfter(userId, after.activityAt(), after.id(), fetch);
        }
        List<Conversation> unpinned = rows.stream().limit(size).toList();
        // Sabit sohbetler yalnız ilk sayfanın başında döner; imleç sabit olmayanlar üzerinde ilerler.
        List<Conversation> page = cursor == null
                ? Stream.concat(conversations.findPinnedOf(userId).stream(), unpinned.stream()).toList()
                : unpinned;
        if (page.isEmpty()) {
            return new ConversationPageView(List.of(), null);
        }
        List<UUID> ids = page.stream().map(Conversation::getId).toList();
        Map<UUID, ConversationMember> memberships = members.findActiveOf(userId, ids).stream()
                .collect(Collectors.toMap(member -> member.getId().getConversationId(), Function.identity()));
        Map<UUID, Message> lastMessages = messages.findLastVisibleMessages(userId, ids).stream()
                .collect(Collectors.toMap(Message::getConversationId, Function.identity()));
        Map<UUID, Long> unread = counts(members.countUnread(userId, ids));
        Map<UUID, Long> memberCounts = counts(members.countActive(ids));
        List<UUID> directIds = page.stream().filter(conversation -> !conversation.isGroup())
                .map(Conversation::getId).toList();
        Map<UUID, UUID> peers = directIds.isEmpty() ? Map.of() : members.findActiveOthers(directIds, userId).stream()
                .collect(Collectors.toMap(member -> member.getId().getConversationId(), ConversationMember::getUserId,
                        (first, second) -> first));

        // Okundu durumu (MSG-11) yalnız son mesajı kullanıcıya ait sohbetlerde hesaplanır; üyeler tek sorguyla çekilir.
        List<UUID> ownLastIds = page.stream().map(Conversation::getId)
                .filter(id -> isOwnVisibleLast(lastMessages.get(id), memberships.get(id), userId)).toList();
        Map<UUID, List<ConversationMember>> activeMembers = ownLastIds.isEmpty() ? Map.of()
                : members.findActiveMembersOf(ownLastIds).stream()
                        .collect(Collectors.groupingBy(member -> member.getId().getConversationId()));

        Map<UUID, MessageView> visibleLasts = views.decorate(userId, memberships, page.stream()
                        .filter(conversation -> memberships.containsKey(conversation.getId()))
                        .map(conversation -> visibleLast(lastMessages.get(conversation.getId()),
                                memberships.get(conversation.getId()), userId,
                                activeMembers.getOrDefault(conversation.getId(), List.of())))
                        .filter(Objects::nonNull)
                        .toList())
                .stream()
                .collect(Collectors.toMap(MessageView::conversationId, Function.identity()));

        // Sayfa sorgusu ile üyelik sorgusu arasında ayrılan üyeliğin satırı atlanır.
        List<ConversationSummaryView> items = page.stream()
                .filter(conversation -> memberships.containsKey(conversation.getId()))
                .map(conversation -> new ConversationSummaryView(conversation.getId(), conversation.getType(),
                        conversation.getTitle(), peers.get(conversation.getId()),
                        memberCounts.getOrDefault(conversation.getId(), 0L),
                        memberships.get(conversation.getId()).getRole(), conversation.getLastActivityAt(),
                        visibleLasts.get(conversation.getId()), unread.getOrDefault(conversation.getId(), 0L),
                        memberships.get(conversation.getId()).isPinned(),
                        memberships.get(conversation.getId()).isMuted()))
                .toList();
        String nextCursor = rows.size() > size
                ? new ActivityCursor(unpinned.getLast().getLastActivityAt(), unpinned.getLast().getId()).encode()
                : null;
        return new ConversationPageView(items, nextCursor);
    }

    /** Üyenin görebildiği son mesaj; kendi mesajıysa okundu durumuyla. Göremiyorsa {@code null}. */
    private static MessageView visibleLast(Message last, ConversationMember membership, UUID userId,
                                           List<ConversationMember> activeMembers) {
        if (last == null || !membership.canSee(last.getSeq())) {
            return null;
        }
        MessageView view = MessageView.of(last);
        if (!last.getSenderId().equals(userId)) {
            return view;
        }
        long watermark = ReadWatermark.of(userId, activeMembers);
        return view.withReadStatus(ReadWatermark.status(last.getSeq(), watermark));
    }

    private static boolean isOwnVisibleLast(Message last, ConversationMember membership, UUID userId) {
        return last != null && membership != null && membership.canSee(last.getSeq())
                && last.getSenderId().equals(userId);
    }

    private static Map<UUID, Long> counts(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));
    }
}
