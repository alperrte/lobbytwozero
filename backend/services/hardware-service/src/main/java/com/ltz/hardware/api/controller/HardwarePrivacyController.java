package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.PagingLimits;
import com.ltz.hardware.api.dto.request.UpdateHardwarePrivacyRequest;
import com.ltz.hardware.api.dto.response.HardwarePrivacyResponse;
import com.ltz.hardware.api.dto.response.SharedHardwareProfileResponse;
import com.ltz.hardware.application.service.HardwarePrivacyService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HW-08: Profil gizlilik kurallarının okunması/güncellenmesi ve görüntüleyiciye göre süzülmüş paylaşım görünümü.
 * Kurallar yalnız profil sahibine açıktır; {@code shared} görünümü ise başka kullanıcılar için de çağrılabilir ve
 * dönen alanlar servis katmanında görüntüleyiciye göre süzülür.
 */
@RestController
@RequestMapping("/api/v1/hardware/profiles/{profileId}")
public class HardwarePrivacyController {
    private final HardwarePrivacyService service;

    public HardwarePrivacyController(HardwarePrivacyService service) { this.service = service; }

    @GetMapping("/privacy")
    @Operation(summary = "HW-08: Owner gizlilik kurallarını okur; eksik kurallar PRIVATE")
    public ResponseEntity<HardwarePrivacyResponse> get(@PathVariable UUID profileId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.get(profileId));
    }

    @PutMapping("/privacy")
    @Operation(summary = "HW-08: Owner gizlilik kurallarını aggregate sürümüyle değiştirir")
    public ResponseEntity<HardwarePrivacyResponse> update(@PathVariable UUID profileId,
            @Valid @RequestBody UpdateHardwarePrivacyRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.update(profileId, request));
    }

    @GetMapping("/shared")
    @Operation(summary = "HW-08: Yerel kurallar ve güvenilir dış kararla filtrelenmiş paylaşım")
    public ResponseEntity<SharedHardwareProfileResponse> shared(@PathVariable UUID profileId,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.shared(profileId, page, size));
    }
}
