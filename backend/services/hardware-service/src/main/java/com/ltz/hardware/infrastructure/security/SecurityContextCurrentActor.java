package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.port.AuthenticatedActor;
import com.ltz.hardware.application.port.CurrentActor;
import java.util.UUID;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Güvenlik bağlamındaki doğrulanmış kullanıcıyı verir. Hesap için etkin bir silme çiti
 * (erasure fence) varsa erişim reddedilir; denetimi {@code HardwareAccountAccessGuard} yapar.
 */
@Component
public class SecurityContextCurrentActor implements CurrentActor {
    private final com.ltz.hardware.infrastructure.persistence.repository.HardwareAccountAccessGuard guard;

    public SecurityContextCurrentActor(
            com.ltz.hardware.infrastructure.persistence.repository.HardwareAccountAccessGuard guard) {
        this.guard = guard;
    }

    /** Her çağrıda silme çiti denetlenir; böylece silinmekte olan hesap yeni istek başlatamaz. */
    @Override
    public UUID requireUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedActor(UUID userId))) {
            throw new InsufficientAuthenticationException("Doğrulanmış kullanıcı gerekli");
        }
        guard.requireActive(userId);
        return userId;
    }
}
