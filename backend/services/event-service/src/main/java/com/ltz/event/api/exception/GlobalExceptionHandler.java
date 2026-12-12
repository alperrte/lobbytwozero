package com.ltz.event.api.exception;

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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.ltz.event.domain.exception.AuthenticationRequiredException;
import com.ltz.event.domain.exception.EventActionForbiddenException;
import com.ltz.event.domain.exception.EventCreationForbiddenException;
import com.ltz.event.domain.exception.EventNotFoundException;
import com.ltz.event.domain.exception.EventRuleViolationException;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.domain.exception.GameCatalogUnavailableException;
import com.ltz.event.domain.exception.GameNotAvailableException;
import com.ltz.event.domain.exception.GameSearchTooBroadException;
import com.ltz.event.domain.exception.InvalidEventScheduleException;
import com.ltz.event.domain.exception.ParticipationConflictException;
import com.ltz.event.domain.exception.ParticipationNotFoundException;
import com.ltz.event.domain.exception.PollNotFoundException;

/** Tüm hatalar ProblemDetail (RFC 9457) döner; stack trace, SQL veya kullanıcı girdisi yanıta yazılmaz. */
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

	/** GAME-26 yazma engeli (409 GAME_IDENTITY_OPERATION_IN_PROGRESS) ve koordinasyon hatası (503); kullanıcı uçlarında da kodlu döner. */
	@ExceptionHandler(com.ltz.event.domain.exception.GameIdentityException.class)
	public ProblemDetail handleGameIdentity(com.ltz.event.domain.exception.GameIdentityException exception) {
		return GameIdentityExceptionHandler.problem(exception);
	}

	@ExceptionHandler(AuthenticationRequiredException.class)
	public ProblemDetail handleAuthenticationRequired(AuthenticationRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication is required.");
	}

	@ExceptionHandler(EventCreationForbiddenException.class)
	public ProblemDetail handleEventCreationForbidden(EventCreationForbiddenException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	@ExceptionHandler(EventNotFoundException.class)
	public ProblemDetail handleEventNotFound(EventNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(ParticipationConflictException.class)
	public ProblemDetail handleParticipationConflict(ParticipationConflictException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
		problem.setTitle("Participation Conflict");
		setReason(problem, exception.getReason().name());
		return problem;
	}

	@ExceptionHandler(EventStateConflictException.class)
	public ProblemDetail handleEventState(EventStateConflictException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
		problem.setTitle("Event State Conflict");
		setReason(problem, exception.getReason().name());
		return problem;
	}

	@ExceptionHandler(EventRuleViolationException.class)
	public ProblemDetail handleRuleViolation(EventRuleViolationException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
		problem.setTitle("Event Rule Violation");
		problem.setProperty(CODE, exception.getCode().name());
		return problem;
	}

	@ExceptionHandler(EventActionForbiddenException.class)
	public ProblemDetail handleActionForbidden(EventActionForbiddenException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	@ExceptionHandler(PollNotFoundException.class)
	public ProblemDetail handlePollNotFound(PollNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(ParticipationNotFoundException.class)
	public ProblemDetail handleParticipationNotFound(ParticipationNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(GameNotAvailableException.class)
	public ProblemDetail handleGameNotAvailable(GameNotAvailableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** Game Service doğrulanamadı/aranamadı: "oyun yok" değil, geçici hizmet dışı (503). Ayrıntı yanıta yazılmaz. */
	@ExceptionHandler(GameCatalogUnavailableException.class)
	public ProblemDetail handleGameCatalogUnavailable(GameCatalogUnavailableException exception) {
		log.warn("Game catalog could not be reached or returned an invalid response: {}",
				exception.getCause() == null ? "unknown" : exception.getCause().getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}

	@ExceptionHandler(GameSearchTooBroadException.class)
	public ProblemDetail handleGameSearchTooBroad(GameSearchTooBroadException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
		problem.setTitle("Search Too Broad");
		problem.setProperty(CODE, GameSearchTooBroadException.CODE);
		return problem;
	}

	@ExceptionHandler(InvalidEventScheduleException.class)
	public ProblemDetail handleInvalidSchedule(InvalidEventScheduleException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
		problem.setTitle("Invalid Event Schedule");
		problem.setProperty("reason", exception.getReason().name());
		return problem;
	}

	/**
	 * Veritabanı geçici olarak erişilemezse (bağlantı havuzu/zaman aşımı) 503 döner; hata 500'e çevrilmez. Ayrıntı (SQL,
	 * bağlantı bilgisi) yanıta yazılmaz, yalnız istisna türü loglanır.
	 */
	@ExceptionHandler({ DataAccessResourceFailureException.class, CannotCreateTransactionException.class,
			QueryTimeoutException.class })
	public ProblemDetail handleDatabaseUnavailable(Exception exception) {
		log.warn("Database is temporarily unavailable: {}", exception.getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"The service is temporarily unavailable. Try again later.");
	}

	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ProblemDetail handleConcurrentModification(ObjectOptimisticLockingFailureException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The resource was modified concurrently. Reload and retry.");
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

	/** {@code reason} sözleşmedeki alandır; ön yüzün ortak istemcisi hata kodunu yalnız {@code code} alanından okur. */
	private static void setReason(ProblemDetail problem, String value) {
		problem.setProperty("reason", value);
		problem.setProperty(CODE, value);
	}

	public record FieldViolation(String field, String message) {
	}
}
