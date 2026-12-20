package com.ltz.community.domain.exception;

/** Başvurulan oyun game-service kataloğunda yok ya da yayında değilse fırlatılır; 422 ile yanıtlanır. */
public class GameNotAvailableException extends RuntimeException {

	public GameNotAvailableException() {
		super("The referenced game does not exist or is not available.");
	}
}
