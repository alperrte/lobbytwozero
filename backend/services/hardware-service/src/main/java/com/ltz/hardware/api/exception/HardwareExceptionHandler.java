package com.ltz.hardware.api.exception;

import com.ltz.hardware.domain.enums.HardwareInvalidImageReason;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareInvalidImageException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import com.ltz.hardware.domain.exception.HardwareDeliveryUnavailableException;
import com.ltz.hardware.domain.exception.HardwareSyncCapacityException;
import com.ltz.hardware.domain.exception.HardwarePerformanceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Hata yanıtlarını ProblemDetail biçimine çevirir ve {@code code} özelliğini ekler. Yanıtlar
 * {@code private, no-store} önbellek başlığı taşır; 401'de WWW-Authenticate, 429/503'te Retry-After eklenir.
 * Beklenmeyen hatalar kişisel veri sızmasın diye yalnız tür ve konumla loglanır; bütünlük, iyimser kilit
 * ve çakışma hataları 409'a eşlenir.
 */
@Slf4j
@RestControllerAdvice
public class HardwareExceptionHandler extends ResponseEntityExceptionHandler {
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception instanceof MaxUploadSizeExceededException) {
            var reason = HardwareInvalidImageReason.TOO_LARGE;
            return problem(reason.status(), reason.code(), new HardwareInvalidImageException(reason).getMessage());
        }
        return problem(status.value(), HardwareProblems.INVALID_REQUEST, HardwareProblems.INVALID_REQUEST_DETAIL);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Object> invalidInput(IllegalArgumentException exception) {
        return problem(400, HardwareProblems.INVALID_REQUEST, HardwareProblems.INVALID_REQUEST_DETAIL);
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ObjectOptimisticLockingFailureException.class,
            HardwareConflictException.class})
    ResponseEntity<Object> conflict(Exception exception) {
        return problem(409, HardwareProblems.DATA_CONFLICT, HardwareProblems.DATA_CONFLICT_DETAIL);
    }

    @ExceptionHandler(HardwareNotFoundException.class)
    ResponseEntity<Object> notFound(HardwareNotFoundException exception) {
        return problem(404, HardwareProblems.NOT_FOUND, HardwareProblems.NOT_FOUND_DETAIL);
    }

    @ExceptionHandler(HardwareInvalidImageException.class)
    ResponseEntity<Object> invalidImage(HardwareInvalidImageException exception) {
        var reason = exception.getReason();
        return problem(reason.status(), reason.code(), exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception exception) {
        // İleti ve değerler kişisel veri taşıyabilir; yalnız tür ve oluştuğu konum loglanır, ayrıntı DEBUG'dadır.
        var frames = exception.getStackTrace();
        log.error("Beklenmeyen hata: {} ({})", exception.getClass().getName(), frames.length == 0 ? "-" : frames[0]);
        log.debug("Beklenmeyen hata ayrıntısı", exception);
        return problem(500, HardwareProblems.INTERNAL_ERROR, HardwareProblems.INTERNAL_ERROR_DETAIL);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> denied(AccessDeniedException exception) {
        return problem(403, HardwareProblems.ACCESS_DENIED, HardwareProblems.ACCESS_DENIED_DETAIL);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> unauthenticated(AuthenticationException exception) {
        return problem(401, HardwareProblems.AUTHENTICATION_REQUIRED,
                HardwareProblems.AUTHENTICATION_REQUIRED_DETAIL);
    }

    @ExceptionHandler(HardwareRateLimitException.class)
    ResponseEntity<Object> limited(HardwareRateLimitException exception) {
        return problem(429, HardwareProblems.RATE_LIMITED, HardwareProblems.RATE_LIMITED_DETAIL,
                HardwareProblems.RETRY_AFTER_RATE_LIMITED_SECONDS);
    }

    @ExceptionHandler(HardwareDeliveryUnavailableException.class)
    ResponseEntity<Object> unavailable(HardwareDeliveryUnavailableException exception) {
        return problem(503, HardwareProblems.MODERATION_DELIVERY_UNAVAILABLE,
                HardwareProblems.MODERATION_DELIVERY_UNAVAILABLE_DETAIL);
    }

    @ExceptionHandler(HardwareSyncCapacityException.class)
    ResponseEntity<Object> syncCapacity(HardwareSyncCapacityException exception) {
        return problem(429, HardwareProblems.SYNC_RECEIPT_LIMIT_REACHED,
                HardwareProblems.SYNC_RECEIPT_LIMIT_REACHED_DETAIL, HardwareProblems.RETRY_AFTER_SYNC_RECEIPT_SECONDS);
    }

    @ExceptionHandler(HardwarePerformanceUnavailableException.class)
    ResponseEntity<Object> performanceUnavailable(HardwarePerformanceUnavailableException exception) {
        return problem(503, HardwareProblems.PERFORMANCE_SERVICE_UNAVAILABLE,
                HardwareProblems.PERFORMANCE_SERVICE_UNAVAILABLE_DETAIL, HardwareProblems.RETRY_AFTER_PERFORMANCE_SECONDS);
    }

    private static ResponseEntity<Object> problem(int status, String code, String detail, String retryAfterSeconds) {
        var result = problem(status, code, detail);
        return ResponseEntity.status(status).headers(result.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, retryAfterSeconds).body(result.getBody());
    }

    private static ResponseEntity<Object> problem(int status, String code, String detail) {
        var body = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), detail);
        body.setProperty(HardwareProblems.CODE_PROPERTY, code);
        var response = ResponseEntity.status(status)
                .header(HttpHeaders.CACHE_CONTROL, HardwareProblems.CACHE_CONTROL_VALUE);
        if (status == 401) response.header(HttpHeaders.WWW_AUTHENTICATE, HardwareProblems.BEARER);
        return response.body(body);
    }
}
