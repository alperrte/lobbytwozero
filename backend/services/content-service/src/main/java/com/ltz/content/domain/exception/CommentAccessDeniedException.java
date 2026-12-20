package com.ltz.content.domain.exception;

/**
 * Yorumu silmeye çalışan kişi ne yazarı ne moderatör ne de yönetici. Yazar kendi yorumunu siler; moderatör ve yönetici
 * kaldırır. {@code GlobalExceptionHandler} 403 döner.
 */
public class CommentAccessDeniedException extends RuntimeException {

	public CommentAccessDeniedException() {
		super("Only the author, a moderator or an administrator can delete this comment.");
	}
}
