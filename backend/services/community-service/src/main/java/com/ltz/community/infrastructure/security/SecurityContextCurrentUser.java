package com.ltz.community.infrastructure.security;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.exception.AuthenticationRequiredException;

/**
 * Kullanıcı kimliği yalnız doğrulanmış JWT'nin {@code sub} claim'inden (auth-service accountId varsayımı), moderatör
 * rolü yalnız {@code roles} claim'inden alınır; istemcinin gönderdiği kimlik/rol başlıkları hiçbir zaman kullanılmaz.
 */
@Component
public class SecurityContextCurrentUser implements CurrentUserPort {

	/** Oturum yokken fırlatılan istisnanın metni; 401 yanıtında istemciye aynen döner. */
	private static final String AUTHENTICATION_REQUIRED = "Authentication is required.";

	private static final String ROLES_CLAIM = "roles";
	private static final Set<String> MODERATOR_ROLES = Set.of("MODERATOR", "ADMIN");

	/** {@code sub} claim'ini kullanıcı kimliği (UUID) olarak döndürür; JWT yoksa ya da {@code sub} UUID değilse 401. */
	@Override
	public UUID requireUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
			throw new AuthenticationRequiredException(AUTHENTICATION_REQUIRED);
		}
		try {
			return UUID.fromString(jwtAuthentication.getToken().getSubject());
		} catch (IllegalArgumentException | NullPointerException _) {
			throw new AuthenticationRequiredException(AUTHENTICATION_REQUIRED);
		}
	}

	/** Misafir okumalar için: doğrulanmış JWT varsa kullanıcı kimliği, yoksa boş. */
	@Override
	public Optional<UUID> findUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken) || !authentication.isAuthenticated()) {
			return Optional.empty();
		}
		return Optional.of(requireUserId());
	}

	/** {@code roles} claim'inde MODERATOR ya da ADMIN varsa true; kimlik ya da claim yoksa false (fail-closed). */
	@Override
	public boolean hasModeratorRole() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
			return false;
		}
		List<String> roles = jwtAuthentication.getToken().getClaimAsStringList(ROLES_CLAIM);
		return roles != null && roles.stream().anyMatch(MODERATOR_ROLES::contains);
	}
}
