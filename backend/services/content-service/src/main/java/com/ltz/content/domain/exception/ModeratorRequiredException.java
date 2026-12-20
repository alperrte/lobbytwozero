package com.ltz.content.domain.exception;

/**
 * Moderasyon işlemi yalnız moderatör ({@code MODERATOR}) ya da yönetici ({@code ADMIN}) rolüyle yapılır (moderasyon geçmişi
 * ve hedef önizlemesi); {@code GlobalExceptionHandler} 403 döner.
 */
public class ModeratorRequiredException extends RuntimeException {

	public ModeratorRequiredException() {
		super("Only moderators or administrators can perform this action.");
	}
}
