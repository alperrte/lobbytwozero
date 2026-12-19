package com.ltz.recommendation.domain.exception;

/**
 * HTTP durum kodu ve sabit hata kodu taşıyan servis hatası; RecommendationExceptionHandler bunu
 * ProblemDetail'e çevirir.
 */
public class RecommendationRequestException extends RuntimeException {
    private final int status;
    private final String code;

    public RecommendationRequestException(int status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    public int status() { return status; }
    public String code() { return code; }
}
