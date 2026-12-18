package com.ltz.recommendation.api.controller;

import com.ltz.recommendation.application.service.PersonalizedRecommendationService;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth servisinin hesap silme olayında çağırdığı dahili uç; yalnız hesaba bağlı servis token'ı
 * (svc:auth-service) kabul eder ve o hesabın öneri geçmişini siler.
 */
@RestController
public class RecommendationAccountErasureController {
    private static final String AUTH_SERVICE_SUBJECT = "svc:auth-service";
    private static final String ACCOUNT_BINDING_REQUIRED = "Account binding required";
    private final PersonalizedRecommendationService service;
    public RecommendationAccountErasureController(PersonalizedRecommendationService service) { this.service = service; }

    @DeleteMapping("/internal/v1/accounts/{accountId}")
    public ResponseEntity<Void> erase(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID accountId) {
        if (!AUTH_SERVICE_SUBJECT.equals(jwt.getSubject()) || !accountId.toString().equals(jwt.getClaims().get("account_id"))) {
            throw new AccessDeniedException(ACCOUNT_BINDING_REQUIRED);
        }
        service.erase(accountId);
        return ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, ControllerSupport.NO_STORE).build();
    }
}
