package com.ltz.community.domain.exception;

/** Gönderi sahibi olmayan kullanıcı görünür bir gönderiyi değiştirmeye çalıştığında fırlatılır (IDOR koruması); 403 ile yanıtlanır. */
public class PostAccessDeniedException extends RuntimeException {

	public PostAccessDeniedException() {
		super("Only the owner of the post can perform this action.");
	}
}
