package com.ltz.admin.infrastructure.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
public class AdminModerationSecurity {
    private static final String INTERNAL_EVENTS = "/internal/events";

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
            @Value("${ltz.admin.auth.jwks-uri}") String jwks,
            @Value("${ltz.admin.auth.issuer}") String issuer,
            @Value("${ltz.admin.auth.audience}") String audience) {
        var events = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, INTERNAL_EVENTS);
        var service = decoder(jwks, issuer, "admin-service", "svc+jwt", AdminModerationSecurity::shortServiceToken);
        var user = decoder(jwks, issuer, audience, "at+jwt", AdminModerationSecurity::userSubject);
        var provider = new JwtAuthenticationProvider(user);
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        provider.setJwtAuthenticationConverter(converter);
        var serviceProvider = new JwtAuthenticationProvider(service);
        return http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers(events).hasAuthority("SCOPE_events:ingest")
                        .requestMatchers("/api/v1/admin/moderation/**").hasAnyRole("ADMIN", "MODERATOR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.authenticationManagerResolver(request ->
                        events.matches(request) ? serviceProvider::authenticate : provider::authenticate))
                .build();
    }

    private static NimbusJwtDecoder decoder(String jwks, String issuer, String audience, String type,
            OAuth2TokenValidator<Jwt> identity) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwks).jwsAlgorithm(SignatureAlgorithm.RS256)
                .validateType(false).jwtProcessorCustomizer(processor -> processor.setJWTClaimsSetVerifier(
                        new DefaultJWTClaimsVerifier<>(null, Set.of("exp", "nbf", "iat", "sub")))).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ofSeconds(30)), new JwtIssuerValidator(issuer),
                new JwtTypeValidator(type), new JwtClaimValidator<List<String>>("aud",
                        values -> values != null && values.contains(audience)), identity));
        return decoder;
    }

    private static OAuth2TokenValidatorResult shortServiceToken(Jwt token) {
        Instant issued = token.getIssuedAt();
        Instant expires = token.getExpiresAt();
        return token.getId() != null && issued != null && expires != null
                && !expires.isAfter(issued.plusSeconds(60)) && !expires.isAfter(Instant.now().plusSeconds(90))
                ? OAuth2TokenValidatorResult.success() : invalidToken();
    }

    private static OAuth2TokenValidatorResult userSubject(Jwt token) {
        try {
            java.util.UUID.fromString(token.getSubject());
            return OAuth2TokenValidatorResult.success();
        } catch (IllegalArgumentException ignored) {
            return invalidToken();
        }
    }

    private static OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
