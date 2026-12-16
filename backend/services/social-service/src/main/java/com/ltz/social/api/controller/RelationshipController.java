package com.ltz.social.api.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.social.api.dto.response.RelationshipResponse;
import com.ltz.social.application.service.RelationshipService;

import lombok.RequiredArgsConstructor;

/** Token sahibinin bir başka hesapla ilişkisi; başkasının ilişkisi sorulamaz. */
@RestController
@RequiredArgsConstructor
public class RelationshipController {

    private final RelationshipService relationshipService;

    /** Profil sayfasındaki düğmeler için: bu hesapla aranda ne var (arkadaş, bekleyen istek, engel...). */
    @GetMapping(SocialApiPaths.RELATIONSHIP)
    public RelationshipResponse relationship(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        return RelationshipResponse.from(relationshipService.relationship(AuthenticatedUser.id(jwt), userId));
    }
}
