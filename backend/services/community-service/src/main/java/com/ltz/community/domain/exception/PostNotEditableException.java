package com.ltz.community.domain.exception;

/** Gönderi düzenlenemeyecek durumdaysa (gizli, silinmiş ya da repost) fırlatılır; 409 ile yanıtlanır. */
public class PostNotEditableException extends RuntimeException {

	public PostNotEditableException() {
		super("Post cannot be edited in its current state.");
	}
}
