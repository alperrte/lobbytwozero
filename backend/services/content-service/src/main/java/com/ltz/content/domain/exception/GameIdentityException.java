package com.ltz.content.domain.exception;

/**
 * GAME-26: Game koordinasyonlu kimlik taşıma/ayırma sözleşmesinin hataları. HTTP durumu ve sözleşmedeki ProblemDetail kodu
 * ({@code code}) birlikte taşınır; iç uçta {@code GameIdentityExceptionHandler}, yazma engelinin kullanıcı uçlarında
 * görünmesi için {@code GlobalExceptionHandler} aynı {@code problem(...)} biçimiyle yanıtlar.
 */
public class GameIdentityException extends RuntimeException {
	/** İstek gövdesi ya da sözleşme sürümü geçersiz (400). */
	public static final String INVALID = "INVALID_GAME_IDENTITY_OPERATION";

	/** Sorgulanan operasyon kayıtlı değil (404). */
	public static final String NOT_FOUND = "GAME_IDENTITY_OPERATION_NOT_FOUND";

	/** Hazırlama reddedildi: kaynak ya da hedef oyuna bağlı kalıcı içerik ilişkisi var (409). */
	public static final String REFERENCES_EXIST = "GAME_REFERENCES_EXIST";

	/** Aynı operasyon kimliği farklı bir gövdeyle yeniden gönderildi (409). */
	public static final String OPERATION_CONFLICT = "GAME_IDENTITY_OPERATION_CONFLICT";

	/** Kayıtlı terminal karar ya da durumla çelişen yeni karar/hazırlama geldi (409). */
	public static final String DECISION_CONFLICT = "GAME_IDENTITY_DECISION_CONFLICT";

	/** İlgili oyun için açık bir kimlik operasyonu var; yeni oyun ilişkisi yazılamaz (409). */
	public static final String IN_PROGRESS = "GAME_IDENTITY_OPERATION_IN_PROGRESS";

	/** Kilit zaman aşımı, bağlantı ya da transaction hatası: koordinasyon doğrulanamıyor (503). */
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

	public int status() { return status; }

	public String code() { return code; }
}
