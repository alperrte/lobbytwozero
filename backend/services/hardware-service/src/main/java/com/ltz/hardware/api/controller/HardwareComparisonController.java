package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.CompareHardwareComponentsRequest;
import com.ltz.hardware.api.dto.request.CompareHardwareIdsRequest;
import com.ltz.hardware.api.dto.request.CompareProductInsightsRequest;
import com.ltz.hardware.api.dto.response.ComparisonInsightsResponse;
import com.ltz.hardware.api.dto.response.HardwareComparisonResponse;
import com.ltz.hardware.api.dto.response.HardwareProfileComparisonItem;
import com.ltz.hardware.api.dto.response.HardwareTechnicalComparisonItem;
import com.ltz.hardware.application.service.HardwareComparisonService;
import com.ltz.hardware.application.service.HardwareComparisonInsightService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HW-09: Profil, bileşen ve katalog ürünü karşılaştırmaları ile ürünler arası ölçüt bazlı içgörü. */
@RestController
@RequestMapping("/api/v1/hardware/comparisons")
public class HardwareComparisonController {
    private final HardwareComparisonService service;
    private final HardwareComparisonInsightService insightService;
    public HardwareComparisonController(HardwareComparisonService service, HardwareComparisonInsightService insightService) {
        this.service = service;
        this.insightService = insightService;
    }

    @PostMapping("/profiles")
    @Operation(summary = "HW-09: İki owner profilin kayıt/adet ve bilinen kapasite özeti")
    public ResponseEntity<HardwareComparisonResponse<HardwareProfileComparisonItem>> profiles(
            @Valid @RequestBody CompareHardwareIdsRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.profiles(request));
    }

    @PostMapping("/components")
    @Operation(summary = "HW-09: Aynı kategoride iki owner bileşeninin kayıtlı teknik değerleri")
    public ResponseEntity<HardwareComparisonResponse<HardwareTechnicalComparisonItem>> components(
            @Valid @RequestBody CompareHardwareComponentsRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.components(request));
    }

    @PostMapping("/catalog-products")
    @Operation(summary = "HW-09: Aynı kategoride iki aktif genel katalog modelinin teknik değerleri")
    public ResponseEntity<HardwareComparisonResponse<HardwareTechnicalComparisonItem>> products(
            @Valid @RequestBody CompareHardwareIdsRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.catalogProducts(request));
    }

    @PostMapping("/catalog-products/insights")
    @Operation(summary = "HW-09: 2-4 aktif katalog modeli için ölçüt bazlı karşılaştırma içgörüsü")
    public ResponseEntity<ComparisonInsightsResponse> insights(@Valid @RequestBody CompareProductInsightsRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(insightService.catalogProducts(request));
    }
}
