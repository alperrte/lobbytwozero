package com.ltz.recommendation.api.controller;

import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Controller'ların ortak kısımları: JWT'den işlem sahibi (Actor) üretmek ve kişisel öneri yanıtlarının
 * ara belleklerde saklanmasını engelleyen Cache-Control başlığını tek yerde tutmak.
 */
final class ControllerSupport {
    /** Yanıtlar kullanıcıya özeldir; paylaşılan önbellek ve tarayıcı geçmişi kopya tutmamalı. */
    static final String NO_STORE = "private, no-store";
    private static final String BEARER_PREFIX = "Bearer ";

    private ControllerSupport() { }

    /** Kimlik yalnız doğrulanmış token'dan gelir; aynı token aşağı akış servis çağrılarına iletilir. */
    static Actor actor(Jwt jwt) {
        return new Actor(UUID.fromString(jwt.getSubject()), BEARER_PREFIX + jwt.getTokenValue());
    }

    static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, NO_STORE).body(body);
    }
}
