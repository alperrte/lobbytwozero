package com.ltz.community.domain.exception;

/** MODERATOR ya da ADMIN rolü gerektiren işlemi bu role sahip olmayan çağıran denediğinde fırlatılır; 403 ile yanıtlanır. */
public class ModeratorRequiredException extends RuntimeException {

	public ModeratorRequiredException() {
		super("Moderator privileges are required.");
	}
}
