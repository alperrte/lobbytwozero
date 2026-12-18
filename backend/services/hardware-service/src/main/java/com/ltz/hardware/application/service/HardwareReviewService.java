package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateHardwareReviewRequest;
import com.ltz.hardware.api.dto.request.UpdateHardwareReviewRequest;
import com.ltz.hardware.api.dto.response.HardwareOwnReviewPageResponse;
import com.ltz.hardware.api.dto.response.HardwareProductResponse.CatalogReviewSummary;
import com.ltz.hardware.api.dto.response.HardwareReviewPageResponse;
import com.ltz.hardware.api.dto.response.HardwareReviewResponse;
import com.ltz.hardware.api.dto.response.ReviewProductSummary;
import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewSearch;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.util.UUID;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Genel katalog ürünleri için yorum akışı. Yazma işlemleri hız sınırına (20/dk) ve ürünün aktif olmasına tabidir;
 * güncelle/sil yalnız sahibine açıktır (aksi 404) ve sürüm doğrulanır. Başkalarının yorumu yalnız VISIBLE ise ve
 * yazar kitlesi kararı (engel/gizlilik) izin veriyorsa görünür; karar alınamazsa başkalarının yorumları kapatılır.
 */
@Slf4j
@Service
public class HardwareReviewService {
    private final HardwareReviewRepository reviews;
    private final HardwareProductRepository products;
    private final CurrentActor actor;
    private final HardwareReviewAudiencePolicy audience;
    private final HardwareReviewSearch search;
    private final HardwareReviewMapper mapper;
    private final HardwareReviewWriteRepository writes;

    public HardwareReviewService(HardwareReviewRepository reviews, HardwareProductRepository products,
            CurrentActor actor, HardwareReviewAudiencePolicy audience, HardwareReviewSearch search,
            HardwareReviewMapper mapper, HardwareReviewWriteRepository writes) {
        this.reviews = reviews;
        this.products = products;
        this.actor = actor;
        this.audience = audience;
        this.search = search;
        this.mapper = mapper;
        this.writes = writes;
    }

    /** Aktif ürüne yorum yazar; hız sınırı ve denetim kaydı aynı işlemdedir. */
    @Transactional
    public HardwareReviewResponse create(UUID productId, CreateHardwareReviewRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        products.findActiveForSelection(productId).orElseThrow(HardwareNotFoundException::new);
        var review = reviews.saveAndFlush(new HardwareReview(productId, viewer, request.body(), request.rating()));
        writes.append(viewer, "CREATE_REVIEW", review.getId(), "USER_REVIEW_CREATED");
        return mapper.toResponse(review, viewer);
    }

    /** Yorumu yalnız sahibi günceller (aksi 404); kilit ve sürüm doğrulaması sonrası ürün hâlâ aktif olmalıdır. */
    @Transactional
    public HardwareReviewResponse update(UUID id, UpdateHardwareReviewRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var review = reviews.findOwnedForUpdate(id, viewer).orElseThrow(HardwareNotFoundException::new);
        review.requireVersion(request.reviewVersion());
        products.findActiveForSelection(review.getProductId()).orElseThrow(HardwareNotFoundException::new);
        review.update(request.body(), request.rating());
        reviews.flush();
        writes.append(viewer, "UPDATE_REVIEW", id, "USER_REVIEW_UPDATED");
        return mapper.toResponse(review, viewer);
    }

    /** Yorumu yalnız sahibi siler (mantıksal silme); sürüm doğrulanır. */
    @Transactional
    public void delete(UUID id, long version, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var review = reviews.findOwnedForUpdate(id, viewer).orElseThrow(HardwareNotFoundException::new);
        review.requireVersion(version);
        review.delete();
        reviews.flush();
        writes.append(viewer, "DELETE_REVIEW", id, "USER_REVIEW_DELETED");
    }

    /** Silinmiş yorum 404'tür. Başkasının yorumu için VISIBLE durumu, yazar kitlesi kararı ve aktif ürün şarttır. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareReviewResponse detail(UUID id) {
        var viewer = actor.requireUserId();
        var review = reviews.findById(id).filter(r -> r.getStatus() != HardwareReviewStatus.DELETED)
                .orElseThrow(HardwareNotFoundException::new);
        if (!viewer.equals(review.getUserId())) {
            if (review.getStatus() != HardwareReviewStatus.VISIBLE
                    || !decision(viewer, Set.of(review.getUserId())).permits(viewer, review.getUserId())) {
                throw new HardwareNotFoundException();
            }
            requireActiveProduct(review.getProductId());
        }
        return mapper.toResponse(review, viewer);
    }

    /** Ürünün görünür yorumlarını ve özetini aynı anlık görüntüde döner; yazar kitlesi kararı hem listeyi hem özeti süzer. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareReviewPageResponse list(UUID productId, int page, int size) {
        var viewer = actor.requireUserId();
        requireActiveProduct(productId);
        var access = decision(viewer, search.authors(productId));
        var result = reviews.findAll(search.visible(productId, viewer, access), PageRequest.of(page, size));
        return new HardwareReviewPageResponse(result.stream().map(r -> mapper.toResponse(r, viewer)).toList(),
                page, size, result.getTotalElements(), result.getTotalPages(), search.summary(productId, viewer, access));
    }

    /** Katalog keşif sayfasının aynı REPEATABLE_READ snapshot'ında çalışır. */
    Map<UUID, CatalogReviewSummary> catalogSummaries(UUID viewer, Set<UUID> activeProductIds) {
        var authors = search.authors(activeProductIds);
        return authors.isEmpty() ? Map.of()
                : search.catalogSummaries(activeProductIds, viewer, decision(viewer, authors));
    }

    /** Sayfadaki tüm ürünler tek toplu sorguyla (marka dahil) yüklenir; ürün bulunamazsa product null kalır. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareOwnReviewPageResponse mine(int page, int size) {
        var viewer = actor.requireUserId();
        var result = reviews.findAllByUserIdAndStatusNot(viewer, HardwareReviewStatus.DELETED, pageable(page, size));
        var productIds = result.stream().map(HardwareReview::getProductId).collect(Collectors.toSet());
        Map<UUID, ReviewProductSummary> summaries = productIds.isEmpty() ? Map.of()
                : products.findWithBrands(productIds).stream()
                        .collect(Collectors.toMap(HardwareProduct::getId, mapper::productSummary));
        return new HardwareOwnReviewPageResponse(result.stream()
                .map(r -> mapper.toResponse(r, viewer, summaries.get(r.getProductId()))).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    private void requireActiveProduct(UUID productId) {
        products.findByIdAndStatus(productId, CatalogStatus.ACTIVE).orElseThrow(HardwareNotFoundException::new);
    }

    private PageRequest pageable(int page, int size) { return PageRequest.of(page, size, Sort.by("createdAt", "id")); }

    /**
     * Yazar kitlesi kararını alır. Sağlayıcı hata verir veya karar dönmezse başkalarının yorumları kapatılır (fail closed);
     * kullanıcı kendi yorumlarını yine görür.
     */
    public HardwareReviewAudiencePolicy.Decision decision(UUID viewer, Set<UUID> authors) {
        try {
            var result = audience.evaluate(viewer, authors);
            return result == null ? HardwareReviewAudiencePolicy.Decision.denyOthers() : result;
        } catch (RuntimeException exception) {
            // Sağlayıcı hatasında başkalarının yorumları kapatılır (fail closed).
            log.warn("Yorum kitlesi kararı alınamadı, başkalarının yorumları gizlendi: {}",
                    exception.getClass().getSimpleName());
            return HardwareReviewAudiencePolicy.Decision.denyOthers();
        }
    }
}
