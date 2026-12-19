package com.ltz.recommendation.api.exception;

import com.ltz.recommendation.domain.exception.RecommendationRequestException;
import com.ltz.recommendation.domain.exception.RecommendationUnavailableException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Servis hatalarını ProblemDetail biçimine çevirir; hata yanıtları da Cache-Control no-store taşır ve
 * 429/503 için Retry-After ekler.
 */
@RestControllerAdvice
public class RecommendationExceptionHandler {
    /** Hata gövdesi de kullanıcıya özel sayılır; önbelleğe alınmaz. */
    private static final String NO_STORE = "private, no-store";
    private static final String RETRY_AFTER_SECONDS = "60";

    @ExceptionHandler(RecommendationRequestException.class)
    ResponseEntity<ProblemDetail> request(RecommendationRequestException exception) { return problem(exception.status(), exception.code()); }

    @ExceptionHandler({IllegalArgumentException.class, org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    ResponseEntity<ProblemDetail> invalid(Exception exception) { return problem(400, "INVALID_REQUEST"); }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> denied(AccessDeniedException exception) { return problem(403, "ACCESS_DENIED"); }

    @ExceptionHandler({RecommendationUnavailableException.class, org.springframework.dao.DataAccessException.class})
    ResponseEntity<ProblemDetail> unavailable(Exception exception) { return problem(503, "RECOMMENDATION_UNAVAILABLE"); }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception exception) { return problem(500, "INTERNAL_ERROR"); }

    private static ResponseEntity<ProblemDetail> problem(int status, String code) {
        var body = ProblemDetail.forStatus(status);
        body.setProperty("code", code);
        var response = ResponseEntity.status(status).header(HttpHeaders.CACHE_CONTROL, NO_STORE);
        if (status == 429 || status == 503) response.header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
        return response.body(body);
    }
}
