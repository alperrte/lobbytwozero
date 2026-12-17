package com.ltz.messaging.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.messaging.application.port.MessageStreamPort;
import com.ltz.messaging.domain.entity.ConversationMember;
import com.ltz.messaging.domain.entity.HiddenMessageId;
import com.ltz.messaging.domain.entity.Message;
import com.ltz.messaging.domain.exception.MessagingErrorCode;
import com.ltz.messaging.domain.exception.MessagingException;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationMemberRepository;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationRepository;
import com.ltz.messaging.infrastructure.persistence.repository.HiddenMessageRepository;
import com.ltz.messaging.infrastructure.persistence.repository.MessageRepository;

import lombok.RequiredArgsConstructor;

/**
 * Mesaj sabitleme: sohbetin her aktif üyesi sabitler ve kaldırır, sabit mesajları herkes görür. Sohbet başına en fazla
 * {@value #MAX_PINNED}; yenisi gelince en eski sabitlenen düşer. Sohbet satırı kilitlenerek sıraya konur. Üye yalnız
 * görebildiği mesajları görür (katılma sınırı, benden sil).
 */
@Service
@RequiredArgsConstructor
public class MessagePinService {

    static final int MAX_PINNED = 3;

    private final ConversationAccessPolicy access;
    private final VisibleMessages visible;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final HiddenMessageRepository hidden;
    private final ConversationMemberRepository members;
    private final MessageViews views;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** Mesajı sabitler; sınır doluysa en eski sabit düşer. */
    @Transactional
    public void pin(UUID user, UUID conversationId, UUID messageId) {
        ConversationMember member = lockConversation(user, conversationId);
        Message message = VisibleMessages.requireNotDeleted(visible.check(member,
                messages.findByIdAndConversationIdForUpdate(messageId, conversationId).orElse(null)));
        if (message.isPinned()) {
            return;
        }
        List<Message> pinned = messages.findPinned(conversationId);
        pinned.stream().limit(Math.max(0, pinned.size() - MAX_PINNED + 1)).forEach(Message::unpin);
        message.pin(user, Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        publish(conversationId);
    }

    /** Mesaj sabitini kaldırır. */
    @Transactional
    public void unpin(UUID user, UUID conversationId, UUID messageId) {
        ConversationMember member = lockConversation(user, conversationId);
        Message message = visible.require(member, messageId);
        if (message.isPinned()) {
            message.unpin();
            publish(conversationId);
        }
    }

    /** İsteyenin görebildiği sabit mesajlar, en son sabitlenen önce. */
    @Transactional(readOnly = true)
    public PinnedMessagesView list(UUID viewer, UUID conversationId) {
        ConversationMember member = access.requireMember(conversationId, viewer);
        List<Message> pinned = messages.findPinned(conversationId).reversed().stream()
                .filter(message -> member.canSee(message.getSeq()) && !isHidden(viewer, message))
                .toList();
        List<PinnedMessagesView.Mark> marks = pinned.stream()
                .map(message -> new PinnedMessagesView.Mark(message.getId(), message.getPinnedBy(),
                        message.getPinnedAt()))
                .toList();
        return new PinnedMessagesView(views.decorate(viewer, Map.of(conversationId, member),
                pinned.stream().map(MessageView::of).toList()), marks);
    }

    /** Sabit sayısı yarışını önlemek için sohbet satırını kilitler; kilitten sonra üyelik yeniden denetlenir. */
    private ConversationMember lockConversation(UUID user, UUID conversationId) {
        access.requireMember(conversationId, user);
        conversations.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new MessagingException(MessagingErrorCode.CONVERSATION_NOT_FOUND));
        return access.requireMember(conversationId, user);
    }

    private boolean isHidden(UUID viewer, Message message) {
        return hidden.existsById(new HiddenMessageId(viewer, message.getId()));
    }

    /** Tüm aktif üyelere "sabitler değişti" olayı. */
    private void publish(UUID conversationId) {
        PinsEventView payload = new PinsEventView(conversationId);
        Map<UUID, Object> recipients = new LinkedHashMap<>();
        members.findActiveMembers(conversationId)
                .forEach(recipient -> recipients.put(recipient.getUserId(), payload));
        events.publishEvent(new MessageChanged(MessageStreamPort.PINS_EVENT, recipients));
    }
}
