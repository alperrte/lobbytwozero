package com.ltz.messaging.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.messaging.domain.entity.ConversationMember;
import com.ltz.messaging.domain.exception.MessagingErrorCode;
import com.ltz.messaging.domain.exception.MessagingException;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationMemberRepository;
import com.ltz.messaging.infrastructure.persistence.repository.ConversationPinLock;

import lombok.RequiredArgsConstructor;

/**
 * Sohbet sabitleme: yalnız isteyenin kendi listesini etkiler, en fazla {@value #MAX_PINNED} sohbet. İki yönde de
 * idempotenttir.
 */
@Service
@RequiredArgsConstructor
public class ConversationPinService {

    static final int MAX_PINNED = 3;

    private final ConversationAccessPolicy access;
    private final ConversationMemberRepository members;
    private final ConversationPinLock lock;
    private final Clock clock;

    /** Sohbeti sabitler; sabit sohbet sayısı sınırlıdır. */
    @Transactional
    public void pin(UUID user, UUID conversationId) {
        lock.acquire(user);
        ConversationMember member = access.requireMember(conversationId, user);
        if (member.isPinned()) {
            return;
        }
        if (members.countPinned(user) >= MAX_PINNED) {
            throw new MessagingException(MessagingErrorCode.PINNED_CONVERSATION_LIMIT_REACHED);
        }
        member.pin(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }

    /** Sabiti kaldırır. */
    @Transactional
    public void unpin(UUID user, UUID conversationId) {
        access.requireMember(conversationId, user).unpin();
    }
}
