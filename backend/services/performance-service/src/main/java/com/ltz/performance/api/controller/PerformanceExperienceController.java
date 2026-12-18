package com.ltz.performance.api.controller;

import com.ltz.performance.api.dto.request.ExperienceConsentRequest;
import com.ltz.performance.api.dto.request.ExperiencePublishRequest;
import com.ltz.performance.api.dto.request.ExperienceUpdateRequest;
import com.ltz.performance.api.dto.response.ExperiencePageResponse;
import com.ltz.performance.api.dto.response.ExperiencePreviewResponse;
import com.ltz.performance.api.dto.response.MyExperienceResponse;
import com.ltz.performance.application.port.CurrentActor;
import com.ltz.performance.application.service.PerformanceExperienceService;
import com.ltz.performance.domain.enums.GraphicsPreset;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * PERF-22: topluluğa açık donanım + FPS deneyimleri (önizleme, açık onayla yayımlama, keşif, düzenleme, geri çekme).
 * Yetkilendirme ve sahiplik kontrolü servis katmanındadır; denetleyici yalnız çağıranın kimliğini ve Bearer'ı iletir
 * (donanım özeti çağıranın kendi yetkisiyle Hardware'dan okunur).
 */
@RestController
@RequestMapping("/api/v1/performance/experiences")
public class PerformanceExperienceController {
    private final PerformanceExperienceService experiences;
    private final CurrentActor actor;

    public PerformanceExperienceController(PerformanceExperienceService experiences, CurrentActor actor) {
        this.experiences = experiences;
        this.actor = actor;
    }

    @GetMapping("/preview")
    @Operation(summary = "PERF-22: Seçilen bilgisayarın yayında görünecek donanım özeti; kayıt yapmaz")
    public ResponseEntity<ExperiencePreviewResponse> preview(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization, @RequestParam UUID hardwareProfileId) {
        actor.requireUserId(); // kimlik doğrulaması; önizleme kullanıcıya özgü veri saklamaz
        return PerformanceControllerSupport.privateResponse(experiences.preview(authorization, hardwareProfileId));
    }

    @PostMapping
    @Operation(summary = "PERF-22: Açık onayla deneyim yayımlar; aynı clientRequestId tekrarı idempotent (200)")
    public ResponseEntity<MyExperienceResponse> publish(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody ExperiencePublishRequest request, HttpServletRequest servlet) {
        var result = experiences.publish(actor.requireUserId(), authorization, request, servlet.getRemoteAddr());
        return result.created() ? PerformanceControllerSupport.createdResponse(result.experience())
                : PerformanceControllerSupport.privateResponse(result.experience());
    }

    @GetMapping
    @Operation(summary = "PERF-22: Bir oyunun yayımlanmış deneyimleri; hardwareProfileId verilirse benzer sistemler öne alınır")
    public ResponseEntity<ExperiencePageResponse> discover(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization, @RequestParam(required = false) UUID gameId,
            @RequestParam(required = false) UUID hardwareProfileId,
            @RequestParam(required = false) @Pattern(regexp = "^\\d{3,5}x\\d{3,5}$") String resolution,
            @RequestParam(required = false) GraphicsPreset graphicsPreset,
            @RequestParam(defaultValue = "false") boolean similarOnly,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PerformanceControllerSupport.privateResponse(experiences.discover(actor.requireUserId(), authorization,
                new PerformanceExperienceService.DiscoveryFilter(gameId, hardwareProfileId, resolution, graphicsPreset,
                        similarOnly, page, size)));
    }

    @GetMapping("/mine")
    @Operation(summary = "PERF-22: Çağıranın paylaştığı deneyimler (yayında ve yayından kaldırılmış)")
    public ResponseEntity<List<MyExperienceResponse>> mine() {
        return PerformanceControllerSupport.privateResponse(experiences.mine(actor.requireUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "PERF-22: Sahibi çözünürlük, ayar, ortalama FPS ve notu düzenler; donanım özeti değişmez")
    public ResponseEntity<MyExperienceResponse> update(@PathVariable UUID id,
            @Valid @RequestBody ExperienceUpdateRequest request, HttpServletRequest servlet) {
        return PerformanceControllerSupport.privateResponse(
                experiences.update(actor.requireUserId(), id, request, servlet.getRemoteAddr()));
    }

    @PostMapping("/{id}/unpublish")
    @Operation(summary = "PERF-22: Deneyimi yayından kaldırır; keşiften hemen çıkar, idempotent")
    public ResponseEntity<MyExperienceResponse> unpublish(@PathVariable UUID id, HttpServletRequest servlet) {
        return PerformanceControllerSupport.privateResponse(
                experiences.unpublish(actor.requireUserId(), id, servlet.getRemoteAddr()));
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "PERF-22: Yayından kaldırılmış deneyimi yeni açık onayla tekrar yayımlar")
    public ResponseEntity<MyExperienceResponse> republish(@PathVariable UUID id,
            @Valid @RequestBody ExperienceConsentRequest request, HttpServletRequest servlet) {
        return PerformanceControllerSupport.privateResponse(experiences.republish(actor.requireUserId(), id,
                Boolean.TRUE.equals(request.consent()), servlet.getRemoteAddr()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "PERF-22: Deneyimi kalıcı siler; yalnız sahibi")
    public ResponseEntity<Void> delete(@PathVariable UUID id, HttpServletRequest servlet) {
        experiences.delete(actor.requireUserId(), id, servlet.getRemoteAddr());
        return PerformanceControllerSupport.noContent();
    }
}
