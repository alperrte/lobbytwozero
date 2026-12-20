package com.ltz.content.domain.exception;

/**
 * Aynı yazarın aynı türde, aynı metne sahip etkin bir içeriği zaten var (mükerrer paylaşım). Ön denetimden ya da yarışta
 * veritabanının tekil indeksinden gelir (neden {@code cause} olarak taşınır); {@code GlobalExceptionHandler} 409 döner.
 */
public class DuplicateContentException extends RuntimeException {

	private static final String MESSAGE = "You already have content of this type with the same text.";

	public DuplicateContentException() {
		super(MESSAGE);
	}

	public DuplicateContentException(Throwable cause) {
		super(MESSAGE, cause);
	}
}
