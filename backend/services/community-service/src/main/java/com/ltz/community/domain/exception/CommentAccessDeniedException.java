package com.ltz.community.domain.exception;

/** Yorum sahibi olmayan kullanıcı görünür bir yorumu düzenlemeye ya da silmeye çalıştığında fırlatılır; 403 ile yanıtlanır. */
public class CommentAccessDeniedException extends RuntimeException {

	public CommentAccessDeniedException() {
		super("Only the author of the comment can perform this action.");
	}
}
