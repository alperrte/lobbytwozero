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
import com.ltz.messaging.infrastructure.persistence.repository.ConversationRepository;

import lombok.RequiredArgsConstructor;

/** Sohbet ayarları: sessize alma ve sohbeti silme. Yalnız isteyen üyeyi etkiler; hepsi idempotenttir. */
@Service
@RequiredArgsConstructor
public class ConversationSettingsService {

    private final ConversationAccessPolicy access;
    private final ConversationRepository conversations;
    private final Clock clock;

    /** Bu sohbetin bildirimlerini kapatır. */
    @Transactional
    public void mute(UUID user, UUID conversationId) {
        access.requireMember(conversationId, user).mute(now());
    }

    /** Bildirimleri yeniden açar. */
    @Transactional
    public void unmute(UUID user, UUID conversationId) {
        access.requireMember(conversationId, user).unmute();
    }

    /** Sohbet satırı kilitlenir: eşzamanlı gönderilen mesaj ya silinenlerin içinde kalır ya da sohbeti geri getirir. */
    @Transactional
    public void clear(UUID user, UUID conversationId) {
        long nextSeq = conversations.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new MessagingException(MessagingErrorCode.CONVERSATION_NOT_FOUND))
                .nextMessageSeq();
        ConversationMember member = access.requireMember(conversationId, user);
        member.clear(nextSeq, now());
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
