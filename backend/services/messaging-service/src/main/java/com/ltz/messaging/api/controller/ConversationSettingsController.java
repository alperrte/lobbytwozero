package com.ltz.messaging.api.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.messaging.api.dto.response.MessagePageResponse;
import com.ltz.messaging.application.service.ConversationSettingsService;
import com.ltz.messaging.application.service.MessageService;
import com.ltz.messaging.domain.enums.MessageType;

import lombok.RequiredArgsConstructor;

/** Sohbet ayarları ekranı: sessize alma, sohbeti silme, medya galerisi ve sohbette arama. Tüm uçlar kimlik ister. */
@RestController
@RequiredArgsConstructor
public class ConversationSettingsController {

    private final ConversationSettingsService settings;
    private final MessageService messages;

    /** Sohbeti sessize alır (yalnız kendin için). */
    @PutMapping(MessagingApiPaths.CONVERSATION_MUTE)
    public ResponseEntity<Void> mute(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        settings.mute(AuthenticatedUser.id(jwt), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sessizi kaldırır. */
    @DeleteMapping(MessagingApiPaths.CONVERSATION_MUTE)
    public ResponseEntity<Void> unmute(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        settings.unmute(AuthenticatedUser.id(jwt), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sohbeti yalnız isteyenin görünümünden siler; diğer üyeler etkilenmez. */
    @DeleteMapping(MessagingApiPaths.CONVERSATION)
    public ResponseEntity<Void> clear(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        settings.clear(AuthenticatedUser.id(jwt), conversationId);
        return ResponseEntity.noContent().build();
    }

    /** Sohbetteki görsel, ses ve GIF mesajları (sayfalı). */
    @GetMapping(MessagingApiPaths.MEDIA)
    public MessagePageResponse media(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                     @RequestParam(required = false) MessageType type,
                                     @RequestParam(required = false) Long before,
                                     @RequestParam(required = false) Integer limit) {
        return MessagePageResponse.from(
                messages.media(AuthenticatedUser.id(jwt), conversationId, type, before, limit));
    }

    /** Sohbet içinde metin araması (sayfalı). */
    @GetMapping(MessagingApiPaths.MESSAGE_SEARCH)
    public MessagePageResponse search(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                      @RequestParam(name = "q", required = false) String query,
                                      @RequestParam(required = false) Long before,
                                      @RequestParam(required = false) Integer limit) {
        return MessagePageResponse.from(
                messages.search(AuthenticatedUser.id(jwt), conversationId, query, before, limit));
    }
}
