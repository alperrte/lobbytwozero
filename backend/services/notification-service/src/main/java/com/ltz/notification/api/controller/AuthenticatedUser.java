package com.ltz.notification.api.controller;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/** {@code userId} yalnız doğrulanmış token'ın {@code sub} alanından alınır. */
final class AuthenticatedUser {

    private AuthenticatedUser() {
    }

    static UUID id(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException exception) {
            throw new InvalidBearerTokenException("Invalid subject", exception);
        }
    }
}
