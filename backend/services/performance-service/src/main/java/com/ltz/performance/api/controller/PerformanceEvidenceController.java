package com.ltz.performance.api.controller;

import com.ltz.performance.api.dto.response.PerformanceEvidenceResponse;
import com.ltz.performance.application.service.PerformanceEvidenceService;
import com.ltz.performance.domain.entity.MeasurementContext;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recommendation-service için hesap bağlı FPS kanıtı (servis-servis, {@code /internal}). Yalnız {@code svc:recommendation-service}
 * konusu ve istenen hesapla eşleşen {@code account_id} talebi olan servis token'ı kabul edilir; böylece bir servis başka
 * hesabın ölçümünü okuyamaz (IDOR). Yanıt kişisel veri içerdiğinden önbelleğe alınmaz.
 */
@RestController
public class PerformanceEvidenceController {
    private static final String RECOMMENDATION_SUBJECT = "svc:recommendation-service";

    private final PerformanceEvidenceService service;
    public PerformanceEvidenceController(PerformanceEvidenceService service) { this.service = service; }

    @GetMapping("/internal/v1/accounts/{accountId}/games/{gameId}/performance-evidence")
    public ResponseEntity<PerformanceEvidenceResponse> evidence(@PathVariable UUID accountId, @PathVariable UUID gameId,
            @RequestParam UUID hardwareProfileId, @RequestParam long hardwareProfileVersion, @RequestParam String resolution,
            @RequestParam String graphicsPreset, @RequestParam String renderingMode, @AuthenticationPrincipal Jwt jwt) {
        PerformanceControllerSupport.requireBinding(jwt, RECOMMENDATION_SUBJECT, accountId);
        var context = new MeasurementContext(hardwareProfileVersion, resolution, graphicsPreset, renderingMode);
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, PerformanceControllerSupport.NO_STORE)
                .body(service.evidence(accountId, gameId, hardwareProfileId, context));
    }
}
