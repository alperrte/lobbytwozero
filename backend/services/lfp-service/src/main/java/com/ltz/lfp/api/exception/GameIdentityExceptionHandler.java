package com.ltz.lfp.api.exception;

import com.ltz.lfp.api.controller.GameIdentityController;
import com.ltz.lfp.domain.exception.GameIdentityException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * GAME-26 iç uçlarının ProblemDetail hataları (kod: {@code code}). Genel işleyicinin Exception yakalayıcısından önce
 * çalışır.
 */
@RestControllerAdvice(assignableTypes = GameIdentityController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GameIdentityExceptionHandler {
    @ExceptionHandler(GameIdentityException.class)
    public ProblemDetail identity(GameIdentityException error) { return problem(error); }

    /** Bozuk gövde ya da yol parametresi de sözleşmedeki hata koduyla döner. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail invalid() {
        return problem(new GameIdentityException(400, GameIdentityException.INVALID));
    }

    /** Kilit zaman aşımı, bağlantı veya transaction hatası boş/sıfır sonuç sayılmaz; 503'tür. */
    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ProblemDetail unavailable() {
        return problem(new GameIdentityException(503, GameIdentityException.UNAVAILABLE));
    }

    /** Genel işleyicinin kullanıcı uçları için de aynı kodlu yanıtı vermesini sağlar. */
    public static ProblemDetail problem(GameIdentityException error) {
        var status = HttpStatus.valueOf(error.status());
        var problem = ProblemDetail.forStatusAndDetail(status, switch (error.code()) {
            case GameIdentityException.INVALID -> "Geçersiz kimlik operasyonu isteği.";
            case GameIdentityException.NOT_FOUND -> "Kimlik operasyonu bulunamadı.";
            case GameIdentityException.UNAVAILABLE -> "Kimlik koordinasyonu geçici olarak kullanılamıyor.";
            case GameIdentityException.IN_PROGRESS ->
                    "Oyun için bir kimlik düzeltme işlemi sürüyor; daha sonra yeniden deneyin.";
            default -> "İstek mevcut durumla çakışıyor.";
        });
        problem.setProperty("code", error.code());
        return problem;
    }
}
