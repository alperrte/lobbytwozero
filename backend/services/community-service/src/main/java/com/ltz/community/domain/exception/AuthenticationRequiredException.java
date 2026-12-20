package com.ltz.community.domain.exception;

/** Oturum gerektiren bir işlemde doğrulanmış kimlik yoksa fırlatılır; HTTP 401 olarak döner. */
public class AuthenticationRequiredException extends RuntimeException {

	public AuthenticationRequiredException(String message) {
		super(message);
	}
}
