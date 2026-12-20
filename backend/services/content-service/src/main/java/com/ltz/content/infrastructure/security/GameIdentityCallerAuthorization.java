package com.ltz.content.infrastructure.security;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * GAME-26 iç uçları yalnız Game servis token'ına açıktır: geçerli {@code svc+jwt} (aud, imza, süre decoder'da doğrulanır),
 * subject tam {@code svc:game-service} ve istenen kapsam. Kullanıcı JWT'si, ADMIN rolü veya başka servisin token'ı yetki vermez.
 */
final class GameIdentityCallerAuthorization {
	/** Çağıran olarak yalnız Game kabul edilir; {@code sub} bu değerle tam eşleşmelidir. */
	static final String GAME_SUBJECT = TokenClaims.SERVICE_SUBJECT_PREFIX + "game-service";
	/** Spring Security'nin kapsam yetkisi öneki; {@link SecurityConfig} servis token'ı dönüştürücüsüyle aynı değerdir. */
	private static final String SCOPE_AUTHORITY_PREFIX = "SCOPE_";

	private GameIdentityCallerAuthorization() { }

	/**
	 * İstenen kapsamı ({@code game-identity:prepare|finalize|read}) isteyen yetkilendirme kuralı üretir. Karar yalnız şu
	 * koşulların hepsi sağlanırsa "izin"dir: kimlik doğrulanmış bir JWT, {@code sub = svc:game-service} ve kapsamın yetkisi.
	 * Kapsam yetkisi servis token'ı dönüştürücüsünde {@code SCOPE_} önekiyle üretilir ({@link SecurityConfig}).
	 */
	static AuthorizationManager<RequestAuthorizationContext> scope(String scope) {
		String authority = SCOPE_AUTHORITY_PREFIX + scope;
		return (authentication, context) -> {
			Authentication current = authentication.get();
			boolean allowed = current != null && current.isAuthenticated() && current.getPrincipal() instanceof Jwt jwt
					&& GAME_SUBJECT.equals(jwt.getSubject())
					&& current.getAuthorities().stream().anyMatch(granted -> authority.equals(granted.getAuthority()));
			return new AuthorizationDecision(allowed);
		};
	}
}
