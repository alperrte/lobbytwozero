package com.ltz.messaging.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.messaging.api.dto.request.MarkReadRequest;
import com.ltz.messaging.api.dto.request.SendMessageRequest;
import com.ltz.messaging.api.dto.response.MessagePageResponse;
import com.ltz.messaging.api.dto.response.MessageReadsResponse;
import com.ltz.messaging.api.dto.response.MessageResponse;
import com.ltz.messaging.api.dto.response.ReadStateResponse;
import com.ltz.messaging.application.service.MessageReadService;
import com.ltz.messaging.application.service.MessageService;
import com.ltz.messaging.application.service.SendMessageResult;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Mesaj gönderme (metin MSG-06, görsel MSG-17, emoji MSG-18, GIF MSG-22), mesaj geçmişi (MSG-07/10), okuma işaretçisi
 * (MSG-13) ve mesajı görenler (MSG-12).
 * Tüm uçlar kimlik ister.
 */
@RestController
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messages;
    private final MessageReadService reads;

    /** Yeni mesajda 201; aynı {@code clientMessageId} ile yeniden denemede 200 ve aynı mesaj. */
    @PostMapping(MessagingApiPaths.MESSAGES)
    public ResponseEntity<MessageResponse> send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                                @Valid @RequestBody SendMessageRequest request) {
        SendMessageResult result = messages.send(AuthenticatedUser.id(jwt), conversationId, request.clientMessageId(),
                request.toDraft());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(MessageResponse.from(result.message()));
    }

    /** Mesaj geçmişi: {@code before} eskiye, {@code after} yeniye doğru sayfalar. */
    @GetMapping(MessagingApiPaths.MESSAGES)
    public MessagePageResponse history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                       @RequestParam(required = false) Long before,
                                       @RequestParam(required = false) Long after,
                                       @RequestParam(required = false) Integer limit) {
        return MessagePageResponse.from(
                messages.history(AuthenticatedUser.id(jwt), conversationId, before, after, limit));
    }

    /** Yalnız mesajın göndereni görür (MSG-12). */
    @GetMapping(MessagingApiPaths.MESSAGE_READS)
    public MessageReadsResponse reads(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                      @PathVariable UUID messageId) {
        return MessageReadsResponse.from(reads.reads(AuthenticatedUser.id(jwt), conversationId, messageId));
    }

    /** Verilen sıraya kadar okundu işaretler. */
    @PostMapping(MessagingApiPaths.READ)
    public ReadStateResponse markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                      @Valid @RequestBody MarkReadRequest request) {
        return ReadStateResponse.from(messages.markRead(AuthenticatedUser.id(jwt), conversationId, request.seq()));
    }
}
