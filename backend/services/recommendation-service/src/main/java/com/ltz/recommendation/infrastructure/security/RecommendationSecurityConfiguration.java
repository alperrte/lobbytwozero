package com.ltz.recommendation.infrastructure.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Resource-server güvenlik zinciri: kullanıcı uçları at+jwt ve kanonik rol ister, /internal/** yalnız
 * svc+jwt kabul eder; oturum yoktur, bilinmeyen yol reddedilir.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RecommendationAuthProperties.class)
public class RecommendationSecurityConfiguration {
    /** Servis token'ları (svc+jwt) bu servise özel audience ile gelir. */
    private static final String SERVICE_AUDIENCE = "recommendation-service";

    @Bean
    SecurityFilterChain recommendationSecurity(HttpSecurity http, ObjectMapper mapper,
            @Qualifier("recommendationUserDecoder") JwtDecoder userDecoder,
            @Qualifier("recommendationServiceDecoder") JwtDecoder serviceDecoder) {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        var users = new JwtAuthenticationProvider(userDecoder);
        users.setJwtAuthenticationConverter(converter);
        var userManager = new ProviderManager(users);
        var services = new ProviderManager(new JwtAuthenticationProvider(serviceDecoder));
        http.httpBasic(AbstractHttpConfigurer::disable).formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable).requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new RecommendationBodyLimitFilter(mapper), CsrfFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/internal/v1/accounts/*")
                        .hasAuthority("SCOPE_account:erase")
                        .requestMatchers("/api/v1/recommendation/games", "/api/v1/recommendation/hardware/assessments",
                                "/api/v1/recommendation/assistant", "/api/v1/recommendation/players",
                                "/api/v1/recommendation/friends", "/api/v1/recommendation/events",
                                "/api/v1/recommendation/games/hardware-compatible",
                                "/api/v1/recommendation/runs",
                                "/api/v1/recommendation/runs/**")
                        .hasAnyRole("PLAYER", "CONTENT_CREATOR", "GAME_DEVELOPER", "MODERATOR", "ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.authenticationManagerResolver(request ->
                        request.getRequestURI().startsWith("/internal/") ? services : userManager)
                        .authenticationEntryPoint((request, response, error) -> problem(response, mapper, 401))
                        .accessDeniedHandler((request, response, error) -> problem(response, mapper, 403)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, error) -> problem(response, mapper, 401))
                        .accessDeniedHandler((request, response, error) ->
                                problem(response, mapper, missingBearer(request, error) ? 401 : 403)));
        // CSRF açık kalır. Bearer isteği resource-server tarafından muaf tutulur; çerez CSRF/Origin kontrolünü çeviriden önce Gateway yapar.
        return http.build();
    }

    @Bean("recommendationUserDecoder")
    JwtDecoder userDecoder(RecommendationAuthProperties properties, JWKSource<SecurityContext> source) {
        return decoder(properties, source, false);
    }

    @Bean("recommendationServiceDecoder")
    JwtDecoder serviceDecoder(RecommendationAuthProperties properties, JWKSource<SecurityContext> source) {
        return decoder(properties, source, true);
    }

    private static JwtDecoder decoder(RecommendationAuthProperties properties, JWKSource<SecurityContext> source, boolean service) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri().toString()).validateType(false)
                .jwtProcessorCustomizer(processor -> processor.setJWSKeySelector(
                        new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, source))).build();
        decoder.setClaimSetConverter(RecommendationJwtValidators::requiredRawClaims);
        decoder.setJwtValidator(RecommendationJwtValidators.validator(properties.issuer(),
                service ? SERVICE_AUDIENCE : properties.audience(), service, Clock.systemUTC()));
        return token -> {
            try { return decoder.decode(token); }
            catch (org.springframework.security.oauth2.jwt.JwtException _) {
                throw new org.springframework.security.oauth2.jwt.BadJwtException("Token validation failed");
            }
        };
    }

    /**
     * CSRF reddi yalnız Authorization başlığı olmayan isteklerde oluşur: süresi dolan erişim çerezinden Gateway
     * Bearer üretemez. Bu bir kimlik doğrulama hatasıdır; 403 dönülürse istemci oturumu yenilemeyi denemez.
     * İstek her iki durumda da reddedilir; kimliği doğrulanmış bağlamda 403 korunur.
     */
    private static boolean missingBearer(HttpServletRequest request, AccessDeniedException error) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean authenticated = authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
        return error instanceof CsrfException && request.getHeader(HttpHeaders.AUTHORIZATION) == null && !authenticated;
    }

    private static void problem(HttpServletResponse response, ObjectMapper mapper, int status) throws IOException {
        // 401'de WWW-Authenticate başlığı gövdeden önce yazılmalı; yazma sonrası başlık eklenemez.
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        RecommendationProblemWriter.write(response, mapper, status, status == 401 ? "AUTHENTICATION_REQUIRED" : "ACCESS_DENIED");
    }
}
