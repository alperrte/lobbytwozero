package com.ltz.notification.api.exception;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.ltz.notification.domain.exception.AuthenticationRequiredException;
import com.ltz.notification.domain.exception.InvalidInboundEventException;
import com.ltz.notification.domain.exception.InvalidRequestException;
import com.ltz.notification.domain.exception.NotificationNotFoundException;
import com.ltz.notification.domain.exception.UnsupportedInboundEventException;

/** Tüm hatalar ProblemDetail (RFC 9457) döner; stack trace, SQL veya olay yükü yanıta yazılmaz. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String CODE = "code";

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
				.map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
				.toList();
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
		problem.setTitle("Validation Failed");
		problem.setProperty("violations", violations);
		return handleExceptionInternal(exception, problem, headers, status, request);
	}

	@ExceptionHandler(AuthenticationRequiredException.class)
	public ProblemDetail handleAuthenticationRequired(AuthenticationRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
	}

	@ExceptionHandler(NotificationNotFoundException.class)
	public ProblemDetail handleNotFound(NotificationNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(InvalidRequestException.class)
	public ProblemDetail handleInvalidRequest(InvalidRequestException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
		problem.setProperty(CODE, exception.getCode().name());
		return problem;
	}

	/** Olay sözleşmeye uymuyor: üretici yeniden denemesin diye 400; yük içeriği loglanmaz. */
	@ExceptionHandler(InvalidInboundEventException.class)
	public ProblemDetail handleInvalidEvent(InvalidInboundEventException exception) {
		log.warn("Rejected inbound event: {}", exception.getMessage());
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
		problem.setProperty(CODE, "INVALID_EVENT");
		return problem;
	}

	/**
	 * Olay türü/sürümü için çevirici yok: 422, inbox'a yazılmaz. 2xx dönülmez; üretici relay'i olayı gönderildi diye
	 * kapatmaz, kendi kuralıyla yeniden dener ve sonunda saklanan bir hata kaydı olarak tutar.
	 */
	@ExceptionHandler(UnsupportedInboundEventException.class)
	public ProblemDetail handleUnsupportedEvent(UnsupportedInboundEventException exception) {
		log.warn("Unsupported inbound event: {}", exception.getMessage());
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
		problem.setProperty(CODE, "UNSUPPORTED_EVENT");
		return problem;
	}

	/** Veritabanı geçici olarak erişilemezse 503 döner; üretici olayı daha sonra yeniden gönderir. */
	@ExceptionHandler({ DataAccessResourceFailureException.class, CannotCreateTransactionException.class,
			QueryTimeoutException.class })
	public ProblemDetail handleDatabaseUnavailable(Exception exception) {
		log.warn("Database is temporarily unavailable: {}", exception.getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"The service is temporarily unavailable. Try again later.");
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ProblemDetail handleAccessDenied(AccessDeniedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access is denied.");
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception exception) {
		log.error("Unexpected error while handling request", exception);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
	}

	public record FieldViolation(String field, String message) {
	}
}
