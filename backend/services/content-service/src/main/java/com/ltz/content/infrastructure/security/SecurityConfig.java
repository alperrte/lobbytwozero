package com.ltz.content.infrastructure.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.ltz.content.api.controller.InternalApiPaths;
import com.ltz.content.infrastructure.config.JwtConfig;

/**
 * Deny-by-default. Anonim yalnız actuator health/info ve herkese açık okuma uçlarıdır (içerik akışı, detay, görsel, yorum
 * listesi, kategori listesi; hepsi GET ve yalnız yayımlanmış içerik); geri kalan her uç kimlik ister. Hangi token türünün kabul
 * edileceği
 * YOLA göre seçilir, böylece bir tür diğerinin yerine geçemez:
 * <ul>
 *   <li>{@code /api/v1/content/**}: Auth'un kullanıcı access token'ı ({@code at+jwt}, {@code aud=ltz-api}).</li>
 *   <li>{@code /internal/**}: Auth'un imzaladığı servis token'ı ({@code svc+jwt}, {@code aud=content-service}) ve ucun
 *       istediği kapsam (olay girişi {@code events:ingest}, hesap silme {@code account:erase}, oyun kimliği operasyonları
 *       {@code game-identity:*} ve yalnız {@code svc:game-service} çağıranı); tanımsız her iç yol reddedilir.</li>
 * </ul>
 * Token'lar JWKS ile bu serviste doğrulanır ({@link JwtConfig}); Gateway'in kimlik başlıklarına güvenilmez. CSRF koruması
 * varsayılan olarak açıktır; resource server yapılandırması yalnız Bearer başlıklı istekleri muaf tutar. Tarayıcı çerezi →
 * Bearer çevirisi ve CSRF/Origin denetimi Gateway'dedir (docs/AUTH_SERVICE_ENTEGRASYON_REHBERI.md §6.1).
 */
@Configuration
@Import(JwtConfig.class)
public class SecurityConfig {

	/** Kullanıcı token'ındaki {@code roles} değerlerinden üretilen yetki öneki ({@code ROLE_ADMIN} gibi). */
	private static final String SCOPE_PREFIX = "SCOPE_";
	private static final String ROLE_PREFIX = "ROLE_";

	private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();

	/** Servisler arası uçlar: yalnız servis token'ı kabul edilir. */
	static final RequestMatcher INTERNAL_ENDPOINTS = PATHS.matcher(InternalApiPaths.BASE + "/**");

	/**
	 * Tek güvenlik zincirini kurar. Önce yola göre token türü seçilir ({@code /internal/**} için servis token'ı, diğerleri için
	 * kullanıcı token'ı), sonra yetki kuralları sırayla değerlendirilir; <b>sıra önemlidir</b>: ilk eşleşen kural kazanır, bu
	 * yüzden iç uçların kapsamlı kuralları {@code /internal/**} için {@code denyAll} kuralından ÖNCE gelir. Oturum tutulmaz
	 * (STATELESS). 401 ve 403 yanıtları {@link ProblemDetailSecurityHandler} ile ProblemDetail biçiminde döner.
	 */
	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemDetailSecurityHandler problemDetailHandler,
			@Qualifier("userTokenDecoder") JwtDecoder userTokenDecoder,
			@Qualifier("serviceTokenDecoder") JwtDecoder serviceTokenDecoder) {
		// Kullanıcı token'ında yetki rol listesinden (ROLE_*), servis token'ında kapsamdan (SCOPE_*) üretilir.
		AuthenticationManager userTokens = jwtManager(userTokenDecoder, converter(TokenClaims.ROLES, ROLE_PREFIX));
		AuthenticationManager serviceTokens = jwtManager(serviceTokenDecoder, converter(TokenClaims.SCOPE, SCOPE_PREFIX));
		http
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(requests -> requests
						.requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/info").permitAll()
						// Servisler arası uçlar (Gateway'e açılmaz): her biri kendi kapsamını ister, kalanı reddedilir.
						.requestMatchers(PATHS.matcher(HttpMethod.POST, InternalApiPaths.EVENTS))
								.hasAuthority(SCOPE_PREFIX + TokenClaims.EVENT_INGEST_SCOPE)
						// Çağıranın Auth olduğu ve token'ın yoldaki hesaba bağlı olduğu AccountErasureController'da ayrıca denetlenir.
						.requestMatchers(PATHS.matcher(HttpMethod.DELETE, InternalApiPaths.ACCOUNT_ERASURE))
								.hasAuthority(SCOPE_PREFIX + TokenClaims.ACCOUNT_ERASE_SCOPE)
						// GAME-26: yalnız Game'in servis token'ı; kapsam ve çağıran adı GameIdentityCallerAuthorization'da denetlenir.
						.requestMatchers(PATHS.matcher(HttpMethod.POST, "/internal/v1/game-identity/operations/*/prepare"))
								.access(GameIdentityCallerAuthorization.scope("game-identity:prepare"))
						.requestMatchers(PATHS.matcher(HttpMethod.POST, "/internal/v1/game-identity/operations/*/finalize"))
								.access(GameIdentityCallerAuthorization.scope("game-identity:finalize"))
						.requestMatchers(PATHS.matcher(HttpMethod.GET, "/internal/v1/game-identity/operations/*"))
								.access(GameIdentityCallerAuthorization.scope("game-identity:read"))
						.requestMatchers(INTERNAL_ENDPOINTS).denyAll()
						// Herkese açık okuma (ürün kararı, CONT-02): akış, detay, görsel ve kategori listesi (GET). Servis katmanı yalnız
						// YAYIMLANMIŞ ve silinmemiş içeriği (veya sahibine kendi içeriğini) verir; taslak ve kaldırılmış içerik başkası
						// için 404'tür. Yazma uçları ve moderasyon uçları kimlik ister (rol servis katmanında denetlenir).
						.requestMatchers(HttpMethod.GET, "/api/v1/content/contents", "/api/v1/content/contents/*",
								"/api/v1/content/contents/*/images/*", "/api/v1/content/contents/*/comments",
								"/api/v1/content/categories").permitAll()
						.anyRequest().authenticated())
				.exceptionHandling(handling -> handling
						.authenticationEntryPoint(problemDetailHandler)
						.accessDeniedHandler(problemDetailHandler))
				.oauth2ResourceServer(resourceServer -> resourceServer
						.authenticationManagerResolver(
								request -> INTERNAL_ENDPOINTS.matches(request) ? serviceTokens : userTokens)
						.authenticationEntryPoint(problemDetailHandler)
						.accessDeniedHandler(problemDetailHandler));
		return http.build();
	}

	/** Tek bir çözücüyle çalışan kimlik doğrulama yöneticisi; JWT geçerliyse {@code converter} yetkileri üretir. */
	private static AuthenticationManager jwtManager(JwtDecoder decoder, JwtAuthenticationConverter converter) {
		JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
		provider.setJwtAuthenticationConverter(converter);
		return new ProviderManager(provider);
	}

	/**
	 * Kullanıcı token'ı: {@code roles} listesi {@code ROLE_} önekiyle; servis token'ı: {@code scope} değeri {@code SCOPE_}
	 * önekiyle yetkiye çevrilir.
	 */
	private static JwtAuthenticationConverter converter(String claim, String prefix) {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName(claim);
		authorities.setAuthorityPrefix(prefix);
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}
}
