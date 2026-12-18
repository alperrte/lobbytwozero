package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.CreateDealCommentRequest;
import com.ltz.hardware.api.dto.request.CreateDealPostRequest;
import com.ltz.hardware.api.dto.request.CreateDealReportRequest;
import com.ltz.hardware.api.dto.request.DealLinkPreviewRequest;
import com.ltz.hardware.api.dto.request.PagingLimits;
import com.ltz.hardware.api.dto.request.UpdateDealPostRequest;
import com.ltz.hardware.api.dto.response.DealCommentPageResponse;
import com.ltz.hardware.api.dto.response.DealCommentResponse;
import com.ltz.hardware.api.dto.response.DealImageInfo;
import com.ltz.hardware.api.dto.response.DealLinkPreviewResponse;
import com.ltz.hardware.api.dto.response.DealPostPageResponse;
import com.ltz.hardware.api.dto.response.DealPostResponse;
import com.ltz.hardware.api.dto.response.DealReportResponse;
import com.ltz.hardware.api.dto.response.DealVoteResponse;
import com.ltz.hardware.application.service.HardwareDealCommentService;
import com.ltz.hardware.application.service.HardwareDealImageService;
import com.ltz.hardware.application.service.HardwareDealLinkPreviewService;
import com.ltz.hardware.application.service.HardwareDealPostService;
import com.ltz.hardware.application.service.HardwareDealReportService;
import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealSort;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Kampanya forumu: gönderi, görsel, oy, yorum, rapor ve bağlantı önizleme uç noktaları.
 * Her uç nokta doğrulanmış kullanıcı ister; rol gerekmez. İstemci IP'si servis katmanına hız sınırı için iletilir;
 * sahiplik (IDOR) ve sürüm kontrolleri controller'da değil servislerde yapılır.
 */
@RestController
@RequestMapping("/api/v1/hardware/deal-posts")
public class HardwareDealPostController {
    /** Forum listeleri için sayfa boyutu üst sınırı; katalog listelerinden (100) bilerek daha düşüktür. */
    private static final int MAX_PAGE_SIZE = 50;
    /** Gönderi arama sorgusunun en çok karakter sayısı. */
    private static final int SEARCH_QUERY_MAX_LENGTH = 80;

    private final HardwareDealPostService posts;
    private final HardwareDealCommentService comments;
    private final HardwareDealReportService reports;
    private final HardwareDealImageService images;
    private final HardwareDealLinkPreviewService previews;

    public HardwareDealPostController(HardwareDealPostService posts, HardwareDealCommentService comments,
            HardwareDealReportService reports, HardwareDealImageService images,
            HardwareDealLinkPreviewService previews) {
        this.posts = posts;
        this.images = images;
        this.previews = previews;
        this.comments = comments;
        this.reports = reports;
    }

    private static ResponseEntity.BodyBuilder ok() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate());
    }

    @PostMapping
    @Operation(summary = "Kampanya forumu: kullanıcı gönderisi oluşturur")
    public ResponseEntity<DealPostResponse> create(@Valid @RequestBody CreateDealPostRequest request,
            HttpServletRequest servlet) {
        var result = posts.create(request, servlet.getRemoteAddr());
        return ResponseEntity.created(URI.create("/api/v1/hardware/deal-posts/" + result.id()))
                .cacheControl(CacheControl.noStore().cachePrivate()).body(result);
    }

    @PostMapping("/link-preview")
    @Operation(summary = "Kampanya forumu: izinli mağaza bağlantısından başlık/açıklama/görsel önerisi (kaydetmez)")
    public ResponseEntity<DealLinkPreviewResponse> linkPreview(@Valid @RequestBody DealLinkPreviewRequest request,
            HttpServletRequest servlet) {
        return ok().body(previews.preview(request.url(), servlet.getRemoteAddr()));
    }

    @GetMapping
    @Operation(summary = "Kampanya forumu: gönderileri yeni/popüler/yorumlanan sıralamasıyla sayfalar")
    public ResponseEntity<DealPostPageResponse> list(@RequestParam(defaultValue = "NEW") DealSort sort,
            @RequestParam(required = false) DealCategory category,
            @RequestParam(required = false) @Size(max = SEARCH_QUERY_MAX_LENGTH) String q,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ok().body(posts.list(sort, category, q, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Kampanya forumu: gönderi detayı")
    public ResponseEntity<DealPostResponse> detail(@PathVariable UUID id) {
        return ok().body(posts.detail(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Kampanya forumu: owner gönderisini sürümle günceller")
    public ResponseEntity<DealPostResponse> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateDealPostRequest request, HttpServletRequest servlet) {
        return ok().body(posts.update(id, request, servlet.getRemoteAddr()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Kampanya forumu: owner gönderisini soft-delete eder")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam @PositiveOrZero long postVersion,
            HttpServletRequest servlet) {
        posts.delete(id, postVersion, servlet.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }

    @PutMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Kampanya forumu: owner gönderisine görsel ekler/değiştirir (JPEG/PNG, en çok 2 MiB)")
    public ResponseEntity<DealImageInfo> putImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
            HttpServletRequest servlet) throws IOException {
        return ok().body(images.put(id, file.getBytes(), servlet.getRemoteAddr()));
    }

    /**
     * Görsel kullanıcı içeriğidir: nosniff ve {@code sandbox} CSP ile sunulur, böylece tarayıcı içeriği
     * betik/belge olarak yorumlamaz.
     */
    @GetMapping("/{id}/image")
    @Operation(summary = "Kampanya forumu: gönderi görselinin baytları")
    public ResponseEntity<byte[]> image(@PathVariable UUID id) {
        var image = images.content(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.mimeType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(image.content());
    }

    @DeleteMapping("/{id}/image")
    @Operation(summary = "Kampanya forumu: owner gönderisinin görselini siler (idempotent)")
    public ResponseEntity<Void> deleteImage(@PathVariable UUID id, HttpServletRequest servlet) {
        images.delete(id, servlet.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }

    @PutMapping("/{id}/vote")
    @Operation(summary = "Kampanya forumu: gönderiye upvote/downvote verir; yön değişimi dahil idempotent")
    public ResponseEntity<DealVoteResponse> vote(@PathVariable UUID id,
            @RequestParam(defaultValue = "UP") DealVoteDirection direction, HttpServletRequest servlet) {
        return ok().body(posts.vote(id, direction, servlet.getRemoteAddr()));
    }

    @DeleteMapping("/{id}/vote")
    @Operation(summary = "Kampanya forumu: oyu geri alır (idempotent)")
    public ResponseEntity<DealVoteResponse> unvote(@PathVariable UUID id, HttpServletRequest servlet) {
        return ok().body(posts.unvote(id, servlet.getRemoteAddr()));
    }

    @GetMapping("/{id}/comments")
    @Operation(summary = "Kampanya forumu: kök yorumları yanıtlarıyla sayfalar")
    public ResponseEntity<DealCommentPageResponse> comments(@PathVariable UUID id,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return ok().body(comments.list(id, page, size));
    }

    @PostMapping("/{id}/comments")
    @Operation(summary = "Kampanya forumu: yorum veya tek seviye yanıt ekler")
    public ResponseEntity<DealCommentResponse> addComment(@PathVariable UUID id,
            @Valid @RequestBody CreateDealCommentRequest request, HttpServletRequest servlet) {
        var result = comments.create(id, request, servlet.getRemoteAddr());
        return ResponseEntity.created(URI.create("/api/v1/hardware/deal-posts/" + id + "/comments/" + result.id()))
                .cacheControl(CacheControl.noStore().cachePrivate()).body(result);
    }

    @DeleteMapping("/{id}/comments/{commentId}")
    @Operation(summary = "Kampanya forumu: owner yorumunu soft-delete eder")
    public ResponseEntity<Void> deleteComment(@PathVariable UUID id, @PathVariable UUID commentId,
            @RequestParam @PositiveOrZero long commentVersion, HttpServletRequest servlet) {
        comments.delete(id, commentId, commentVersion, servlet.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }

    @PostMapping("/{id}/reports")
    @Operation(summary = "Kampanya forumu: gönderiyi raporlar")
    public ResponseEntity<DealReportResponse> reportPost(@PathVariable UUID id,
            @Valid @RequestBody CreateDealReportRequest request, HttpServletRequest servlet) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore().cachePrivate())
                .body(reports.reportPost(id, request, servlet.getRemoteAddr()));
    }

    @PostMapping("/{id}/comments/{commentId}/reports")
    @Operation(summary = "Kampanya forumu: yorumu raporlar")
    public ResponseEntity<DealReportResponse> reportComment(@PathVariable UUID id, @PathVariable UUID commentId,
            @Valid @RequestBody CreateDealReportRequest request, HttpServletRequest servlet) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore().cachePrivate())
                .body(reports.reportComment(id, commentId, request, servlet.getRemoteAddr()));
    }
}
