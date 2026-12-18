package com.ltz.recommendation.api.controller;

import com.ltz.recommendation.api.dto.request.HardwareAssessmentRequest;
import com.ltz.recommendation.api.dto.response.HardwareAssessmentResponse;
import com.ltz.recommendation.application.service.HardwareAssessmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tek oyun için donanım değerlendirmesi (POST /hardware/assessments) ucunu sunar; kimliği yalnız
 * doğrulanmış JWT'den alır ve işi HardwareAssessmentService'e devreder.
 */
@RestController
public class HardwareAssessmentController {
    private final HardwareAssessmentService service;
    public HardwareAssessmentController(HardwareAssessmentService service) { this.service = service; }

    @PostMapping("/api/v1/recommendation/hardware/assessments")
    public ResponseEntity<HardwareAssessmentResponse> assess(@AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid HardwareAssessmentRequest request) {
        var result = service.assess(ControllerSupport.actor(jwt), request.hardwareProfileId(), request.gameId(), request.platform(),
                request.resolution(), request.graphicsPreset(), request.renderingMode());
        return ControllerSupport.noStore(HardwareAssessmentResponse.from(result));
    }
}
