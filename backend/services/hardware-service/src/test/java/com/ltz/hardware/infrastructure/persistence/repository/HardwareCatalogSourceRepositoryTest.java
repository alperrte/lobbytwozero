package com.ltz.hardware.infrastructure.persistence.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ltz.hardware.domain.entity.HardwareCatalogContent;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Katalog kaynak deposunun çakışma sorgusu gerçek PostgreSQL üzerinde çalışır (jsonb {@code ?|} dahil). */
@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
class HardwareCatalogSourceRepositoryTest extends PostgresIntegrationSupport {
    @Autowired HardwareCatalogSourceRepository sources;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM hardware_product_sources");
    }

    private void verified(String externalId, String brand, String mpn, String gtinsJson, String quality) {
        jdbc.update("""
                INSERT INTO hardware_product_sources(id,source_provider,external_product_id,category,brand,mpn,gtins,
                    locale,synced_at,quality,content_hash)
                VALUES (?,'OPEN_ICECAT',?,'CPU',?,?,CAST(? AS jsonb),'en',now(),?,?)
                """, UUID.randomUUID(), externalId, brand, mpn, gtinsJson, quality, "a".repeat(64));
    }

    private HardwareCatalogContent content(String externalId, String brand, String mpn, List<String> gtins) {
        return new HardwareCatalogContent(externalId, ComponentCategory.CPU, "Model", brand, mpn, gtins, "en", null,
                null, Map.of(), List.of(), List.of(), "b".repeat(64));
    }

    @Test
    void sharedGtinWithAnotherVerifiedSourceConflicts() {
        verified("ext-1", "Maker One", "MPN-1", "[\"111\",\"222\"]", "VERIFIED");

        assertThat(sources.conflicts(content("ext-2", "Maker Two", "MPN-2", List.of("999", "222")))).isTrue();
    }

    @Test
    void gtinWithCommaAndQuoteIsComparedAsPlainText() {
        verified("ext-1", "Maker One", "MPN-1", "[\"12,3\",\"a\\\"b\"]", "VERIFIED");

        assertThat(sources.conflicts(content("ext-2", "Maker Two", "MPN-2", List.of("12,3")))).isTrue();
        assertThat(sources.conflicts(content("ext-3", "Maker Three", "MPN-3", List.of("a\"b")))).isTrue();
        assertThat(sources.conflicts(content("ext-4", "Maker Four", "MPN-4", List.of("12", "3")))).isFalse();
    }

    @Test
    void sameBrandAndMpnIgnoringCaseConflicts() {
        verified("ext-1", "Maker One", "MPN-1", "[]", "VERIFIED");

        assertThat(sources.conflicts(content("ext-2", "MAKER ONE", "mpn-1", List.of()))).isTrue();
    }

    @Test
    void unrelatedContentOwnRecordAndNonVerifiedSourcesDoNotConflict() {
        verified("ext-1", "Maker One", "MPN-1", "[\"111\"]", "VERIFIED");
        verified("ext-q", "Maker Q", "MPN-Q", "[\"555\"]", "QUARANTINED");

        assertThat(sources.conflicts(content("ext-2", "Maker Two", "MPN-2", List.of("999")))).isFalse();
        assertThat(sources.conflicts(content("ext-1", "Maker One", "MPN-1", List.of("111")))).isFalse();
        assertThat(sources.conflicts(content("ext-3", "Maker Three", "MPN-3", List.of("555")))).isFalse();
        assertThat(sources.conflicts(content("ext-4", "Maker Four", null, List.of()))).isFalse();
    }
}
