package com.ltz.content.api.exception;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ContentTooLargeException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.AlreadyReportedException;
import com.ltz.content.domain.exception.AuthenticationRequiredException;
import com.ltz.content.domain.exception.CampaignAdministratorRequiredException;
import com.ltz.content.domain.exception.CommentAccessDeniedException;
import com.ltz.content.domain.exception.CommentNotFoundException;
import com.ltz.content.domain.exception.ContentAccessDeniedException;
import com.ltz.content.domain.exception.ContentAlreadyPublishedException;
import com.ltz.content.domain.exception.ContentImageLimitExceededException;
import com.ltz.content.domain.exception.ContentImageNotFoundException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.ContentNotFoundException;
import com.ltz.content.domain.exception.ContentNotPublishedException;
import com.ltz.content.domain.exception.ContentTranslationNotFoundException;
import com.ltz.content.domain.exception.DraftLimitExceededException;
import com.ltz.content.domain.exception.DuplicateContentException;
import com.ltz.content.domain.exception.EventCatalogUnavailableException;
import com.ltz.content.domain.exception.EventNotLinkableException;
import com.ltz.content.domain.exception.GameCatalogUnavailableException;
import com.ltz.content.domain.exception.GameIdentityException;
import com.ltz.content.domain.exception.GameNotAvailableException;
import com.ltz.content.domain.exception.ImageProcessingBusyException;
import com.ltz.content.domain.exception.InsufficientModerationAuthorityException;
import com.ltz.content.domain.exception.InteractionNotAllowedException;
import com.ltz.content.domain.exception.InvalidContentQueryException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.domain.exception.InvalidImageException;
import com.ltz.content.domain.exception.InvalidInboundEventException;
import com.ltz.content.domain.exception.ModeratorRequiredException;
import com.ltz.content.domain.exception.OfficialAnnouncementForbiddenException;
import com.ltz.content.domain.exception.OwnContentReportException;
import com.ltz.content.domain.exception.PublishRequirementsNotMetException;
import com.ltz.content.domain.exception.TooManyContentsException;
import com.ltz.content.domain.exception.TooManyReportsException;
import com.ltz.content.domain.exception.WriteRateLimitExceededException;

/**
 * Tüm hatalar ProblemDetail (RFC 9457) döner; stack trace, SQL veya kullanıcı girdisi yanıta yazılmaz. Alan istisnaları
 * ({@code domain.exception}) durum koduna göre gruplanır: 400 geçersiz istek, 401 kimlik yok, 403 yetki yok, 404 bulunamadı
 * (erişilemeyen kaynak da 404'tür), 409 çakışma/durum uyumsuzluğu, 413/415 görsel ve gövde sınırı, 422 iş kuralı, 429 kota,
 * 503 bağımlı servis doğrulanamadı. Beklenmeyen hata ayrıntısı yalnız log'a yazılır, istemciye genel metin döner.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private static final String BODY_TOO_LARGE = "The request body is too large.";

	/** Görsel işleme kuyruğu doluyken istemcinin ne kadar bekleyip yeniden deneyeceği (saniye). */
	private static final String IMAGE_BUSY_RETRY_AFTER_SECONDS = "3";

	/** Saatlik içerik ve rapor sınırlarında yeniden deneme beklemesi: sınır penceresi kadar (saniye). */
	private static final String HOURLY_LIMIT_RETRY_AFTER_SECONDS = "3600";

	/** Uzunluk bildirmeyen gövde sınırı okurken aşarsa ayrıştırma hatasına sarılır; yanıt yine 413'tür. */
	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException exception,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		if (NestedExceptionUtils.getMostSpecificCause(exception) instanceof ContentTooLargeException) {
			ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, BODY_TOO_LARGE);
			return handleExceptionInternal(exception, problem, headers, HttpStatus.CONTENT_TOO_LARGE, request);
		}
		return super.handleHttpMessageNotReadable(exception, headers, status, request);
	}

	/** Gövde sınırı önceden bilinen uzunlukta aşılırsa 413. */
	@ExceptionHandler(ContentTooLargeException.class)
	public ProblemDetail handleBodyTooLarge(ContentTooLargeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, BODY_TOO_LARGE);
	}

	/** Yazma sınırı: 429 ve kalan bekleme süresi {@code Retry-After}'dadır. */
	@ExceptionHandler(WriteRateLimitExceededException.class)
	public ResponseEntity<ProblemDetail> handleRateLimit(WriteRateLimitExceededException exception) {
		return tooManyRequests(Long.toString(exception.getRetryAfterSeconds()), exception.getMessage());
	}

	/** Görsel işleme kapasitesi dolu: 503 ve kısa {@code Retry-After}. */
	@ExceptionHandler(ImageProcessingBusyException.class)
	public ResponseEntity<ProblemDetail> handleImageBusy(ImageProcessingBusyException exception) {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
				.header(HttpHeaders.RETRY_AFTER, IMAGE_BUSY_RETRY_AFTER_SECONDS)
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage()));
	}

	/** Etkinlik bağlanamaz (yok, iptal ya da bitmiş): istek geçerli ama iş kuralına uymuyor, 422. */
	@ExceptionHandler(EventNotLinkableException.class)
	public ProblemDetail handleEventNotLinkable(EventNotLinkableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** event-service doğrulanamadı: 503. Neden yalnız sınıf adıyla loglanır, ayrıntı istemciye gitmez. */
	@ExceptionHandler(EventCatalogUnavailableException.class)
	public ProblemDetail handleEventCatalogUnavailable(EventCatalogUnavailableException exception) {
		log.warn("Event service could not be verified: {}", exception.getCause().getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}

	/** Bean doğrulama hatası: 400; alan adı ve doğrulama mesajı {@code violations} listesiyle döner (girdi değeri dönmez). */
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

	/**
	 * GAME-26 yazma engeli (409 {@code GAME_IDENTITY_OPERATION_IN_PROGRESS}) ve koordinasyon hatası (503); oyun ilişkisi yazan
	 * kullanıcı uçlarında da kodlu döner.
	 */
	@ExceptionHandler(GameIdentityException.class)
	public ProblemDetail handleGameIdentity(GameIdentityException exception) {
		return GameIdentityExceptionHandler.problem(exception);
	}

	/** Oturum yok ya da kimlik çözülemedi: 401 (güvenlik zincirindeki 401 ile aynı metin). */
	@ExceptionHandler(AuthenticationRequiredException.class)
	public ProblemDetail handleAuthenticationRequired(AuthenticationRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, AuthenticationRequiredException.MESSAGE);
	}

	/** Kaynak yok ya da çağıran için görünmez: 404. */
	@ExceptionHandler({ ContentNotFoundException.class, ContentImageNotFoundException.class,
			ContentTranslationNotFoundException.class, CommentNotFoundException.class })
	public ProblemDetail handleNotFound(RuntimeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/** Rol ya da sahiplik yetersiz: 403. */
	@ExceptionHandler({ ContentAccessDeniedException.class, OfficialAnnouncementForbiddenException.class,
			AdministratorRequiredException.class, ModeratorRequiredException.class,
			InsufficientModerationAuthorityException.class, CampaignAdministratorRequiredException.class,
			CommentAccessDeniedException.class })
	public ProblemDetail handleForbidden(RuntimeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	/** Durum ya da kota çakışması (düzenlenemez, mükerrer, sınır dolu, zaten yayımlanmış, etkileşime kapalı): 409. */
	@ExceptionHandler({ ContentNotEditableException.class, DuplicateContentException.class,
			DraftLimitExceededException.class, ContentImageLimitExceededException.class,
			ContentAlreadyPublishedException.class, ContentNotPublishedException.class,
			InteractionNotAllowedException.class, AlreadyReportedException.class })
	public ProblemDetail handleConflict(RuntimeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Geçersiz istek ya da sorgu ve geçersiz servisler arası olay: 400. */
	@ExceptionHandler({ InvalidContentRequestException.class, InvalidContentQueryException.class,
			InvalidInboundEventException.class })
	public ProblemDetail handleBadRequest(RuntimeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/** Yayın kuralları sağlanmıyor: {@code issues} her eksiği {@code <dil>:<kod>} olarak listeler. */
	@ExceptionHandler(PublishRequirementsNotMetException.class)
	public ProblemDetail handlePublishRequirementsNotMet(PublishRequirementsNotMetException exception) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
		problem.setTitle("Publication Requirements Not Met");
		problem.setProperty("issues", exception.getIssues());
		return problem;
	}

	/** Kişi kendi haberini ya da yorumunu raporlayamaz. */
	@ExceptionHandler(OwnContentReportException.class)
	public ProblemDetail handleOwnContentReport(OwnContentReportException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** Saatlik rapor sınırı (kişi başına). */
	@ExceptionHandler(TooManyReportsException.class)
	public ResponseEntity<ProblemDetail> handleTooManyReports(TooManyReportsException exception) {
		return tooManyRequests(HOURLY_LIMIT_RETRY_AFTER_SECONDS, exception.getMessage());
	}

	/** Oyun kataloğunda yok ya da yayında değil: 422. */
	@ExceptionHandler(GameNotAvailableException.class)
	public ProblemDetail handleGameNotAvailable(GameNotAvailableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** game-service doğrulanamadı: 503. Neden yalnız sınıf adıyla loglanır. */
	@ExceptionHandler(GameCatalogUnavailableException.class)
	public ProblemDetail handleGameCatalogUnavailable(GameCatalogUnavailableException exception) {
		log.warn("Game catalog could not be reached: {}", exception.getCause().getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}

	/** Saatlik içerik oluşturma sınırı: 429, bir saat sonra yeniden denenir. */
	@ExceptionHandler(TooManyContentsException.class)
	public ResponseEntity<ProblemDetail> handleTooManyContents(TooManyContentsException exception) {
		return tooManyRequests(HOURLY_LIMIT_RETRY_AFTER_SECONDS, exception.getMessage());
	}

	/** Görsel reddi: neden bazında 400 (boş), 415 (tür), 413 (boyut) ya da 422 (bozuk/ölçü aşımı). */
	@ExceptionHandler(InvalidImageException.class)
	public ProblemDetail handleInvalidImage(InvalidImageException exception) {
		HttpStatus status = switch (exception.getReason()) {
			case EMPTY -> HttpStatus.BAD_REQUEST;
			case UNSUPPORTED_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
			case TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
			case IMAGE_MODERATION_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
			case IMAGE_REJECTED, CORRUPT, DIMENSIONS_EXCEEDED -> HttpStatus.UNPROCESSABLE_CONTENT;
		};
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, exception.getMessage());
		String code = exception.getReason().name();
		if (code.startsWith("IMAGE_")) {
			problem.setProperty("code", code);
		}
		return problem;
	}

	/** {@code @Version} çakışması: eşzamanlı değişiklik, istemci yeniden yükleyip dener (409). */
	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ProblemDetail handleConcurrentModification(ObjectOptimisticLockingFailureException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The resource was modified concurrently. Reload and retry.");
	}

	/** Spring Security yetki reddi (ör. servis token'ı üretici ya da hesapla eşleşmiyor): 403. */
	@ExceptionHandler(AccessDeniedException.class)
	public ProblemDetail handleAccessDenied(AccessDeniedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access is denied.");
	}

	/** Beklenmeyen hata: ayrıntı yalnız log'a yazılır, istemciye genel 500 metni döner. */
	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception exception) {
		log.error("Unexpected error while handling request", exception);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
	}

	/** Üç 429 yanıtının ortak biçimi: {@code Retry-After} başlığı ve ProblemDetail gövdesi. */
	private static ResponseEntity<ProblemDetail> tooManyRequests(String retryAfterSeconds, String detail) {
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, retryAfterSeconds)
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, detail));
	}

	/** Doğrulama ihlali: hangi alan ve hangi kuraldan (girdi değeri taşınmaz). */
	public record FieldViolation(String field, String message) {
	}
}
