package com.ltz.community.api.exception;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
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
import org.springframework.orm.jpa.JpaSystemException;
import org.hibernate.TransactionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.ltz.community.domain.exception.AlreadyReportedException;
import com.ltz.community.domain.exception.AlreadyRepostedException;
import com.ltz.community.domain.exception.AuthenticationRequiredException;
import com.ltz.community.domain.exception.CommentAccessDeniedException;
import com.ltz.community.domain.exception.CommentNotFoundException;
import com.ltz.community.domain.exception.ForumGameMismatchException;
import com.ltz.community.domain.exception.ForumGameRequiredException;
import com.ltz.community.domain.exception.ForumGameTakenException;
import com.ltz.community.domain.exception.ForumTopicRuleException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ForumSlugTakenException;
import com.ltz.community.domain.exception.GameContentRuleException;
import com.ltz.community.domain.exception.GameCatalogUnavailableException;
import com.ltz.community.domain.exception.GameNotAvailableException;
import com.ltz.community.domain.exception.InvalidImageException;
import com.ltz.community.domain.exception.InvalidInboundEventException;
import com.ltz.community.domain.exception.InvalidPostQueryException;
import com.ltz.community.domain.exception.ModerationNotApplicableException;
import com.ltz.community.domain.exception.ModeratorRequiredException;
import com.ltz.community.domain.exception.PostAccessDeniedException;
import com.ltz.community.domain.exception.PostImageLimitExceededException;
import com.ltz.community.domain.exception.PostImageNotFoundException;
import com.ltz.community.domain.exception.PostNotEditableException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.domain.exception.ReportingOwnContentException;
import com.ltz.community.domain.exception.TooManyGameContentException;
import com.ltz.community.domain.exception.TooManyReportsException;

/**
 * Tüm hatalar ProblemDetail (RFC 9457) döner; stack trace, SQL veya kullanıcı girdisi yanıta yazılmaz. İş istisnalarının
 * HTTP karşılığı burada belirlenir: kimlik yok 401; yetki yok ya da başkasının kaynağı 403; bulunamayan ya da erişilemeyen
 * kaynak 404; durum çakışması (mükerrer kayıt, düzenlenemez gönderi, eşzamanlı değişiklik) 409; iş kuralı ihlali ve
 * katalogda bulunmayan oyun 422; geçersiz girdi ve imleç 400; rapor/içerik kotası 429; veritabanı ya da katalog
 * kesintisi 503. Beklenmeyen hatalar loglanır ve ayrıntısız 500 döner.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private static final int MAX_CAUSE_DEPTH = 32;

	/** Bean doğrulama hatası: 400 ve alan başına ihlal listesi ({@code violations}); girilen değer yanıta yazılmaz. */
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
	@ExceptionHandler(com.ltz.community.domain.exception.GameIdentityException.class)
	public ProblemDetail handleGameIdentity(com.ltz.community.domain.exception.GameIdentityException exception) {
		return GameIdentityExceptionHandler.problem(exception);
	}

	/** Servis katmanındaki kimlik gereksinimi: 401. */
	@ExceptionHandler(AuthenticationRequiredException.class)
	public ProblemDetail handleAuthenticationRequired(AuthenticationRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication is required.");
	}

	/** Gönderi yok, silinmiş ya da çağıran için görünmüyor (varlık sızdırılmaz): 404. */
	@ExceptionHandler(PostNotFoundException.class)
	public ProblemDetail handlePostNotFound(PostNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/** Yorum yok, gizli ya da görünmüyor: 404. */
	@ExceptionHandler(CommentNotFoundException.class)
	public ProblemDetail handleCommentNotFound(CommentNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/** Başkasının yorumunu düzenleme/silme girişimi: 403. */
	@ExceptionHandler(CommentAccessDeniedException.class)
	public ProblemDetail handleCommentAccessDenied(CommentAccessDeniedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	/** İçerik aynı kullanıcı tarafından zaten raporlanmış: 409. */
	@ExceptionHandler(AlreadyReportedException.class)
	public ProblemDetail handleAlreadyReported(AlreadyReportedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Kendi içeriğini raporlama: 422. */
	@ExceptionHandler(ReportingOwnContentException.class)
	public ProblemDetail handleReportingOwnContent(ReportingOwnContentException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** Saatlik rapor sınırı aşıldı: 429; {@code Retry-After} bir saat (3600 sn) olarak verilir. */
	@ExceptionHandler(TooManyReportsException.class)
	public ResponseEntity<ProblemDetail> handleTooManyReports(TooManyReportsException exception) {
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "3600")
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage()));
	}

	/** Saatlik türlü içerik sınırı aşıldı: 429; {@code Retry-After} bir saat (3600 sn) olarak verilir. */
	@ExceptionHandler(TooManyGameContentException.class)
	public ResponseEntity<ProblemDetail> handleTooManyGameContent(TooManyGameContentException exception) {
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "3600")
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage()));
	}

	/** Türlü içerik/başlık kuralı ihlali: 422. */
	@ExceptionHandler(GameContentRuleException.class)
	public ProblemDetail handleGameContentRule(GameContentRuleException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/**
	 * Veritabanı geçici olarak erişilemezse (bağlantı havuzu/zaman aşımı) 503 döner; hata boş sonuca ya da 500'e
	 * çevrilmez. Ayrıntı (SQL, bağlantı bilgisi) yanıta yazılmaz, yalnız istisna türü loglanır.
	 */
	@ExceptionHandler({ DataAccessResourceFailureException.class, CannotCreateTransactionException.class,
			QueryTimeoutException.class })
	public ProblemDetail handleDatabaseUnavailable(Exception exception) {
		log.warn("Database is temporarily unavailable: {}", exception.getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"The service is temporarily unavailable. Try again later.");
	}

	/** Rollback hatası ilk bağlantı hatasını sarmalayabilir; başka transaction hataları 500 kalır. */
	@ExceptionHandler(TransactionSystemException.class)
	public ProblemDetail handleTransactionFailure(TransactionSystemException exception) {
		if (isConnectionFailure(exception) || isConnectionFailure(exception.getOriginalException())) {
			return handleDatabaseUnavailable(exception);
		}
		return handleUnexpected(exception);
	}

	/** JPA/Hibernate sistem hatası bağlantı kaybından geliyorsa 503, değilse 500. */
	@ExceptionHandler(JpaSystemException.class)
	public ProblemDetail handleJpaFailure(JpaSystemException exception) {
		if (isConnectionFailure(exception) || isClosedConnectionRollback(exception)) {
			return handleDatabaseUnavailable(exception);
		}
		return handleUnexpected(exception);
	}

	/** Hikari'nin kapalı bağlantı yüzünden başarısız rollback'ini (bağlantı kaybı sayılır) diğer SQL hatalarından ayırır. */
	private static boolean isClosedConnectionRollback(JpaSystemException exception) {
		// Hikari'nin kapalı bağlantı vekili SQLException'a SQLState eklemez. Yalnız Hibernate
		// rollback sarmalayıcısındaki bu sabit hata kabul edilir; başka SQL hataları 500 kalır.
		return exception.getCause() instanceof TransactionException rollback
				&& rollback.getCause() instanceof SQLException sql
				&& sql.getSQLState() == null && "Connection is closed".equals(sql.getMessage());
	}

	/**
	 * Hata zincirinin (kendisi ve sebepleri) herhangi bir halkası bağlantı kaybını gösteriyorsa true döner. Zincir
	 * yoksa ({@code null}; örn. {@link TransactionSystemException#getOriginalException()}) sonuç false'tur.
	 */
	private static boolean isConnectionFailure(@Nullable Throwable failure) {
		return causeChain(failure).anyMatch(GlobalExceptionHandler::isConnectionCause);
	}

	/** Bozuk/döngülü cause zinciri hata yanıtını kilitlememeli: en çok {@value #MAX_CAUSE_DEPTH} halka taranır. */
	private static Stream<Throwable> causeChain(@Nullable Throwable failure) {
		return Stream.iterate(failure, Objects::nonNull, Throwable::getCause).limit(MAX_CAUSE_DEPTH);
	}

	/** Zincir halkası bağlantı kaybı mı: kaynak erişilemez/zaman aşımı istisnaları ya da SQLState sınıfı {@code 08} (bağlantı hatası). */
	private static boolean isConnectionCause(Throwable cause) {
		if (cause instanceof DataAccessResourceFailureException || cause instanceof CannotCreateTransactionException
				|| cause instanceof QueryTimeoutException) {
			return true;
		}
		return cause instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("08");
	}

	/** Geçersiz servisler arası olay (üretici/tür uyuşmazlığı, eksik alan): 400. */
	@ExceptionHandler(InvalidInboundEventException.class)
	public ProblemDetail handleInvalidInboundEvent(InvalidInboundEventException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/** Aynı orijinal aynı kullanıcı tarafından zaten yeniden paylaşılmış: 409. */
	@ExceptionHandler(AlreadyRepostedException.class)
	public ProblemDetail handleAlreadyReposted(AlreadyRepostedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Forum yok ya da çağıran için görünmüyor (gizli forum): 404. */
	@ExceptionHandler(ForumNotFoundException.class)
	public ProblemDetail handleForumNotFound(ForumNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/** Forum adresi (slug) kullanımda: 409. */
	@ExceptionHandler(ForumSlugTakenException.class)
	public ProblemDetail handleForumSlugTaken(ForumSlugTakenException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Forum bir oyuna bağlanmadan oluşturulamaz: 400. */
	@ExceptionHandler(ForumGameRequiredException.class)
	public ProblemDetail handleForumGameRequired(ForumGameRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/** Oyunun zaten bir forumu var (oyun başına en fazla bir forum): 409. */
	@ExceptionHandler(ForumGameTakenException.class)
	public ProblemDetail handleForumGameTaken(ForumGameTakenException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Forum konusu kuralı ihlali (ör. başlık zorunlu): 422. */
	@ExceptionHandler(ForumTopicRuleException.class)
	public ProblemDetail handleForumTopicRule(ForumTopicRuleException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** Gönderinin oyunu, forumun oyunuyla uyuşmuyor: 422. */
	@ExceptionHandler(ForumGameMismatchException.class)
	public ProblemDetail handleForumGameMismatch(ForumGameMismatchException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** MODERATOR/ADMIN rolü gerektiren işlemi yetkisiz çağıran denedi: 403. */
	@ExceptionHandler(ModeratorRequiredException.class)
	public ProblemDetail handleModeratorRequired(ModeratorRequiredException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	/** İstenen moderasyon işlemi hedefin mevcut durumunda uygulanamaz (ör. zaten gizli forumu gizleme): 409. */
	@ExceptionHandler(ModerationNotApplicableException.class)
	public ProblemDetail handleModerationNotApplicable(ModerationNotApplicableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Başkasına ait görünür gönderiyi değiştirme girişimi (sahiplik/IDOR denetimi): 403. */
	@ExceptionHandler(PostAccessDeniedException.class)
	public ProblemDetail handlePostAccessDenied(PostAccessDeniedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
	}

	/** Gönderi bu durumda düzenlenemez (gizli ya da repost): 409. */
	@ExceptionHandler(PostNotEditableException.class)
	public ProblemDetail handlePostNotEditable(PostNotEditableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Oyun katalogda yayında değil: 422. */
	@ExceptionHandler(GameNotAvailableException.class)
	public ProblemDetail handleGameNotAvailable(GameNotAvailableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
	}

	/** Oyun kataloğuna (game-service) ulaşılamadı: 503; yalnız sebebin türü loglanır. */
	@ExceptionHandler(GameCatalogUnavailableException.class)
	public ProblemDetail handleGameCatalogUnavailable(GameCatalogUnavailableException exception) {
		log.warn("Game catalog could not be reached: {}", exception.getCause().getClass().getSimpleName());
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}

	/** Geçersiz akış sorgusu (imleç, sıralama, tarih aralığı, arama metni): 400. */
	@ExceptionHandler(InvalidPostQueryException.class)
	public ProblemDetail handleInvalidPostQuery(InvalidPostQueryException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/** Görsel yok ya da gönderiye ait değil: 404. */
	@ExceptionHandler(PostImageNotFoundException.class)
	public ProblemDetail handlePostImageNotFound(PostImageNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/** Gönderi başına görsel sınırı doldu: 409. */
	@ExceptionHandler(PostImageLimitExceededException.class)
	public ProblemDetail handlePostImageLimitExceeded(PostImageLimitExceededException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/** Görsel doğrulama hatası; neden koduna göre 400, 413, 415 ya da 422 döner. */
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

	/** {@code @Version} çakışması (aynı kayda eşzamanlı yazım): 409, istemci yeniden yükleyip dener. */
	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ProblemDetail handleConcurrentModification(ObjectOptimisticLockingFailureException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The resource was modified concurrently. Reload and retry.");
	}

	/** Yetki reddi (ör. servis token'ı sahibi uyuşmazlığı): 403. */
	@ExceptionHandler(AccessDeniedException.class)
	public ProblemDetail handleAccessDenied(AccessDeniedException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access is denied.");
	}

	/** Son çare: beklenmeyen hata loglanır ve ayrıntısız 500 döner. */
	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception exception) {
		log.error("Unexpected error while handling request", exception);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
	}

	/** Doğrulama ihlali: ihlal eden alan adı ve kuralın mesajı. */
	public record FieldViolation(String field, String message) {
	}
}
