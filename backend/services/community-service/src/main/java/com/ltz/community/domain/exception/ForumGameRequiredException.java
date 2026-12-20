package com.ltz.community.domain.exception;

/** Yeni forum bir oyuna bağlanmalıdır (oyunsuz eski forumlar geçerli kalır); 400 ile yanıtlanır. */
public class ForumGameRequiredException extends RuntimeException {

	public ForumGameRequiredException() {
		super("A new forum must be linked to a game.");
	}
}
