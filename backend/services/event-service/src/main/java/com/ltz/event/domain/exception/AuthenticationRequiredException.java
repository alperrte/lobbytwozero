package com.ltz.event.domain.exception;

/** Doğrulanmış kimlik yoktur ya da kimlik claim'i geçersizdir (401). */
public class AuthenticationRequiredException extends RuntimeException {

	public static final String DETAIL = "Authentication is required.";

	private static final long serialVersionUID = 1L;

	/** Oturum yoksa ve kullanıcı kimliği çözülemiyorsa aynı güvenli açıklamayı kullanır. */
	public AuthenticationRequiredException() {
		this(DETAIL);
	}

	public AuthenticationRequiredException(String message) {
		super(message);
	}
}
