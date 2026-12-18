package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.exception.HardwareProblems;
import com.ltz.hardware.application.service.HardwareAccountErasureService;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth servisinin hesap silme çağrısını karşılayan iç (internal) uç nokta.
 * Güvenlik filtresi {@code account:erase} yetkisini ister; controller bunun üstüne token konusunun
 * {@code svc:auth-service} olmasını ve {@code account_id} claim'inin yol parametresiyle aynı olmasını da doğrular.
 * Böylece başka bir servis token'ı veya başka hesap için üretilmiş bir token ile silme yapılamaz.
 */
@RestController
public class HardwareAccountErasureController {
    /** Hesap silme çağrısını yapmasına izin verilen tek servis token konusu. */
    private static final String AUTH_SERVICE_SUBJECT = "svc:auth-service";

    private final HardwareAccountErasureService service;
    public HardwareAccountErasureController(HardwareAccountErasureService service) { this.service = service; }

    /**
     * Hesaba ait donanım verisini siler. Temizlik sınırlı parçalarla yapıldığı için bitmediyse 503 ve
     * Retry-After döner; Auth bitmemiş silmeyi onaylanmış saymaz ve yeniden dener.
     */
    @DeleteMapping("/internal/v1/accounts/{accountId}")
    public ResponseEntity<Object> erase(@PathVariable UUID accountId, @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null || !AUTH_SERVICE_SUBJECT.equals(jwt.getSubject())
                || !accountId.toString().equals(jwt.getClaims().get("account_id"))) {
            throw new AccessDeniedException("Hesap silme bağlantısı gerekli");
        }
        if (!service.erase(accountId)) {
            // Sınırlı toplu temizlik commit edildi; Auth ileri doğru yeniden dener, bitmemiş silme asla onaylanmaz.
            var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    HardwareProblems.ACCOUNT_ERASURE_PENDING_DETAIL);
            problem.setProperty(HardwareProblems.CODE_PROPERTY, HardwareProblems.ACCOUNT_ERASURE_PENDING);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.CACHE_CONTROL, HardwareProblems.CACHE_CONTROL_VALUE)
                    .header(HttpHeaders.RETRY_AFTER, HardwareProblems.RETRY_AFTER_ERASURE_PENDING_SECONDS).body(problem);
        }
        return ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, HardwareProblems.CACHE_CONTROL_VALUE).build();
    }
}
