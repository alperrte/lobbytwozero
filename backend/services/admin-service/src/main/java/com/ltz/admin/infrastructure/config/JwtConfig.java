package com.ltz.admin.infrastructure.config;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.ltz.admin.infrastructure.security.TokenClaims;

/**
 * Auth Service'in servis token'ını ({@code /internal/**}, docs-auth/servis-sozlesmeleri.md §3) bu serviste JWKS
 * anahtarıyla yeniden doğrular; yalnız RS256. {@code typ=svc+jwt}, {@code iss=ltz-auth}, {@code aud} bu servisin adı,
 * {@code sub=svc:<çağıran>}, {@code jti} zorunlu, ömür en çok 60 sn, saat farkı payı 30 sn. Kapsam ({@code scope})
 * yetkilendirme kuralında, {@code sub} ile zarftaki üretici eşleşmesi uçta denetlenir. Kullanıcı token'ı kabul edilmez.
 */
@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);

    @Bean
    JwtDecoder serviceTokenDecoder(AuthProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                // typ, doğrulayıcı içinde açıkça denetlenir (svc+jwt).
                .validateType(false)
                .build();
        decoder.setJwtValidator(serviceTokenValidator(properties.issuer(), properties.serviceAudience(), clock));
        return decoder;
    }

    /** İmza dışındaki tüm servis token kuralları; JWKS sunucusu olmadan da test edilebilsin diye ayrıdır. */
    public static OAuth2TokenValidator<Jwt> serviceTokenValidator(String issuer, String serviceAudience, Clock clock) {
        JwtTimestampValidator timestamps = new JwtTimestampValidator(CLOCK_SKEW);
        timestamps.setClock(clock);
        return new DelegatingOAuth2TokenValidator<>(List.of(
                timestamps,
                new JwtIssuerValidator(issuer),
                new JwtTypeValidator(TokenClaims.SERVICE_TOKEN_TYPE),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        values -> values != null && values.contains(serviceAudience)),
                new JwtClaimValidator<Object>(JwtClaimNames.EXP, Objects::nonNull),
                new JwtClaimValidator<Object>(JwtClaimNames.IAT, Objects::nonNull),
                new JwtClaimValidator<String>(JwtClaimNames.SUB,
                        subject -> subject != null && subject.startsWith(TokenClaims.SERVICE_SUBJECT_PREFIX)),
                new JwtClaimValidator<Object>(JwtClaimNames.JTI, Objects::nonNull),
                maxLifetime(TokenClaims.SERVICE_TOKEN_MAX_LIFETIME, clock)));
    }

    /**
     * Ömür {@code limit}'i aşamaz. Spring {@code iat} yoksa kendiliğinden {@code exp - 1 sn} atadığından yalnız
     * {@code exp - iat} yetmez: bitiş zamanı da şimdiden en çok {@code limit} (+ saat payı) ileride olmalıdır.
     */
    private static OAuth2TokenValidator<Jwt> maxLifetime(Duration limit, Clock clock) {
        OAuth2TokenValidatorResult failure = OAuth2TokenValidatorResult.failure(
                new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Token lifetime is too long", null));
        return jwt -> {
            if (jwt.getIssuedAt() == null || jwt.getExpiresAt() == null) {
                return failure;
            }
            boolean lifetimeOk = Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).compareTo(limit) <= 0;
            boolean expiresSoon = !jwt.getExpiresAt().isAfter(clock.instant().plus(limit).plus(CLOCK_SKEW));
            return lifetimeOk && expiresSoon ? OAuth2TokenValidatorResult.success() : failure;
        };
    }
}
