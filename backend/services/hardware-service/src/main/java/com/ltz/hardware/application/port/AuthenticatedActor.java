package com.ltz.hardware.application.port;

import java.security.Principal;
import java.util.Objects;
import java.util.UUID;

/** Doğrulanmış kullanıcı kimliği; yalnız güvenilir kimlik doğrulama adaptörü (JWT dönüştürücü) üretebilir. */
public record AuthenticatedActor(UUID userId) implements Principal {
    public AuthenticatedActor {
        Objects.requireNonNull(userId);
    }

    @Override
    public String getName() {
        return userId.toString();
    }
}
