package com.ltz.messaging.api.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.messaging.api.dto.response.PresenceResponse;
import com.ltz.messaging.application.service.PresenceService;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/** Çevrimiçi durumu ve "yazıyor" sinyali; üyelik ve engel kontrolü servis katmanındadır. */
@RestController
@RequiredArgsConstructor
public class PresenceController {

    private final PresenceService presence;

    /** Sohbetteki üyelerden çevrimiçi olanlar. */
    @GetMapping(MessagingApiPaths.PRESENCE)
    public PresenceResponse online(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return new PresenceResponse(presence.onlineMembers(AuthenticatedUser.id(jwt), conversationId));
    }

    /** Sorulan arkadaşlardan çevrimiçi olanlar. */
    @GetMapping(MessagingApiPaths.FRIEND_PRESENCE)
    public PresenceResponse friends(@AuthenticationPrincipal Jwt jwt,
                                    @RequestParam @NotEmpty @Size(max = 50) List<UUID> userIds) {
        return new PresenceResponse(presence.onlineFriends(AuthenticatedUser.id(jwt), userIds));
    }

    /** "Yazıyor" sinyali; diğer üyelere canlı iletilir, saklanmaz. */
    @PostMapping(MessagingApiPaths.TYPING)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void typing(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        presence.typing(AuthenticatedUser.id(jwt), conversationId);
    }
}
