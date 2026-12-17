package com.ltz.notification.domain.exception;

/** Doğrulanmış kullanıcı kimliği yok (401). */
public class AuthenticationRequiredException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public AuthenticationRequiredException() {
		this(null);
	}

	public AuthenticationRequiredException(Throwable cause) {
		super("Authentication is required.", cause);
	}
}
