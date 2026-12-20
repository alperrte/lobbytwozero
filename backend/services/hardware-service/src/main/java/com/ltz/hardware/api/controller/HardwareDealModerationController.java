package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.response.HardwareDealModerationDetailResponse;
import com.ltz.hardware.application.service.HardwareDealModerationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HW-14: Yetkili moderatör için kampanya gönderisi ayrıntısı. Moderasyon izni güvenlik yapılandırmasında yol
 * bazında denetlenir; karar yönetim servisinden gelir.
 */
@RestController
@RequestMapping("/api/v1/hardware/moderation/deals/{postId}")
@RequiredArgsConstructor
public class HardwareDealModerationController {
    private final HardwareDealModerationService service;

    @GetMapping
    @Operation(summary = "HW-14: Yetkili moderatör için gönderi ve sayfalı raporlar")
    public ResponseEntity<HardwareDealModerationDetailResponse> detail(@PathVariable UUID postId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(service.detail(postId, page, size));
    }
}
