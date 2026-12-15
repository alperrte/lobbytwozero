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
 * son etkinlikten eskiye, keyset sayfalamayla listelenir; sabitlenenler ilk sayfanın başında ayrıca döner. Bir sayfa
 * sabit sayıda sorguyla kurulur (N+1 yok): sohbetler,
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

    /** Tüm sohbetlerdeki toplam okunmamış mesaj (navbar rozeti). */
    @Transactional(readOnly = true)
    public long unreadTotal(UUID userId) {
        return members.countUnreadTotal(userId);
    }

    /** Bir listeleme için toplu okunan veriler; sohbet başına ayrı sorgu atılmaz. */
    private record PageData(Map<UUID, ConversationMember> memberships, Map<UUID, UUID> peers,
                            Map<UUID, Long> memberCounts, Map<UUID, Long> unread,
                            Map<UUID, MessageView> lastMessages) {
    }

    /**
     * Sohbet listesi, son hareketi en yeni olan önce. Sabit sohbetler yalnız ilk sayfanın başında döner; imleç sabit
     * olmayanlar üzerinde ilerler.
     */
    @Transactional(readOnly = true)
    public ConversationPageView list(UUID userId, Integer limit, String cursor) {
        int size = PageSizes.resolve(limit, properties.defaultConversationPageSize(),
                properties.maxConversationPageSize());
        List<Conversation> rows = fetchUnpinned(userId, cursor, size + 1);
        List<Conversation> unpinned = rows.stream().limit(size).toList();
        List<Conversation> page = cursor == null
                ? Stream.concat(conversations.findPinnedOf(userId).stream(), unpinned.stream()).toList()
                : unpinned;
        if (page.isEmpty()) {
            return new ConversationPageView(List.of(), null);
        }
        PageData data = load(userId, page);
        // Sayfa sorgusu ile üyelik sorgusu arasında ayrılan üyeliğin satırı atlanır.
        List<ConversationSummaryView> items = page.stream()
                .filter(conversation -> data.memberships().containsKey(conversation.getId()))
                .map(conversation -> summary(conversation, data))
                .toList();
        String nextCursor = rows.size() > size ? cursorAfter(unpinned.getLast()) : null;
        return new ConversationPageView(items, nextCursor);
    }

    /** Sabit olmayan sohbetler; {@code count} sonraki sayfa olup olmadığını anlamak için bir fazladır. */
    private List<Conversation> fetchUnpinned(UUID userId, String cursor, int count) {
        Limit fetch = Limit.of(count);
        if (cursor == null) {
            return conversations.findFirstPageOf(userId, fetch);
        }
        ActivityCursor after = ActivityCursor.decode(cursor);
        return conversations.findPageOfAfter(userId, after.activityAt(), after.id(), fetch);
    }

    private static String cursorAfter(Conversation last) {
        return new ActivityCursor(last.getLastActivityAt(), last.getId()).encode();
    }

    private PageData load(UUID userId, List<Conversation> page) {
        List<UUID> ids = page.stream().map(Conversation::getId).toList();
        Map<UUID, ConversationMember> memberships = members.findActiveOf(userId, ids).stream()
                .collect(Collectors.toMap(member -> member.getId().getConversationId(), Function.identity()));
        Map<UUID, Long> unread = counts(members.countUnread(userId, ids));
        Map<UUID, Long> memberCounts = counts(members.countActive(ids));
        return new PageData(memberships, peersOf(userId, page), memberCounts, unread,
                lastMessagesOf(userId, page, memberships));
    }

    /** Birebir sohbetlerde karşı taraf. */
    private Map<UUID, UUID> peersOf(UUID userId, List<Conversation> page) {
        List<UUID> directIds = page.stream().filter(conversation -> !conversation.isGroup())
                .map(Conversation::getId).toList();
        if (directIds.isEmpty()) {
            return Map.of();
        }
        return members.findActiveOthers(directIds, userId).stream()
                .collect(Collectors.toMap(member -> member.getId().getConversationId(), ConversationMember::getUserId,
                        (first, second) -> first));
    }

    /** Her sohbette kullanıcının görebildiği son mesaj. */
    private Map<UUID, MessageView> lastMessagesOf(UUID userId, List<Conversation> page,
                                                  Map<UUID, ConversationMember> memberships) {
        List<UUID> ids = page.stream().map(Conversation::getId).toList();
        Map<UUID, Message> lastMessages = messages.findLastVisibleMessages(userId, ids).stream()
                .collect(Collectors.toMap(Message::getConversationId, Function.identity()));

        // Okundu durumu (MSG-11) yalnız son mesajı kullanıcıya ait sohbetlerde hesaplanır; üyeler tek sorguyla çekilir.
        List<UUID> ownLastIds = ids.stream()
                .filter(id -> isOwnVisibleLast(lastMessages.get(id), memberships.get(id), userId)).toList();
        Map<UUID, List<ConversationMember>> activeMembers = ownLastIds.isEmpty() ? Map.of()
                : members.findActiveMembersOf(ownLastIds).stream()
                        .collect(Collectors.groupingBy(member -> member.getId().getConversationId()));

        List<MessageView> lasts = ids.stream()
                .filter(memberships::containsKey)
                .map(id -> visibleLast(lastMessages.get(id), memberships.get(id), userId,
                        activeMembers.getOrDefault(id, List.of())))
                .filter(Objects::nonNull)
                .toList();
        return views.decorate(userId, memberships, lasts).stream()
                .collect(Collectors.toMap(MessageView::conversationId, Function.identity()));
    }

    private static ConversationSummaryView summary(Conversation conversation, PageData data) {
        UUID id = conversation.getId();
        ConversationMember me = data.memberships().get(id);
        return new ConversationSummaryView(id, conversation.getType(), conversation.getTitle(), data.peers().get(id),
                data.memberCounts().getOrDefault(id, 0L), me.getRole(), conversation.getLastActivityAt(),
                data.lastMessages().get(id), data.unread().getOrDefault(id, 0L), me.isPinned(), me.isMuted());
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
