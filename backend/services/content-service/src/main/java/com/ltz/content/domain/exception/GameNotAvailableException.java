package com.ltz.content.domain.exception;

/** Bağlanmak istenen oyun game-service kataloğunda yok ya da yayında değil; {@code GlobalExceptionHandler} 422 döner. */
public class GameNotAvailableException extends RuntimeException {

	public GameNotAvailableException() {
		super("The referenced game does not exist or is not available.");
	}
}
