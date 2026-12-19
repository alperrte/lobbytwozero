package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CompareProductInsightsRequest;
import com.ltz.hardware.api.dto.response.ComparisonInsightsResponse;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.CatalogSourceSpecs;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogSourceRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 2-4 aktif katalog ürünü için ölçüt bazlı karşılaştırma içgörüsü üretir. Ürünler aynı kategoride olmalıdır;
 * değerlendirme kuralları {@link ComparisonInsightEvaluator} içindedir. Kaynaklar tek toplu sorguyla okunur.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class HardwareComparisonInsightService {
    private final HardwareProductRepository products;
    private final HardwareCatalogSourceRepository sources;
    private final ComparisonInsightEvaluator evaluator;
    private final CurrentActor actor;

    public HardwareComparisonInsightService(HardwareProductRepository products, HardwareCatalogSourceRepository sources,
            ComparisonInsightEvaluator evaluator, CurrentActor actor) {
        this.products = products;
        this.sources = sources;
        this.evaluator = evaluator;
        this.actor = actor;
    }

    /**
     * Sıra: kimlik doğrulama, benzersiz 2-4 kimlik, her ürünün aktifliği, aynı kategori. Kaynaklar yalnız
     * DOĞRULANMIŞ olarak işaretli kayıtlardan okunur ({@code loadVerifiedSpecs}); isteğin ürün sırası korunur.
     * REPEATABLE_READ, ürün ve kaynak okumalarının tutarlı olmasını sağlar.
     */
    public ComparisonInsightsResponse catalogProducts(CompareProductInsightsRequest request) {
        actor.requireUserId();
        var ids = requireUniqueIds(request.productIds());
        var active = ids.stream().map(this::activeProduct).toList();
        var category = active.getFirst().getCategory();
        if (active.stream().anyMatch(product -> product.getCategory() != category)) {
            throw new IllegalArgumentException("Aynı kategoride ürünler gerekli");
        }
        Map<UUID, List<CatalogSourceSpecs>> loaded = sources.loadVerifiedSpecs(ids);
        var ordered = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        ids.forEach(id -> ordered.put(id, loaded.getOrDefault(id, List.of())));
        return evaluator.evaluate(category, ordered);
    }

    /** Sayı sınırı ve tekrarsızlık denetimi; DTO doğrulaması atlansa da servis kendini korur. */
    private List<UUID> requireUniqueIds(List<UUID> ids) {
        if (ids == null || ids.size() < CompareProductInsightsRequest.MIN_COMPARED_PRODUCTS
                || ids.size() > CompareProductInsightsRequest.MAX_COMPARED_PRODUCTS
                || ids.stream().anyMatch(Objects::isNull) || ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("2-4 farklı ürün gerekli");
        }
        return List.copyOf(ids);
    }

    /** Arşivli veya olmayan ürün 404 döner. */
    private HardwareProduct activeProduct(UUID id) {
        return products.findByIdAndStatus(id, CatalogStatus.ACTIVE).orElseThrow(HardwareNotFoundException::new);
    }
}
