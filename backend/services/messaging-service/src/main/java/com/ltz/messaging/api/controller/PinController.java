package com.ltz.messaging.api.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.messaging.api.dto.response.PinnedMessagesResponse;
import com.ltz.messaging.application.service.ConversationPinService;
import com.ltz.messaging.application.service.MessagePinService;

import lombok.RequiredArgsConstructor;

/** Sohbet sabitleme (kişiye özel) ve mesaj sabitleme (sohbete ortak). Tüm uçlar kimlik ister. */
@RestController
@RequiredArgsConstructor
public class PinController {

    private final ConversationPinService conversationPins;
    private final MessagePinService messagePins;

    /** Sohbeti listenin başına sabitler (yalnız kendin için). */
    @PutMapping(MessagingApiPaths.CONVERSATION_PIN)
    public ResponseEntity<Void> pinConversation(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        conversationPins.pin(AuthenticatedUser.id(jwt), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sohbet sabitini kaldırır. */
    @DeleteMapping(MessagingApiPaths.CONVERSATION_PIN)
    public ResponseEntity<Void> unpinConversation(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable UUID conversationId) {
        conversationPins.unpin(AuthenticatedUser.id(jwt), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sohbette sabitlenmiş mesajlar. */
    @GetMapping(MessagingApiPaths.PINNED_MESSAGES)
    public PinnedMessagesResponse pinnedMessages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return PinnedMessagesResponse.from(messagePins.list(AuthenticatedUser.id(jwt), conversationId));
    }

    /** Mesajı sohbette sabitler (tüm üyeler görür). */
    @PutMapping(MessagingApiPaths.MESSAGE_PIN)
    public ResponseEntity<Void> pinMessage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                           @PathVariable UUID messageId) {
        messagePins.pin(AuthenticatedUser.id(jwt), conversationId, messageId);
        return ResponseEntity.noContent().build();
    }

    /** Mesaj sabitini kaldırır. */
    @DeleteMapping(MessagingApiPaths.MESSAGE_PIN)
    public ResponseEntity<Void> unpinMessage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                             @PathVariable UUID messageId) {
        messagePins.unpin(AuthenticatedUser.id(jwt), conversationId, messageId);
        return ResponseEntity.noContent().build();
    }
}
