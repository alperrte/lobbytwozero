package com.ltz.community.domain.exception;

/** GAME-26: Game koordinasyonlu kimlik taşıma/ayırma sözleşmesinin HTTP'ye çevrilen hataları (kod: sözleşmedeki ProblemDetail kodu). */
public class GameIdentityException extends RuntimeException {
	public static final String INVALID = "INVALID_GAME_IDENTITY_OPERATION";
	public static final String NOT_FOUND = "GAME_IDENTITY_OPERATION_NOT_FOUND";
	public static final String REFERENCES_EXIST = "GAME_REFERENCES_EXIST";
	public static final String OPERATION_CONFLICT = "GAME_IDENTITY_OPERATION_CONFLICT";
	public static final String DECISION_CONFLICT = "GAME_IDENTITY_DECISION_CONFLICT";
	public static final String IN_PROGRESS = "GAME_IDENTITY_OPERATION_IN_PROGRESS";
	public static final String UNAVAILABLE = "GAME_IDENTITY_COORDINATION_UNAVAILABLE";

	private final int status;
	private final String code;

	public GameIdentityException(int status, String code) {
		super(code);
		this.status = status;
		this.code = code;
	}

	public GameIdentityException(int status, String code, Throwable cause) {
		super(code, cause);
		this.status = status;
		this.code = code;
	}

	/** HTTP durum kodu (400, 404, 409 ya da 503). */
	public int status() { return status; }

	/** Sözleşmedeki ProblemDetail hata kodu; sabit değerlerden biridir. */
	public String code() { return code; }
}
