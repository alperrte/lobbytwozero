package com.ltz.library.api.controller;

import com.ltz.library.api.dto.response.LibraryCollectionPageResponse;
import com.ltz.library.api.dto.response.LibraryStatisticsResponse;
import com.ltz.library.api.dto.response.LibrarySignalPageResponse;
import com.ltz.library.application.service.LibrarySharedReadService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Servis okumaları. Sinyal ucu Auth'un yayımlanmış signals:read sözleşmesidir. Profil uçları eski taslaktır: Auth karar K1
 * gereği delegasyon token'ı üretmez, User kullanıcının kendi at+jwt'siyle public uçları çağırır; bu uçlara token verilemez.
 */
@RestController
@RequestMapping("/internal/v1/library/users/{userId}")
public class LibraryInternalReadController {
    private static final String VIEWER_REQUIRED = "Doğrulanmış görüntüleyen zorunludur.";
    private final LibrarySharedReadService reads;
    public LibraryInternalReadController(LibrarySharedReadService reads) { this.reads = reads; }

    @GetMapping("/entries")
    public ResponseEntity<LibraryCollectionPageResponse> profile(@PathVariable UUID userId, @AuthenticationPrincipal Jwt token,
            @RequestParam(required = false) @Min(LibraryPagination.FIRST_PAGE) Integer page,
            @RequestParam(required = false) @Min(LibraryPagination.MIN_SIZE) @Max(LibraryPagination.MAX_SIZE) Integer size) {
        bound(token, userId, "svc:user-service");
        return response(reads.profile(userId, viewer(token), LibraryPagination.page(page), LibraryPagination.size(size)));
    }

    @GetMapping("/entries/statistics")
    public ResponseEntity<LibraryStatisticsResponse> statistics(@PathVariable UUID userId, @AuthenticationPrincipal Jwt token) {
        bound(token, userId, "svc:user-service");
        return response(reads.statistics(userId, viewer(token)));
    }

    @GetMapping("/recommendation-signals")
    public ResponseEntity<LibrarySignalPageResponse> signals(@PathVariable UUID userId, @AuthenticationPrincipal Jwt token,
            @RequestParam(required = false) @Min(LibraryPagination.FIRST_PAGE) Integer page,
            @RequestParam(required = false) @Min(LibraryPagination.MIN_SIZE) @Max(LibraryPagination.MAX_SIZE) Integer size) {
        // Auth sözleşmesi (talep-01 K2): hesaba bağlı signals:read token'ı; hesap Auth'un imzaladığı account_id claim'inden gelir.
        accountBound(token, userId, "svc:recommendation-service");
        return response(reads.signals(userId, LibraryPagination.page(page), LibraryPagination.size(size)));
    }

    private static void bound(Jwt token, UUID target, String subject) {
        if (!subject.equals(token.getSubject()) || !target.toString().equals(token.getClaims().get("target_user_id")))
            throw new AccessDeniedException("Servis okuma yetkisi geçersiz.");
    }

    private static void accountBound(Jwt token, UUID target, String subject) {
        if (!subject.equals(token.getSubject()) || !target.toString().equals(token.getClaims().get("account_id")))
            throw new AccessDeniedException("Servis okuma yetkisi geçersiz.");
    }

    private static UUID viewer(Jwt token) {
        Object claim = token.getClaims().get("viewer_id");
        if (claim instanceof String value) {
            try {
                UUID id = UUID.fromString(value);
                if (id.toString().equals(value)) return id;
            } catch (IllegalArgumentException _) {
                throw new AccessDeniedException(VIEWER_REQUIRED);
            }
        }
        throw new AccessDeniedException(VIEWER_REQUIRED);
    }

    private static <T> ResponseEntity<T> response(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
}
