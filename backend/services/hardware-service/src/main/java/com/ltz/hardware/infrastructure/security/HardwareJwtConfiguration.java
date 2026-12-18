package com.ltz.hardware.infrastructure.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Üç JWT çözücüsü kurar: kullanıcı ({@code at+jwt}), servis ({@code svc+jwt}) ve cihaz
 * ({@code dev+jwt}). Hepsi RS256 ile imza doğrular ve anahtarları {@link HardwareJwksConfiguration}
 * kaynağından alır.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HardwareAuthProperties.class)
public class HardwareJwtConfiguration {
    /** Token süre denetimlerinin saati; testlerde değiştirilebilsin diye ayrı bean'dir. */
    @Bean Clock hardwareAuthClock() { return Clock.systemUTC(); }

    @Bean("hardwareUserDecoder")
    JwtDecoder userDecoder(HardwareAuthProperties properties, JWKSource<SecurityContext> source, Clock clock) {
        return decoder(properties, source, clock, false);
    }

    @Bean("hardwareServiceDecoder")
    JwtDecoder serviceDecoder(HardwareAuthProperties properties, JWKSource<SecurityContext> source, Clock clock) {
        return decoder(properties, source, clock, true);
    }

    @Bean("hardwareDeviceDecoder")
    JwtDecoder deviceDecoder(HardwareAuthProperties properties, JWKSource<SecurityContext> source, Clock clock) {
        return decoder(properties, source, HardwareDeviceJwtValidator.validator(properties.issuer(), clock));
    }

    private JwtDecoder decoder(HardwareAuthProperties properties, JWKSource<SecurityContext> source,
            Clock clock, boolean service) {
        return decoder(properties, source, HardwareJwtValidators.validator(properties.issuer(),
                service ? HardwareJwtValidators.SERVICE_AUDIENCE : properties.audience(), service, clock));
    }

    private JwtDecoder decoder(HardwareAuthProperties properties, JWKSource<SecurityContext> source,
            OAuth2TokenValidator<Jwt> validator) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri().toString())
                // typ denetimi Nimbus'a bırakılmaz: kullanıcı, servis ve cihaz için farklı tipler
                // (at+jwt, svc+jwt, dev+jwt) doğrulayıcı zincirinde ayrıca zorlanır.
                .jwsAlgorithm(SignatureAlgorithm.RS256).validateType(false)
                .jwtProcessorCustomizer(processor -> processor.setJWSKeySelector(
                        new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, source))).build();
        decoder.setClaimSetConverter(HardwareJwtValidators::requiredRawClaims);
        decoder.setJwtValidator(validator);
        return token -> {
            try { return decoder.decode(token); }
            catch (org.springframework.security.oauth2.jwt.JwtException _) {
                // Sınırlı JWKS hatalarını da kapsar: uzak adres veya claim'ler sızdırılmadan
                // reddedilir (fail closed).
                throw new org.springframework.security.oauth2.jwt.BadJwtException(
                        HardwareJwtValidators.INVALID_TOKEN_MESSAGE);
            }
        };
    }
}
