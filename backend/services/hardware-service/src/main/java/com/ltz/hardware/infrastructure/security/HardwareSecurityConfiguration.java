package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.api.exception.HardwareProblems;
import com.ltz.hardware.application.port.AuthenticatedActor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.ObjectMapper;

/**
 * Hardware servisinin güvenlik zinciri: oturumsuz (stateless), yalnız Bearer JWT. Çerez ve CSRF
 * doğrulaması Gateway'dedir; Bearer'lı istekler CSRF'den muaftır. Kullanıcı, {@code /internal/}
 * servis ve senkronizasyon (kullanıcı ya da cihaz) token'ları farklı çözücülerle doğrulanır;
 * yolu aşağıdaki kurallarda eşleşmeyen her istek reddedilir.
 */
@Configuration
public class HardwareSecurityConfiguration {
    private static final org.springframework.security.web.util.matcher.RequestMatcher ACCOUNT_ERASURE =
            org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.withDefaults()
                    .matcher(org.springframework.http.HttpMethod.DELETE, "/internal/v1/accounts/*");
    private static final org.springframework.security.web.util.matcher.RequestMatcher SNAPSHOTS =
            org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.withDefaults()
                    .matcher(org.springframework.http.HttpMethod.POST, "/api/v1/hardware/profiles/*/sync/snapshots");
    @Bean
    /**
     * Yol bazlı yetkilendirme: sağlık uç noktası açık; hesap silme {@code SCOPE_account:erase}
      * servis yetkisi ister; senkronizasyon yüklemesi cihaz token'ı, moderasyon moderatör yetkisi
      * ister;
      * profil/yorum/fırsat yollarında doğrulanmış kullanıcı yeter; katalog ve kampanya okuması
      * kullanıcıya,
     * yazması katalog yazma iznine bağlıdır.
     */
    SecurityFilterChain hardwareSecurity(HttpSecurity http, ObjectMapper mapper,
            @Qualifier("hardwareUserDecoder") JwtDecoder decoder,
            @Qualifier("hardwareServiceDecoder") JwtDecoder serviceDecoder,
            @Qualifier("hardwareDeviceDecoder") JwtDecoder deviceDecoder, HardwareJwtAuthenticationConverter converter,
            @Value("${spring.servlet.multipart.max-request-size}")
            DataSize multipartRequestLimit) {
        var userProvider = new JwtAuthenticationProvider(decoder);
        userProvider.setJwtAuthenticationConverter(converter);
        var userManager = new ProviderManager(userProvider);
        var serviceManager = new ProviderManager(new JwtAuthenticationProvider(serviceDecoder));
        var deviceProvider = new JwtAuthenticationProvider(deviceDecoder);
        deviceProvider.setJwtAuthenticationConverter(new HardwareDeviceJwtAuthenticationConverter());
        var snapshotManager = new ProviderManager(userProvider, deviceProvider);
        // Çerez kimlik doğrulaması Gateway'indir; Hardware yalnız Bearer token çözer.
        http.httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .addFilterBefore(new HardwareRequestBodyLimitFilter(mapper, multipartRequestLimit.toBytes()), CsrfFilter.class)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        // Yalnız mevcut hazırlık/canlılık sözleşmesi; iş verisi içermez.
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(ACCOUNT_ERASURE)
                        .hasAuthority("SCOPE_account:erase")
                        .requestMatchers("/api/v1/hardware/profiles/*/sync/snapshots")
                        .access((authentication, context) -> deviceAccess(authentication.get()))
                        .requestMatchers("/api/v1/hardware/moderation/reviews/**")
                        .access((authentication, context) -> moderationAccess(authentication.get()))
                        .requestMatchers("/api/v1/hardware/profiles", "/api/v1/hardware/profiles/**",
                                "/api/v1/hardware/comparisons/**", "/api/v1/hardware/reviews/**",
                                "/api/v1/hardware/catalog/products/*/reviews", "/api/v1/hardware/review-reports/**")
                        .access((authentication, context) -> ownerAccess(authentication.get()))
                        .requestMatchers("/api/v1/hardware/deal-posts", "/api/v1/hardware/deal-posts/**")
                        .access((authentication, context) -> ownerAccess(authentication.get()))
                        .requestMatchers("/api/v1/hardware/catalog/**", "/api/v1/hardware/campaigns",
                                "/api/v1/hardware/campaigns/**")
                        .access((authentication, context) -> catalogAccess(authentication.get(),
                                context.getRequest().getMethod()))
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.authenticationManagerResolver(request -> {
                    if (request.getRequestURI().startsWith("/internal/", request.getContextPath().length())) return serviceManager;
                    return SNAPSHOTS.matches(request) ? snapshotManager : userManager;
                })
                        .authenticationEntryPoint((request, response, error) ->
                                writeProblem(response, mapper, 401, HardwareProblems.AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, error) ->
                                writeProblem(response, mapper, 403, HardwareProblems.ACCESS_DENIED)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, error) ->
                                writeProblem(response, mapper, 401, HardwareProblems.AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, error) -> {
                            // Bearer'lı istek CSRF'den muaftır; CSRF reddi yalnız Authorization
                            // başlığı olmayan
                            // çağrıda oluşur. Süresi dolmuş çerezden Gateway'in Bearer üretememesi
                            // de buna girer ve
                            // istemcinin oturumu yenileyebilmesi için 401 olmalıdır. İstek yine de
                            // reddedilir.
                            // Kimliği zaten doğrulanmış (Bearer'sız) bağlam üretimde oluşmaz; varsa
                            // 403 kalır.
                            boolean missingBearer = error instanceof CsrfException
                                    && request.getHeader(HttpHeaders.AUTHORIZATION) == null
                                    && !authenticated();
                            writeProblem(response, mapper, missingBearer ? 401 : 403,
                                    missingBearer ? HardwareProblems.AUTHENTICATION_REQUIRED
                                            : HardwareProblems.ACCESS_DENIED);
                        }));
        // CSRF açık kalır. Resource server açık Bearer isteklerini muaf tutar; tarayıcı çerezlerini
        // Bearer'a çevirmeden önce Gateway double-submit + Origin denetimi yapar.
        return http.build();
    }

    /** Doğrulanmış kullanıcı kimliği (cihaz ya da servis değil) gerekir. */
    private static AuthorizationDecision ownerAccess(org.springframework.security.core.Authentication auth) {
        return new AuthorizationDecision(auth != null && auth.isAuthenticated()
                && auth.getPrincipal() instanceof AuthenticatedActor);
    }

    private static AuthorizationDecision moderationAccess(org.springframework.security.core.Authentication auth) {
        return new AuthorizationDecision(ownerAccess(auth).isGranted() && auth.getAuthorities().stream().anyMatch(a ->
                com.ltz.hardware.application.port.HardwareReviewModerationAccess.PERMISSION.equals(a.getAuthority())));
    }

    private static AuthorizationDecision deviceAccess(org.springframework.security.core.Authentication auth) {
        boolean device = auth != null && auth.isAuthenticated() && auth.getPrincipal()
                instanceof com.ltz.hardware.application.port.AuthenticatedHardwareDevice;
        return new AuthorizationDecision(device && auth.getAuthorities().stream().anyMatch(a ->
                com.ltz.hardware.application.port.HardwareSyncDeviceAccess.PERMISSION.equals(a.getAuthority())));
    }

    /**
      * Okuma (GET) için doğrulanmış kullanıcı yeter; değiştirme için katalog yazma yetkisi de
      * gerekir.
     */
    private static AuthorizationDecision catalogAccess(org.springframework.security.core.Authentication auth, String method) {
        boolean trusted = auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AuthenticatedActor;
        boolean read = method.equals("GET");
        return new AuthorizationDecision(trusted && (read || auth.getAuthorities().stream()
                .anyMatch(a -> com.ltz.hardware.application.port.CatalogWriteAccess.PERMISSION.equals(a.getAuthority()))));
    }

    private static boolean authenticated() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private static void writeProblem(HttpServletResponse response, ObjectMapper mapper,
                                     int status, String code) throws IOException {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status),
                status == 401 ? HardwareProblems.AUTHENTICATION_REQUIRED_DETAIL
                        : HardwareProblems.ACCESS_DENIED_DETAIL);
        problem.setProperty(HardwareProblems.CODE_PROPERTY, code);
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, HardwareProblems.CACHE_CONTROL_VALUE);
        if (status == 401) response.setHeader(HttpHeaders.WWW_AUTHENTICATE, HardwareProblems.BEARER);
        response.getWriter().write(mapper.writeValueAsString(problem));
    }
}
