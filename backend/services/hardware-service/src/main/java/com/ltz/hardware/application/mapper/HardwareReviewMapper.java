package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.response.HardwareReviewResponse;
import com.ltz.hardware.api.dto.response.ReviewProductSummary;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.CatalogStatus;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Yorum ve ürün özetini DTO'ya çevirir; moderasyon yanıtlarında yazar kimliği asla dönmez. */
@Component
public class HardwareReviewMapper {
    public HardwareReviewResponse toResponse(HardwareReview review, UUID viewer) {
        return toResponse(review, viewer, null);
    }

    /** Ürün özeti verilirse (kendi yorumlarım listesi) yanıta eklenir; null ise product alanı boş kalır. */
    public HardwareReviewResponse toResponse(HardwareReview review, UUID viewer, ReviewProductSummary product) {
        return build(review, viewer, review.getUserId(), product);
    }

    /** Moderasyon yanıtları yazar kimliğini taşımaz: authorId her zaman null döner. */
    public HardwareReviewResponse toModerationResponse(HardwareReview review, UUID moderator) {
        return toModerationResponse(review, moderator, null);
    }

    /** Moderasyon ayrıntısında ürün özetiyle birlikte. */
    public HardwareReviewResponse toModerationResponse(HardwareReview review, UUID moderator,
            ReviewProductSummary product) {
        return build(review, moderator, null, product);
    }

    private HardwareReviewResponse build(HardwareReview review, UUID viewer, UUID authorId,
            ReviewProductSummary product) {
        return new HardwareReviewResponse(review.getId(), review.getProductId(), authorId, review.getBody(),
                review.getRating(), review.getStatus(), review.getVersion(), viewer.equals(review.getUserId()),
                review.getCreatedAt(), review.getUpdatedAt(), product);
    }

    /** Model adı, katalogdaki ilk aktif marka (ada göre) ve kategori; ürün markasızsa brandName null döner. */
    public ReviewProductSummary productSummary(HardwareProduct product) {
        var brand = product.getBrands().stream().filter(b -> b.getStatus() == CatalogStatus.ACTIVE)
                .min(Comparator.comparing(HardwareBrand::getNormalizedName).thenComparing(HardwareBrand::getId))
                .map(HardwareBrand::getName).orElse(null);
        return new ReviewProductSummary(product.getModel(), brand, product.getCategory());
    }
}
