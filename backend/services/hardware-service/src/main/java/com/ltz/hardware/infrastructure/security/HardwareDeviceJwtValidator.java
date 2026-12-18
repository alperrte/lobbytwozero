package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.port.HardwareSyncDeviceAccess;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

/** Auth cihaz kimliğini doğrular; Performance aktif cihaz kararı ayrıca zorunludur. */
public final class HardwareDeviceJwtValidator {
    /** Cihaz token'ı kısa ömürlüdür; çalınan token'ın kullanım penceresi bir dakikayla sınırlıdır. */
    private static final Duration MAX_LIFETIME = Duration.ofSeconds(60);
    private static final OAuth2TokenValidatorResult INVALID = OAuth2TokenValidatorResult.failure(
            new OAuth2Error("invalid_token", HardwareJwtValidators.INVALID_TOKEN_MESSAGE, null));

    private HardwareDeviceJwtValidator() { }

    /** Süre, issuer ve {@code shape} denetimlerini birleştirir. */
    public static OAuth2TokenValidator<Jwt> validator(String issuer, Clock clock) {
        var timestamp = new JwtTimestampValidator(HardwareJwtValidators.CLOCK_SKEW);
        timestamp.setClock(clock);
        return new DelegatingOAuth2TokenValidator<>(timestamp, new JwtIssuerValidator(issuer),
                jwt -> shape(jwt, clock));
    }

    /**
     * Cihaz token biçimi: {@code typ=dev+jwt}, kid, audience {@code hardware-service}, sub ve
     * account_id kanonik UUID, scope'ta senkronizasyon izni, jti, iat/nbf/exp mevcut ve tutarlı,
     * ömür en çok 60 sn. Herhangi bir sapma tek tip "invalid_token" hatasına döner (ayrıntı
     * sızmaz).
     */
    private static OAuth2TokenValidatorResult shape(Jwt jwt, Clock clock) {
        try {
            var issued = jwt.getIssuedAt();
            var expires = jwt.getExpiresAt();
            var notBefore = jwt.getNotBefore();
            Object kid = jwt.getHeaders().get("kid");
            Object account = jwt.getClaim("account_id");
            Object scope = jwt.getClaim("scope");
            var audience = jwt.getAudience();
            String tokenId = jwt.getId();
            boolean valid = "dev+jwt".equals(jwt.getHeaders().get("typ"))
                    && kid instanceof String id && !id.isBlank() && id.length() <= HardwareJwtValidators.MAX_KID_LENGTH
                    && audience != null && audience.contains(HardwareJwtValidators.SERVICE_AUDIENCE)
                    && HardwareJwtValidators.canonicalUuid(jwt.getSubject())
                    && account instanceof String owner && HardwareJwtValidators.canonicalUuid(owner)
                    && scope instanceof String scopes && Arrays.asList(scopes.split(" +"))
                            .contains(HardwareSyncDeviceAccess.PERMISSION)
                    && tokenId != null && !tokenId.isBlank()
                    && issued != null && expires != null && notBefore != null
                    && expires.isAfter(issued) && !notBefore.isAfter(expires)
                    && !issued.isAfter(clock.instant().plus(HardwareJwtValidators.CLOCK_SKEW))
                    && Duration.between(issued, expires).compareTo(MAX_LIFETIME) <= 0;
            return valid ? OAuth2TokenValidatorResult.success() : INVALID;
        } catch (RuntimeException _) {
            return INVALID;
        }
    }
}
