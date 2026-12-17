package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ltz.hardware.api.dto.request.CompareProductInsightsRequest;
import com.ltz.hardware.application.port.AuthenticatedActor;
import com.ltz.hardware.domain.enums.ComparisonInsightStatus;
import com.ltz.hardware.domain.enums.ComparisonOverall;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogSourceRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** Katalog içgörüsü servisi: doğrulama sınırları, kategori/aktiflik kuralı ve toplu kaynak okuma (PostgreSQL). */
@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
class HardwareComparisonInsightServiceTest extends PostgresIntegrationSupport {
    private static final String CORES = "{\"coreCount\":{\"number\":%s,\"text\":null,\"unit\":\"\",\"featureId\":\"core_count\"}}";
    @Autowired HardwareComparisonInsightService service;
    @Autowired HardwareCatalogSourceRepository sources;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM hardware_product_brands");
        jdbc.update("DELETE FROM hardware_products");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedActor(UUID.randomUUID()), null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private UUID product(String category, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO hardware_products(id,category,model,normalized_model,status) VALUES (?,?,?,?,?)",
                id, category, "Model " + id, "model " + id, status);
        return id;
    }

    private void source(UUID productId, String quality, String typedSpecs) {
        String key = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO hardware_product_sources(id,product_id,source_provider,external_product_id,category,brand,
                    locale,synced_at,quality,content_hash,typed_specs)
                VALUES (?,?,'PC_PART_DATASET',?,'CPU','Maker One','en',now(),?,?,CAST(? AS jsonb))
                """, UUID.randomUUID(), productId, key, quality, (key + key).replace("-", "").substring(0, 64), typedSpecs);
    }

    private CompareProductInsightsRequest request(UUID... ids) {
        return new CompareProductInsightsRequest(List.of(ids));
    }

    @Test
    void evaluatesVerifiedSourcesInRequestOrderAndIgnoresOtherQuality() {
        var strong = product("CPU", "ACTIVE");
        var weak = product("CPU", "ACTIVE");
        var quarantined = product("CPU", "ACTIVE");
        source(strong, "VERIFIED", CORES.formatted(16));
        source(weak, "VERIFIED", CORES.formatted(8));
        source(quarantined, "QUARANTINED", CORES.formatted(64));

        var response = service.catalogProducts(request(weak, strong));

        assertThat(response.category()).isEqualTo(ComponentCategory.CPU);
        assertThat(response.productIds()).containsExactly(weak, strong);
        var cores = response.criteria().getFirst();
        assertThat(cores.criterion()).isEqualTo("coreCount");
        assertThat(cores.status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(cores.leaderProductIds()).containsExactly(strong);

        var hidden = service.catalogProducts(request(strong, quarantined));
        assertThat(hidden.criteria().getFirst().status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
        assertThat(hidden.criteria().getFirst().missingProductIds()).containsExactly(quarantined);
        assertThat(hidden.criteria().getFirst().leaderProductIds()).isEmpty();
    }

    @Test
    void productsWithoutAnySourceAreInsufficientNotWinners() {
        var response = service.catalogProducts(request(product("GPU", "ACTIVE"), product("GPU", "ACTIVE")));

        assertThat(response.overall()).isEqualTo(ComparisonOverall.INSUFFICIENT_DATA);
        assertThat(response.criteria()).isNotEmpty().allSatisfy(item -> assertThat(item.leaderProductIds()).isEmpty());
    }

    @Test
    void rejectsMixedCategories() {
        var cpu = product("CPU", "ACTIVE");
        var gpu = product("GPU", "ACTIVE");
        assertThatThrownBy(() -> service.catalogProducts(request(cpu, gpu))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInactiveAndUnknownProducts() {
        var active = product("CPU", "ACTIVE");
        var archived = product("CPU", "ARCHIVED");
        assertThatThrownBy(() -> service.catalogProducts(request(active, archived))).isInstanceOf(HardwareNotFoundException.class);
        assertThatThrownBy(() -> service.catalogProducts(request(active, UUID.randomUUID())))
                .isInstanceOf(HardwareNotFoundException.class);
    }

    @Test
    void rejectsWrongSizeDuplicatesAndNulls() {
        var one = product("CPU", "ACTIVE");
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < CompareProductInsightsRequest.MAX_COMPARED_PRODUCTS + 1; i++) ids.add(product("CPU", "ACTIVE"));
        assertThatThrownBy(() -> service.catalogProducts(request(one))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.catalogProducts(new CompareProductInsightsRequest(ids)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.catalogProducts(request(one, one))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.catalogProducts(new CompareProductInsightsRequest(null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.catalogProducts(new CompareProductInsightsRequest(Collections.singletonList(null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.catalogProducts(new CompareProductInsightsRequest(ids.subList(0, 4))).productIds()).hasSize(4);
    }

    @Test
    void requiresAuthenticatedActor() {
        SecurityContextHolder.clearContext();
        var a = product("CPU", "ACTIVE");
        var b = product("CPU", "ACTIVE");
        assertThatThrownBy(() -> service.catalogProducts(request(a, b))).isInstanceOf(InsufficientAuthenticationException.class);
    }

    @Test
    void repositoryLoadsOnlyVerifiedSourcesInOneBatchAndHandlesEmptyInput() {
        var first = product("CPU", "ACTIVE");
        var second = product("CPU", "ACTIVE");
        var third = product("CPU", "ACTIVE");
        source(first, "VERIFIED", CORES.formatted(8));
        source(second, "QUARANTINED", CORES.formatted(8));

        var loaded = sources.loadVerifiedSpecs(List.of(first, second, third));

        assertThat(loaded).containsOnlyKeys(first);
        var only = loaded.get(first).getFirst();
        assertThat(only.provider()).isEqualTo("PC_PART_DATASET");
        assertThat(only.typedSpecs().get("coreCount").number()).isEqualByComparingTo("8");
        assertThat(only.typedSpecs().get("coreCount").featureId()).isEqualTo("core_count");
        assertThat(sources.loadVerifiedSpecs(List.of())).isEmpty();
    }
}
