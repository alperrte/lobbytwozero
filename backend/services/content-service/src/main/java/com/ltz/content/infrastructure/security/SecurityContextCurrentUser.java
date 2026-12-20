package com.ltz.content.infrastructure.security;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.exception.AuthenticationRequiredException;

/**
 * Kullanıcı kimliği yalnız doğrulanmış JWT'nin {@code sub} claim'inden (auth-service accountId), yönetici rolü yalnız
 * {@code roles} claim'inden alınır; istemcinin gönderdiği kimlik/rol başlıkları ya da istek alanları hiçbir zaman kullanılmaz.
 */
@Component
public class SecurityContextCurrentUser implements CurrentUserPort {

	/**
	 * Oturumdaki hesap kimliği. JWT ile doğrulanmış kimlik yoksa ya da {@code sub} UUID değilse
	 * {@link AuthenticationRequiredException} (401) fırlatır.
	 */
	@Override
	public UUID requireUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
			throw new AuthenticationRequiredException();
		}
		try {
			return UUID.fromString(jwtAuthentication.getToken().getSubject());
		} catch (IllegalArgumentException | NullPointerException _) {
			throw new AuthenticationRequiredException();
		}
	}

	/** Herkese açık uçlar için: oturum yoksa boş döner; oturum varsa kimliği {@link #requireUserId()} ile çözer. */
	@Override
	public Optional<UUID> findUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken) || !authentication.isAuthenticated()) {
			return Optional.empty();
		}
		return Optional.of(requireUserId());
	}

	@Override
	public boolean hasAdminRole() {
		return hasRole(TokenClaims.ADMIN_ROLE);
	}

	@Override
	public boolean hasModeratorRole() {
		return hasRole(TokenClaims.MODERATOR_ROLE);
	}

	@Override
	public boolean hasContentCreatorRole() {
		return hasRole(TokenClaims.CONTENT_CREATOR_ROLE);
	}

	/** Doğrulanmış JWT'nin {@code roles} listesinde rol var mı; oturum ya da liste yoksa false (öneksiz ad, {@code ROLE_} yok). */
	private static boolean hasRole(String role) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
			return false;
		}
		List<String> roles = jwtAuthentication.getToken().getClaimAsStringList(TokenClaims.ROLES);
		return roles != null && roles.contains(role);
	}
}
