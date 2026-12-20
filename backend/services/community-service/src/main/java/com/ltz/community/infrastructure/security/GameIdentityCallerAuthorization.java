package com.ltz.community.infrastructure.security;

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
	static final String GAME_SUBJECT = "svc:game-service";

	private GameIdentityCallerAuthorization() { }

	/** İstenen kapsamı taşıyan ve subject'i {@code svc:game-service} olan doğrulanmış JWT için izin veren yetkilendirme kuralı. */
	static AuthorizationManager<RequestAuthorizationContext> scope(String scope) {
		String authority = "SCOPE_" + scope;
		return (authentication, context) -> {
			Authentication current = authentication.get();
			boolean allowed = current != null && current.isAuthenticated() && current.getPrincipal() instanceof Jwt jwt
					&& GAME_SUBJECT.equals(jwt.getSubject())
					&& current.getAuthorities().stream().anyMatch(granted -> authority.equals(granted.getAuthority()));
			return new AuthorizationDecision(allowed);
		};
	}
}
