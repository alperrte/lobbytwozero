package com.ltz.community.domain.exception;

/** Forum yok ya da çağıran için görünmüyorsa (gizli forum) fırlatılır; 404 ile yanıtlanır. */
public class ForumNotFoundException extends RuntimeException {

	public ForumNotFoundException() {
		super("Forum not found.");
	}
}
