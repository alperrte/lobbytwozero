package com.ltz.content.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * İsteği yapan kimliğin tek kaynağı. Kullanıcı kimliği ve roller yalnız doğrulanmış JWT'den okunur
 * ({@code SecurityContextCurrentUser}); istek gövdesi, sorgu parametresi ya da başlıktaki kimliğe asla güvenilmez (IDOR önlemi).
 */
public interface CurrentUserPort {

	/**
	 * Doğrulanmış kimlikten kullanıcı kimliğini döndürür; kimlik yoksa
	 * {@link com.ltz.content.domain.exception.AuthenticationRequiredException} fırlatır. Kimlik yalnız doğrulanmış
	 * token'dan gelir; istek gövdesi, sorgu ya da başlıklardaki kimlik kullanılmaz.
	 */
	UUID requireUserId();

	/** Herkese açık okumalar için: doğrulanmış kimlik varsa kullanıcı kimliği, misafirde boş. */
	Optional<UUID> findUserId();

	/**
	 * Doğrulanmış kimlik yönetici ({@code ADMIN}) rolündeyse true döner; kimlik ya da rol yoksa false (fail-closed). Rol,
	 * JWT'nin {@code roles} claim'inden okunur (auth-service sözleşmesi).
	 */
	boolean hasAdminRole();

	/** Doğrulanmış kimlik moderatör ({@code MODERATOR}) rolündeyse true (fail-closed). Yönetici bu rolü ayrıca taşımaz. */
	boolean hasModeratorRole();

	/** Doğrulanmış kimlik İçerik Üreticisi ({@code CONTENT_CREATOR}) rolündeyse true (CONT-17; fail-closed). */
	boolean hasContentCreatorRole();
}
