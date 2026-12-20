package com.ltz.content.domain.exception;

/**
 * Geçerli bir oturum/JWT yok ya da kimlik doğrulanmış kullanıcı olarak çözülemiyor. {@code GlobalExceptionHandler} bunu 401'e
 * çevirir; güvenlik zincirindeki 401 yanıtı da aynı {@link #MESSAGE} metnini kullanır, böylece iki yoldan gelen yanıt aynıdır.
 */
public class AuthenticationRequiredException extends RuntimeException {

	/** Kimlik doğrulaması gerektiren her 401 yanıtının sabit metni; kullanıcı girdisi içermez. */
	public static final String MESSAGE = "Authentication is required.";

	public AuthenticationRequiredException() {
		super(MESSAGE);
	}
}
