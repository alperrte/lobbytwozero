package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.ModerateHardwareReviewRequest;
import com.ltz.hardware.api.dto.request.PagingLimits;
import com.ltz.hardware.api.dto.response.HardwareReviewModerationDetailResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewModerationResponse;
import com.ltz.hardware.application.service.HardwareReviewModerationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HW-13: Yetkili moderatör için yorum raporları ve HIDE/RESTORE aksiyonu. Doğrulanmış kullanıcının ayrıca
 * moderasyon iznine sahip olması gerekir; bu denetim güvenlik yapılandırmasında yol bazında yapılır.
 */
@RestController
@RequestMapping("/api/v1/hardware/moderation/reviews/{reviewId}")
public class HardwareReviewModerationController {
    private final HardwareReviewModerationService service;
    public HardwareReviewModerationController(HardwareReviewModerationService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "HW-13: Yetkili moderatör için kaynak hedefi ve sayfalı raporlar")
    public ResponseEntity<HardwareReviewModerationDetailResponse> detail(@PathVariable UUID reviewId,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.detail(reviewId, page, size));
    }

    @PostMapping("/actions")
    @Operation(summary = "HW-13: Gerekçeli/version kontrollü HIDE veya RESTORE; audit ve PENDING notice atomik")
    public ResponseEntity<HardwareReviewModerationResponse> apply(@PathVariable UUID reviewId,
            @Valid @RequestBody ModerateHardwareReviewRequest request, HttpServletRequest servlet) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(service.apply(reviewId, request, servlet.getRemoteAddr()));
    }
}
