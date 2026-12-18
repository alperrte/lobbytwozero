package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ltz.hardware.api.dto.response.ComparisonInsightsResponse;
import com.ltz.hardware.api.dto.response.CriterionInsight;
import com.ltz.hardware.api.dto.response.ProductValue;
import com.ltz.hardware.domain.entity.CatalogSourceSpecs;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.enums.ComparisonInsightStatus;
import com.ltz.hardware.domain.enums.ComparisonOverall;
import com.ltz.hardware.domain.enums.ComparisonPreference;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ölçüt değerlendirmesi: lider/eşitlik/eksik/çelişki kuralları ve RAM gerçek gecikme hesabı. */
class ComparisonInsightEvaluatorTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final String PC = "PC_PART_DATASET";
    private static final String ICECAT = "OPEN_ICECAT";
    private final ComparisonInsightEvaluator evaluator = new ComparisonInsightEvaluator();

    private static Value num(String number, String unit) { return new Value(new BigDecimal(number), null, unit, null); }

    private static Value num(String number, String unit, String featureId) {
        return new Value(new BigDecimal(number), null, unit, featureId);
    }

    private static Value text(String text) { return new Value(null, text, "", null); }

    private static CatalogSourceSpecs source(String provider, Object... pairs) {
        var specs = new LinkedHashMap<String, Value>();
        for (int i = 0; i < pairs.length; i += 2) specs.put((String) pairs[i], (Value) pairs[i + 1]);
        return new CatalogSourceSpecs(provider, specs);
    }

    private static CatalogSourceSpecs pc(Object... pairs) { return source(PC, pairs); }

    private ComparisonInsightsResponse compare(ComponentCategory category, CatalogSourceSpecs... singleSources) {
        var ids = List.of(A, B, C);
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        for (int i = 0; i < singleSources.length; i++) products.put(ids.get(i), List.of(singleSources[i]));
        return evaluator.evaluate(category, products);
    }

    private static CriterionInsight insight(ComparisonInsightsResponse response, String criterion) {
        return response.criteria().stream().filter(item -> item.criterion().equals(criterion)).findFirst().orElseThrow();
    }

    private static BigDecimal value(CriterionInsight insight, UUID product) {
        return insight.values().stream().filter(item -> item.productId().equals(product)).map(ProductValue::number)
                .findFirst().orElseThrow();
    }

    @Test
    void cpuLeadersFollowPreferenceAndMatchCriteriaNeverLead() {
        var response = compare(ComponentCategory.CPU,
                pc("coreCount", num("8", ""), "clockMhz", num("3600", "MHz"), "boostClockMhz", num("4600", "MHz"),
                        "powerWatts", num("65", "W"), "microarchitecture", text("Zen 3")),
                pc("coreCount", num("6", ""), "clockMhz", num("3200", "MHz"), "boostClockMhz", num("4900", "MHz"),
                        "powerWatts", num("105", "W"), "microarchitecture", text("Zen 3")));

        assertThat(response.category()).isEqualTo(ComponentCategory.CPU);
        assertThat(response.productIds()).containsExactly(A, B);
        assertThat(response.overall()).isEqualTo(ComparisonOverall.NO_SINGLE_WINNER);
        assertThat(insight(response, "coreCount").leaderProductIds()).containsExactly(A);
        assertThat(insight(response, "coreCount").unit()).isNull();
        assertThat(insight(response, "baseClockMhz").leaderProductIds()).containsExactly(A);
        assertThat(insight(response, "boostClockMhz").leaderProductIds()).containsExactly(B);
        var tdp = insight(response, "tdpWatts");
        assertThat(tdp.preference()).isEqualTo(ComparisonPreference.LOWER);
        assertThat(tdp.unit()).isEqualTo("W");
        assertThat(tdp.status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(tdp.leaderProductIds()).containsExactly(A);
        var architecture = insight(response, "microarchitecture");
        assertThat(architecture.status()).isEqualTo(ComparisonInsightStatus.MATCH);
        assertThat(architecture.leaderProductIds()).isEmpty();
        assertThat(architecture.values()).extracting(ProductValue::text).containsExactly("Zen 3", "Zen 3");
    }

    @Test
    void icecatKeysAndGigahertzAreNormalizedToMegahertz() {
        var response = compare(ComponentCategory.CPU,
                source(ICECAT, "baseClockMhz", num("3.2", "GHz"), "powerWatts", num("95", "W"), "coreCount", num("8", "")),
                pc("clockMhz", num("3600", "MHz"), "powerWatts", num("65", "W"), "coreCount", num("8", "")));

        var base = insight(response, "baseClockMhz");
        assertThat(value(base, A)).isEqualByComparingTo("3200");
        assertThat(value(base, A).scale()).isZero();
        assertThat(base.leaderProductIds()).containsExactly(B);
        assertThat(insight(response, "tdpWatts").leaderProductIds()).containsExactly(B);
        assertThat(insight(response, "coreCount").status()).isEqualTo(ComparisonInsightStatus.TIE);
    }

    @Test
    void missingDataNeverProducesALeaderOverTheProductWithoutData() {
        var response = compare(ComponentCategory.CPU,
                pc("coreCount", num("16", ""), "boostClockMhz", num("5000", "MHz")),
                pc("coreCount", num("8", "")));

        var boost = insight(response, "boostClockMhz");
        assertThat(boost.status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
        assertThat(boost.leaderProductIds()).isEmpty();
        assertThat(boost.missingProductIds()).containsExactly(B);
        assertThat(boost.values()).extracting(ProductValue::number).containsExactly(new BigDecimal("5000"), null);
        assertThat(insight(response, "coreCount").status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(insight(response, "microarchitecture").status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
    }

    @Test
    void zeroNegativeNullAndUnexpectedUnitsCountAsMissing() {
        var response = compare(ComponentCategory.CPU,
                pc("coreCount", num("0", ""), "clockMhz", num("-3000", "MHz"), "boostClockMhz", num("4000", "W"),
                        "powerWatts", new Value(null, null, "W", null)),
                pc("coreCount", num("8", ""), "clockMhz", num("3000", "MHz"), "boostClockMhz", num("4000", "MHz"),
                        "powerWatts", num("65", "W")));

        for (var key : List.of("coreCount", "baseClockMhz", "boostClockMhz", "tdpWatts")) {
            var item = insight(response, key);
            assertThat(item.status()).as(key).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
            assertThat(item.leaderProductIds()).as(key).isEmpty();
            assertThat(item.missingProductIds()).as(key).containsExactly(A);
        }
        assertThat(response.overall()).isEqualTo(ComparisonOverall.INSUFFICIENT_DATA);
    }

    @Test
    void equalValuesTieAndEqualBestValuesShareTheLead() {
        var tie = compare(ComponentCategory.CPU, pc("coreCount", num("8", "")), pc("coreCount", num("8", "")));
        assertThat(insight(tie, "coreCount").status()).isEqualTo(ComparisonInsightStatus.TIE);
        assertThat(insight(tie, "coreCount").leaderProductIds()).isEmpty();
        assertThat(tie.overall()).isEqualTo(ComparisonOverall.NO_SINGLE_WINNER);

        var shared = compare(ComponentCategory.CPU, pc("coreCount", num("8", "")), pc("coreCount", num("8.0", "")),
                pc("coreCount", num("4", "")));
        assertThat(insight(shared, "coreCount").status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(insight(shared, "coreCount").leaderProductIds()).containsExactly(A, B);
    }

    @Test
    void disagreeingSourcesOfOneProductAreAConflictAndSmallDifferencesAreNot() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of(pc("clockMhz", num("3600", "MHz"), "microarchitecture", text("Zen 3")),
                source(ICECAT, "baseClockMhz", num("4", "GHz"), "boostClockMhz", num("4600", "MHz"))));
        products.put(B, List.of(pc("clockMhz", num("3000", "MHz"), "boostClockMhz", num("4000", "MHz"),
                        "microarchitecture", text("Zen 2")),
                source(ICECAT, "baseClockMhz", num("3.01", "GHz"), "boostClockMhz", num("4010", "MHz"))));

        var response = evaluator.evaluate(ComponentCategory.CPU, products);

        var base = insight(response, "baseClockMhz");
        assertThat(base.status()).isEqualTo(ComparisonInsightStatus.CONFLICT);
        assertThat(base.leaderProductIds()).isEmpty();
        assertThat(base.missingProductIds()).isEmpty();
        assertThat(base.values()).extracting(ProductValue::number).containsExactly(null, new BigDecimal("3000"));
        var boost = insight(response, "boostClockMhz");
        assertThat(boost.status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(boost.leaderProductIds()).containsExactly(A);
        assertThat(insight(response, "microarchitecture").status()).isEqualTo(ComparisonInsightStatus.MISMATCH);
    }

    @Test
    void conflictingTextAcrossSourcesIsAConflictAndCaseAndSpacingAreIgnored() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of(pc("microarchitecture", text("Zen  3")), pc("microarchitecture", text("Zen 4"))));
        products.put(B, List.of(pc("microarchitecture", text("Zen 3"))));
        assertThat(insight(evaluator.evaluate(ComponentCategory.CPU, products), "microarchitecture").status())
                .isEqualTo(ComparisonInsightStatus.CONFLICT);

        var same = compare(ComponentCategory.CPU, pc("microarchitecture", text(" zen   3 ")),
                pc("microarchitecture", text("ZEN 3")));
        assertThat(insight(same, "microarchitecture").status()).isEqualTo(ComparisonInsightStatus.MATCH);
        assertThat(insight(same, "microarchitecture").values().getFirst().text()).isEqualTo("zen   3");
    }

    @Test
    void productsWithoutUsableSourcesYieldInsufficientData() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of());
        products.put(B, List.of(new CatalogSourceSpecs(PC, null), new CatalogSourceSpecs("UNKNOWN", Map.of(
                "coreCount", num("8", "")))));

        var response = evaluator.evaluate(ComponentCategory.CPU, products);

        assertThat(response.overall()).isEqualTo(ComparisonOverall.INSUFFICIENT_DATA);
        assertThat(response.criteria()).hasSize(5).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
            assertThat(item.leaderProductIds()).isEmpty();
            assertThat(item.missingProductIds()).containsExactly(A, B);
        });
    }

    @Test
    void categoriesWithoutCriteriaAreInsufficient() {
        var response = compare(ComponentCategory.COOLING, pc(), pc());
        assertThat(response.criteria()).isEmpty();
        assertThat(response.overall()).isEqualTo(ComparisonOverall.INSUFFICIENT_DATA);
    }

    @Test
    void gpuUsesVramClocksAndLengthWithShorterCardPreferred() {
        var response = compare(ComponentCategory.GPU,
                pc("capacityGb", num("12", "GB"), "clockMhz", num("1900", "MHz"), "boostClockMhz", num("2500", "MHz"),
                        "lengthMm", num("320", "mm"), "chipset", text("GeForce RTX 4070")),
                pc("capacityGb", num("16", "GB"), "clockMhz", num("1900", "MHz"), "lengthMm", num("280", "mm"),
                        "chipset", text("Radeon RX 7800 XT")));

        assertThat(insight(response, "vramGb").leaderProductIds()).containsExactly(B);
        assertThat(insight(response, "baseClockMhz").status()).isEqualTo(ComparisonInsightStatus.TIE);
        assertThat(insight(response, "boostClockMhz").status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
        assertThat(insight(response, "boostClockMhz").missingProductIds()).containsExactly(B);
        var length = insight(response, "lengthMm");
        assertThat(length.preference()).isEqualTo(ComparisonPreference.LOWER);
        assertThat(length.leaderProductIds()).containsExactly(B);
        assertThat(insight(response, "chipset").status()).isEqualTo(ComparisonInsightStatus.MISMATCH);
    }

    @Test
    void storageNormalizesTerabytesAndMatchesTextCriteria() {
        var response = compare(ComponentCategory.STORAGE,
                pc("capacityGb", num("1000", "GB"), "storageType", text("SSD"), "interfaceType", text("M.2 PCIe 4.0 X4"),
                        "formFactor", text("M.2-2280")),
                source(ICECAT, "capacityGb", num("2", "TB"), "storageType", text("ssd"), "interfaceType", text("SATA III"),
                        "formFactor", text("M.2-2280")));

        assertThat(value(insight(response, "capacityGb"), B)).isEqualByComparingTo("2000");
        assertThat(insight(response, "capacityGb").leaderProductIds()).containsExactly(B);
        assertThat(insight(response, "storageType").status()).isEqualTo(ComparisonInsightStatus.MATCH);
        assertThat(insight(response, "interfaceType").status()).isEqualTo(ComparisonInsightStatus.MISMATCH);
        assertThat(insight(response, "formFactor").status()).isEqualTo(ComparisonInsightStatus.MATCH);
        assertThat(response.criteria()).extracting(CriterionInsight::criterion)
                .containsExactly("capacityGb", "storageType", "interfaceType", "formFactor");
    }

    @Test
    void motherboardMatchesSocketAndComparesMemoryLimits() {
        var response = compare(ComponentCategory.MOTHERBOARD,
                pc("socket", text("AM5"), "formFactor", text("ATX"), "maximumMemoryGb", num("192", "GB"),
                        "memorySlots", num("4", "")),
                pc("socket", text("AM4"), "formFactor", text("ATX"), "maximumMemoryGb", num("128", "GB"),
                        "memorySlots", num("4", "")));

        assertThat(insight(response, "socket").status()).isEqualTo(ComparisonInsightStatus.MISMATCH);
        assertThat(insight(response, "formFactor").status()).isEqualTo(ComparisonInsightStatus.MATCH);
        assertThat(insight(response, "maximumMemoryGb").leaderProductIds()).containsExactly(A);
        assertThat(insight(response, "memorySlots").status()).isEqualTo(ComparisonInsightStatus.TIE);
    }

    private static CatalogSourceSpecs ram(String type, String capacity, String rate, String cas, String firstWord) {
        var specs = new LinkedHashMap<String, Value>();
        specs.put("memoryType", text(type));
        specs.put("capacityGb", num(capacity, "GB"));
        specs.put("clockMhz", num(rate, "MHz", "speed[1]"));
        specs.put("casLatency", num(cas, ""));
        if (firstWord != null) specs.put("firstWordLatencyNs", num(firstWord, "ns"));
        return new CatalogSourceSpecs(PC, specs);
    }

    @Test
    void ramTrueLatencyIsComputedFromCasAndDataRateNotFromCasAlone() {
        var response = compare(ComponentCategory.RAM,
                ram("DDR4", "32", "3200", "16", "10"), ram("DDR4", "16", "3600", "16", "8.889"),
                ram("DDR4", "32", "3200", "14", null));

        var rate = insight(response, "dataRateMts");
        assertThat(rate.unit()).isEqualTo("MT/s");
        assertThat(rate.leaderProductIds()).containsExactly(B);
        var latency = insight(response, "trueLatencyNs");
        assertThat(latency.preference()).isEqualTo(ComparisonPreference.LOWER);
        assertThat(value(latency, A)).isEqualByComparingTo("10");
        assertThat(value(latency, B)).isEqualByComparingTo("8.889");
        assertThat(value(latency, C)).isEqualByComparingTo("8.75");
        assertThat(latency.leaderProductIds()).containsExactly(C);
        assertThat(insight(response, "capacityGb").leaderProductIds()).containsExactly(A, C);
        assertThat(insight(response, "memoryType").status()).isEqualTo(ComparisonInsightStatus.MATCH);
    }

    @Test
    void ramLatencyAcceptsFirstWordLatencyWithinToleranceAndFlagsLargerDifferenceAsConflict() {
        var near = compare(ComponentCategory.RAM, ram("DDR4", "16", "3200", "16", "10.05"),
                ram("DDR4", "16", "3200", "14", "8.7"));
        assertThat(insight(near, "trueLatencyNs").status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(insight(near, "trueLatencyNs").leaderProductIds()).containsExactly(B);

        var far = compare(ComponentCategory.RAM, ram("DDR4", "16", "3200", "16", "10.0501"),
                ram("DDR4", "16", "3200", "14", "8.75"));
        var latency = insight(far, "trueLatencyNs");
        assertThat(latency.status()).isEqualTo(ComparisonInsightStatus.CONFLICT);
        assertThat(latency.leaderProductIds()).isEmpty();
        assertThat(latency.values()).extracting(ProductValue::number).containsExactly(null, new BigDecimal("8.75"));
        assertThat(insight(far, "dataRateMts").status()).isEqualTo(ComparisonInsightStatus.TIE);
    }

    @Test
    void ramWithoutReliableRateOrCasHasNoLatencyAndNeverFallsBackToCasAlone() {
        var scalarSpeed = pc("memoryType", text("DDR4"), "clockMhz", num("3200", "MHz", "speed"), "casLatency", num("16", ""));
        var icecatBase = source(ICECAT, "memoryType", text("DDR4"), "baseClockMhz", num("1600", "MHz"),
                "casLatency", num("14", ""));
        var response = compare(ComponentCategory.RAM, scalarSpeed, icecatBase,
                pc("memoryType", text("DDR4"), "clockMhz", num("3200", "MHz", "speed[1]")));

        for (var key : List.of("dataRateMts", "trueLatencyNs")) {
            assertThat(insight(response, key).status()).as(key).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
            assertThat(insight(response, key).leaderProductIds()).as(key).isEmpty();
        }
        assertThat(insight(response, "dataRateMts").missingProductIds()).containsExactly(A, B);
        assertThat(insight(response, "trueLatencyNs").missingProductIds()).containsExactly(A, B, C);
    }

    @Test
    void icecatTransferRateFeedsDataRateAndLatency() {
        var response = compare(ComponentCategory.RAM,
                source(ICECAT, "memoryType", text("DDR5"), "transferRateMt", num("6000", "MT/s"), "casLatency", num("30", "")),
                source(ICECAT, "memoryType", text("DDR5"), "transferRateMt", num("5600", "MT/s"), "casLatency", num("36", "")));

        assertThat(insight(response, "dataRateMts").leaderProductIds()).containsExactly(A);
        assertThat(value(insight(response, "trueLatencyNs"), A)).isEqualByComparingTo("10");
        assertThat(value(insight(response, "trueLatencyNs"), B)).isEqualByComparingTo("12.857");
        assertThat(insight(response, "trueLatencyNs").leaderProductIds()).containsExactly(A);
    }

    @Test
    void differentMemoryGenerationsSuppressSpeedAndLatencyLeaders() {
        var response = compare(ComponentCategory.RAM,
                ram("DDR4", "32", "3200", "16", "10"), ram("DDR5", "16", "6000", "30", "10"));

        assertThat(insight(response, "memoryType").status()).isEqualTo(ComparisonInsightStatus.MISMATCH);
        for (var key : List.of("dataRateMts", "trueLatencyNs")) {
            var item = insight(response, key);
            assertThat(item.status()).as(key).isEqualTo(ComparisonInsightStatus.MISMATCH);
            assertThat(item.leaderProductIds()).as(key).isEmpty();
            assertThat(item.values()).as(key).extracting(ProductValue::number).doesNotContainNull();
        }
        assertThat(insight(response, "capacityGb").status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(response.overall()).isEqualTo(ComparisonOverall.NO_SINGLE_WINNER);
    }

    @Test
    void unknownMemoryTypeOfOneProductWithdrawsSpeedAndLatencyLeaders() {
        // B'nin hız ve CL değeri dolu, yalnız bellek nesli yok: yine de hiçbir hız/gecikme lideri çıkmamalı.
        var response = compare(ComponentCategory.RAM, ram("DDR5", "32", "6000", "30", null),
                pc("clockMhz", num("6400", "MHz", "speed[1]"), "casLatency", num("32", ""), "capacityGb", num("16", "GB")));

        assertThat(insight(response, "memoryType").status()).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
        for (var key : List.of("dataRateMts", "trueLatencyNs")) {
            var item = insight(response, key);
            assertThat(item.status()).as(key).isEqualTo(ComparisonInsightStatus.INCOMPLETE);
            assertThat(item.leaderProductIds()).as(key).isEmpty();
            // Nesli eksik ürün, hız/CL değeri dolu olsa bile eksik listede olmalı (api.md: INCOMPLETE için dolu).
            assertThat(item.missingProductIds()).as(key).containsExactly(B);
        }
        assertThat(insight(response, "memoryType").missingProductIds()).containsExactly(B);
        assertThat(insight(response, "capacityGb").status()).isEqualTo(ComparisonInsightStatus.LEADER);
        assertThat(insight(response, "capacityGb").missingProductIds()).isEmpty();
    }

    @Test
    void conflictingMemoryTypeOfOneProductWithdrawsSpeedAndLatencyLeaders() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of(ram("DDR5", "32", "6000", "30", null)));
        products.put(B, List.of(ram("DDR4", "16", "6400", "32", null), ram("DDR5", "16", "6400", "32", null)));

        var response = evaluator.evaluate(ComponentCategory.RAM, products);

        assertThat(insight(response, "memoryType").status()).isEqualTo(ComparisonInsightStatus.CONFLICT);
        for (var key : List.of("dataRateMts", "trueLatencyNs")) {
            var item = insight(response, key);
            assertThat(item.status()).as(key).isEqualTo(ComparisonInsightStatus.CONFLICT);
            assertThat(item.leaderProductIds()).as(key).isEmpty();
        }
    }

    @Test
    void knownDifferentGenerationsStayMismatchEvenWhenAThirdProductHasNoType() {
        var response = compare(ComponentCategory.RAM, ram("DDR4", "32", "3200", "16", null),
                ram("DDR5", "16", "6000", "30", null),
                pc("clockMhz", num("3600", "MHz", "speed[1]"), "casLatency", num("18", "")));

        for (var key : List.of("dataRateMts", "trueLatencyNs")) {
            assertThat(insight(response, key).status()).as(key).isEqualTo(ComparisonInsightStatus.MISMATCH);
            assertThat(insight(response, key).leaderProductIds()).as(key).isEmpty();
        }
    }

    @Test
    void conflictingRateBetweenSourcesMakesLatencyConflictToo() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of(ram("DDR4", "16", "3200", "16", null),
                source(ICECAT, "transferRateMt", num("3600", "MT/s"))));
        products.put(B, List.of(ram("DDR4", "16", "3200", "16", null)));

        var response = evaluator.evaluate(ComponentCategory.RAM, products);

        assertThat(insight(response, "dataRateMts").status()).isEqualTo(ComparisonInsightStatus.CONFLICT);
        assertThat(insight(response, "trueLatencyNs").status()).isEqualTo(ComparisonInsightStatus.CONFLICT);
        assertThat(insight(response, "trueLatencyNs").leaderProductIds()).isEmpty();
    }

    @Test
    void conflictingFirstWordLatencySourcesAreAConflict() {
        var products = new LinkedHashMap<UUID, List<CatalogSourceSpecs>>();
        products.put(A, List.of(ram("DDR4", "16", "3200", "16", "10"), ram("DDR4", "16", "3200", "16", "12")));
        products.put(B, List.of(ram("DDR4", "16", "3200", "14", null)));

        assertThat(insight(evaluator.evaluate(ComponentCategory.RAM, products), "trueLatencyNs").status())
                .isEqualTo(ComparisonInsightStatus.CONFLICT);
    }
}
