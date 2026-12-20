package com.ltz.content.domain.exception;

/**
 * Kullanıcının etkin taslak sayısı sınırına ulaştı ({@code ContentService}: normal kullanıcıda 20, içerik üreticisinde 50);
 * yeni taslak için önce biri silinmeli. Mesaj geçerli sınırı taşır; {@code GlobalExceptionHandler} 409 döner.
 */
public class DraftLimitExceededException extends RuntimeException {

	public DraftLimitExceededException(int limit) {
		super("You can have at most " + limit + " drafts. Delete one first.");
	}
}
