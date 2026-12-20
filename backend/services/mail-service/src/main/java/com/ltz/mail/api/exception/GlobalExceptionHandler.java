package com.ltz.mail.api.exception;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.TypeMismatchException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ContentTooLargeException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.ltz.mail.domain.exception.MailErrorCode;
import com.ltz.mail.domain.exception.MailException;

import lombok.extern.slf4j.Slf4j;

/**
 * Tüm hatalar RFC 9457 ProblemDetail döner. Gövdeye istek değeri (e-posta, kod, bağlantı), istenen yol, stack trace
 * veya SQL yazılmaz; doğrulama hatalarında yalnız alan adı ve kural kodu bulunur.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String CODE = "code";
    private static final String TOO_LARGE_CODE = "PAYLOAD_TOO_LARGE";
    private static final String TOO_LARGE_DETAIL = "Request body is too large.";
    private static final String MALFORMED = "MALFORMED_REQUEST";

    /** Servisin kendi iş hatalarını {@code MailErrorCode} içindeki HTTP durumu, kod ve açıklamayla döner. */
    @ExceptionHandler(MailException.class)
    ResponseEntity<ProblemDetail> handleMail(MailException exception) {
        MailErrorCode errorCode = exception.errorCode();
        return respond(HttpStatus.valueOf(errorCode.httpStatus()), errorCode.name(), errorCode.detail());
    }

    /** İstek gövdesi boyut sınırını aşınca {@code 413} döner. */
    @ExceptionHandler(ContentTooLargeException.class)
    ResponseEntity<ProblemDetail> handleContentTooLarge() {
        return respond(HttpStatus.CONTENT_TOO_LARGE, TOO_LARGE_CODE, TOO_LARGE_DETAIL);
    }

    /** Token yoksa ya da geçersizse {@code 401} döner; neden geçersiz olduğu söylenmez. */
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleAuthentication() {
        return respond(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required.");
    }

    /** Token geçerli ama bu işleme yetkisi yoksa {@code 403} döner. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied() {
        return respond(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access to this resource is denied.");
    }

    /** Beklenmeyen her hatada ayrıntı vermeden {@code 500} döner ve yalnız hata türünü loglar. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception) {
        // Yığın izi içerik/adres taşıyabilecek veri sızdırmasın diye yalnız tür loglanır.
        log.error("Unhandled exception type={}", exception.getClass().getName());
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred.");
    }

    /**
     * Bean Validation hatasında {@code 400} ve hatalı alanların listesini (alan adı + kural kodu, değer yok) döner.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<Map<String, String>> violations = new ArrayList<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            violations.add(Map.of("field", error.getField(), CODE, String.valueOf(error.getCode())));
        }
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed.");
        body.setProperty("errors", violations);
        return ResponseEntity.badRequest().body(body);
    }

    /** Okunamayan gövdede (bozuk JSON, bilinmeyen alan) {@code 400}; asıl neden boyut sınırıysa {@code 413} döner. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException exception,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        // Chunked gövdede sınır okuma sırasında aşılırsa JSON ayrıştırıcısı hatayı sarmalar; asıl nedene bakılır.
        if (NestedExceptionUtils.getMostSpecificCause(exception) instanceof ContentTooLargeException) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                    .body(problem(HttpStatus.CONTENT_TOO_LARGE, TOO_LARGE_CODE, TOO_LARGE_DETAIL));
        }
        return ResponseEntity.badRequest()
                .body(problem(HttpStatus.BAD_REQUEST, MALFORMED, "Request body could not be read."));
    }

    /** Geçersiz path değeri (ör. UUID olmayan accountId) geri yansıtılmadan 400 döner. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException exception, HttpHeaders headers,
                                                        HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest()
                .body(problem(HttpStatus.BAD_REQUEST, MALFORMED, "A request parameter is invalid."));
    }

    /** Spring'in varsayılan 404 gövdesi istenen yolu geri yansıtır; sabit metin döner. */
    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException exception,
                                                                    HttpHeaders headers, HttpStatusCode status,
                                                                    WebRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "The requested resource was not found."));
    }

    /** ProblemDetail gövdeli hata yanıtı oluşturur. */
    private static ResponseEntity<ProblemDetail> respond(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status).body(problem(status, code, detail));
    }

    /** Durum, sabit açıklama ve {@code code} alanı olan ProblemDetail kurar. */
    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, code);
        return problem;
    }
}
