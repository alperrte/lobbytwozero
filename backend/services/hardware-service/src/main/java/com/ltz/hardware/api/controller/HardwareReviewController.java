package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.CreateHardwareReviewRequest;
import com.ltz.hardware.api.dto.request.PagingLimits;
import com.ltz.hardware.api.dto.request.UpdateHardwareReviewRequest;
import com.ltz.hardware.api.dto.response.HardwareOwnReviewPageResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewPageResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewResponse;
import com.ltz.hardware.application.service.HardwareReviewService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HW-12: Genel katalog ürünleri için yorum oluşturma, listeleme, güncelleme ve silme.
 * Doğrulanmış kullanıcı ister; yorumu yalnız yazarı güncelleyebilir veya silebilir (servis katmanında kontrol edilir).
 */
@RestController
@RequestMapping("/api/v1/hardware")
public class HardwareReviewController {
    private final HardwareReviewService service;
    public HardwareReviewController(HardwareReviewService service) { this.service = service; }

    @PostMapping("/catalog/products/{productId}/reviews")
    @Operation(summary = "HW-12: Aktif genel ürüne owner yorumu ekler")
    public ResponseEntity<HardwareReviewResponse> create(@PathVariable UUID productId,
            @Valid @RequestBody CreateHardwareReviewRequest request, HttpServletRequest servlet) {
        var result = service.create(productId, request, servlet.getRemoteAddr());
        return ResponseEntity.created(URI.create("/api/v1/hardware/reviews/" + result.id()))
                .cacheControl(CacheControl.noStore().cachePrivate()).body(result);
    }

    @GetMapping("/catalog/products/{productId}/reviews")
    @Operation(summary = "HW-12: Görünürlük/engel filtresinden sonra yorumları ve puan özetini sayfalar")
    public ResponseEntity<HardwareReviewPageResponse> list(@PathVariable UUID productId,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.list(productId, page, size));
    }

    @GetMapping("/reviews/mine")
    @Operation(summary = "HW-12: Yalnız owner'ın silinmemiş yorumlarını sayfalar")
    public ResponseEntity<HardwareOwnReviewPageResponse> mine(
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.mine(page, size));
    }

    @GetMapping("/reviews/{reviewId}")
    @Operation(summary = "HW-12: Owner veya güvenilir audience kararıyla erişilebilir yorum detayı")
    public ResponseEntity<HardwareReviewResponse> detail(@PathVariable UUID reviewId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(service.detail(reviewId));
    }

    @PutMapping("/reviews/{reviewId}")
    @Operation(summary = "HW-12: Owner yalnız VISIBLE yorumunu sürümle günceller")
    public ResponseEntity<HardwareReviewResponse> update(@PathVariable UUID reviewId,
            @Valid @RequestBody UpdateHardwareReviewRequest request, HttpServletRequest servlet) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(service.update(reviewId, request, servlet.getRemoteAddr()));
    }

    @DeleteMapping("/reviews/{reviewId}")
    @Operation(summary = "HW-12: Owner yorumunu soft-delete eder ve metin/puanı temizler")
    public ResponseEntity<Void> delete(@PathVariable UUID reviewId, @RequestParam @PositiveOrZero long reviewVersion,
            HttpServletRequest servlet) {
        service.delete(reviewId, reviewVersion, servlet.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }
}
