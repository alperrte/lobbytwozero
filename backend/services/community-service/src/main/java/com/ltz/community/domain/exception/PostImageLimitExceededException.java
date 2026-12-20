package com.ltz.community.domain.exception;

/** Gönderi başına izin verilen görsel sayısı dolduğunda fırlatılır; 409 ile yanıtlanır. */
public class PostImageLimitExceededException extends RuntimeException {

	public PostImageLimitExceededException(int limit) {
		super("A post can have at most " + limit + " images.");
	}
}
