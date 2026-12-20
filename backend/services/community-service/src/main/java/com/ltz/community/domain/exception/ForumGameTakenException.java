package com.ltz.community.domain.exception;

/** Oyunun zaten bir forumu var (gizli forum da sayılır); 409 ile yanıtlanır. */
public class ForumGameTakenException extends RuntimeException {

	public ForumGameTakenException() {
		super("This game already has a forum.");
	}
}
