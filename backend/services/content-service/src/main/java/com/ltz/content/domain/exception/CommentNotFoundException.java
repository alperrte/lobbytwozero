package com.ltz.content.domain.exception;

/**
 * Yorum yok, istenen içeriğe ait değil ya da görünür değil (silinmiş/kaldırılmış). Var olmayan ile erişilemeyen aynı yanıtı
 * verir; {@code GlobalExceptionHandler} 404 döner.
 */
public class CommentNotFoundException extends RuntimeException {

	public CommentNotFoundException() {
		super("The comment was not found.");
	}
}
