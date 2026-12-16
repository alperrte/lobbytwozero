package com.ltz.social.api.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.social.api.dto.request.FriendsCheckRequest;
import com.ltz.social.api.dto.response.FriendsCheckResponse;
import com.ltz.social.application.service.FriendCheckService;
import com.ltz.social.infrastructure.security.TokenClaims;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** İç uç (Gateway'e kapalı): messaging çevrimiçi durumunu yalnız arkadaşlara göstermek için sorar. */
@RestController
@RequiredArgsConstructor
public class FriendsCheckController {

    private final FriendCheckService friendCheck;

    /** Sorulan kullanıcılardan hangilerinin arkadaş olduğunu döner. */
    @PostMapping(InternalApiPaths.FRIENDS_CHECK)
    public FriendsCheckResponse check(@Valid @RequestBody FriendsCheckRequest request,
                                      @AuthenticationPrincipal Jwt token) {
        if (!TokenClaims.FRIENDS_CHECK_SUBJECTS.contains(token.getSubject())) {
            throw new AccessDeniedException("Service token is not allowed to query friendships");
        }
        List<UUID> friends = friendCheck.friendsAmong(request.userId(), request.otherUserIds());
        return new FriendsCheckResponse(friends);
    }
}
