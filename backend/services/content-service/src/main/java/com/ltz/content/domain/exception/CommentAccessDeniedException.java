package com.ltz.content.domain.exception;

/** Yorumu yalnız yazarı siler; moderatör ve yönetici kaldırır (403). */
public class CommentAccessDeniedException extends RuntimeException {

	public CommentAccessDeniedException() {
		super("Only the author, a moderator or an administrator can delete this comment.");
	}
}
