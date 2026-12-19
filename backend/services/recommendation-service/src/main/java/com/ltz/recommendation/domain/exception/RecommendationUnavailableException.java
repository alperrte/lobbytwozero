package com.ltz.recommendation.domain.exception;

/**
 * Öneri algoritması kullanılamadığında fırlatılır; fail-closed olarak 503 RECOMMENDATION_UNAVAILABLE
 * döner, kısmi sonuç üretilmez.
 */
public class RecommendationUnavailableException extends RuntimeException {
    public RecommendationUnavailableException() {
        super("Recommendation algorithm is unavailable");
    }
}
