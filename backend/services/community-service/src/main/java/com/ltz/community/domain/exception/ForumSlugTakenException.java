package com.ltz.community.domain.exception;

/** Forum adresi (slug) başka bir forumda kullanılıyorsa fırlatılır; 409 ile yanıtlanır. */
public class ForumSlugTakenException extends RuntimeException {

	public ForumSlugTakenException() {
		super("A forum with this slug already exists.");
	}
}
