package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.response.ComparisonInsightsResponse;
import com.ltz.hardware.api.dto.response.CriterionInsight;
import com.ltz.hardware.api.dto.response.ProductValue;
import com.ltz.hardware.domain.entity.CatalogSourceSpecs;
import com.ltz.hardware.domain.enums.ComparisonCriterion;
import com.ltz.hardware.domain.enums.ComparisonInsightStatus;
import com.ltz.hardware.domain.enums.ComparisonOverall;
import com.ltz.hardware.domain.enums.ComparisonPreference;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Ürün değerlerinden ölçüt bazlı içgörü üretir; saf mantıktır, veritabanına dokunmaz.
 *
 * <p><b>Yanıltıcı üstünlük üretmeme kuralı:</b> lider yalnız her ürünün güvenilir değeri olduğunda ve değerler
 * farklı olduğunda çıkar (LEADER). Herhangi bir ürünün verisi eksikse INCOMPLETE, kaynaklar çelişiyorsa
 * CONFLICT olur ve lider listesi boş kalır; eksik veriyle diğer ürün "üstün" ilan edilmez. Tüm değerler
 * eşitse TIE'dır. MATCH ölçütlerde (mimari, soket, tür...) lider yoktur; yalnız MATCH/MISMATCH/INCOMPLETE döner.
 *
 * <p>RAM hızı ve gerçek gecikme yalnız bütün ürünlerin bellek nesli (DDR4/DDR5...) doğrulanmış ve aynıysa
 * karşılaştırılır. Nesiller farklıysa MISMATCH, bir ürünün nesli çelişkiliyse CONFLICT, bir ürünün nesli
 * eksikse INCOMPLETE olur; üçünde de lider çıkmaz, değerler bilgi amaçlı yine döner. Genel durum: LEADER veya
 * TIE ölçütü yoksa INSUFFICIENT_DATA, aksi halde NO_SINGLE_WINNER; genel bir kazanan alanı yoktur.
 */
@Component
public class ComparisonInsightEvaluator {

    /**
     * Kategoriye ait her ölçüt için içgörü üretir. Giriş sırası (ürün kimliklerinin istek sırası) yanıtta korunur.
     * Genel sonuç hiçbir zaman tek kazanan ilan etmez: karar verilebilir ölçüt varsa NO_SINGLE_WINNER, yoksa
     * INSUFFICIENT_DATA döner.
     */
    public ComparisonInsightsResponse evaluate(ComponentCategory category, Map<UUID, List<CatalogSourceSpecs>> sources) {
        var generations = memoryGenerations(category, sources);
        var criteria = Arrays.stream(ComparisonCriterion.values()).filter(item -> item.category() == category)
                .map(item -> insight(item, sources, generations)).toList();
        boolean decisive = criteria.stream().anyMatch(item -> item.status() == ComparisonInsightStatus.LEADER
                || item.status() == ComparisonInsightStatus.TIE);
        return new ComparisonInsightsResponse(category, List.copyOf(sources.keySet()),
                decisive ? ComparisonOverall.NO_SINGLE_WINNER : ComparisonOverall.INSUFFICIENT_DATA, criteria);
    }

    /**
     * Tek ölçüt için her ürünün değerini çözer; lider yalnız LEADER durumunda, eksik ürünler ise her durumda listelenir.
     * Nesle bağlı ölçütte nesli eksik ürün, kendi hız/CL değeri dolu olsa bile eksik sayılır: INCOMPLETE'in nedeni odur.
     */
    private CriterionInsight insight(ComparisonCriterion criterion, Map<UUID, List<CatalogSourceSpecs>> sources,
            MemoryCheck generations) {
        var resolved = new LinkedHashMap<UUID, ComparisonResolvedValue>();
        sources.forEach((id, specs) -> resolved.put(id, ComparisonValueResolver.resolve(criterion, specs)));
        var status = status(criterion, resolved, generations.state());
        var leaders = status == ComparisonInsightStatus.LEADER ? leaders(criterion.preference(), resolved) : List.<UUID>of();
        boolean typeBound = criterion.generationBound() && generations.state() == MemoryGenerations.UNKNOWN;
        var missing = resolved.entrySet().stream()
                .filter(entry -> entry.getValue().isMissing() || typeBound && generations.untyped().contains(entry.getKey()))
                .map(Map.Entry::getKey).toList();
        var values = resolved.entrySet().stream()
                .map(entry -> new ProductValue(entry.getKey(), entry.getValue().number(), entry.getValue().text())).toList();
        return new CriterionInsight(criterion.key(), criterion.unit().isEmpty() ? null : criterion.unit(),
                criterion.preference(), status, leaders, missing, values);
    }

    /**
     * Durum sırası önemlidir: bellek nesli doğrulaması (yalnız nesle bağlı ölçütlerde), ardından çelişki, ardından
     * eksik veri kontrol edilir; bu kontrollerden biri tutarsa değerler karşılaştırılmaz. Yalnız hepsi güvenilirse
     * MATCH/MISMATCH (metin) veya TIE/LEADER (sayı) belirlenir.
     */
    private ComparisonInsightStatus status(ComparisonCriterion criterion, Map<UUID, ComparisonResolvedValue> resolved,
            MemoryGenerations generations) {
        if (criterion.generationBound() && generations != MemoryGenerations.VERIFIED) {
            return switch (generations) {
                case DIFFER -> ComparisonInsightStatus.MISMATCH;
                case CONFLICTING -> ComparisonInsightStatus.CONFLICT;
                default -> ComparisonInsightStatus.INCOMPLETE;
            };
        }
        var values = resolved.values();
        if (values.stream().anyMatch(ComparisonResolvedValue::conflict)) return ComparisonInsightStatus.CONFLICT;
        if (values.stream().anyMatch(ComparisonResolvedValue::isMissing)) return ComparisonInsightStatus.INCOMPLETE;
        if (criterion.preference() == ComparisonPreference.MATCH) {
            long distinct = values.stream().map(item -> ComparisonValueResolver.normalizeText(item.text())).distinct().count();
            return distinct == 1 ? ComparisonInsightStatus.MATCH : ComparisonInsightStatus.MISMATCH;
        }
        return values.stream().map(ComparisonResolvedValue::number).distinct().count() == 1
                ? ComparisonInsightStatus.TIE : ComparisonInsightStatus.LEADER;
    }

    /** En iyi değere sahip tüm ürünler lider sayılır (HIGHER için en büyük, LOWER için en küçük); eşitlik birden çok lider verir. */
    private List<UUID> leaders(ComparisonPreference preference, Map<UUID, ComparisonResolvedValue> resolved) {
        var numbers = resolved.values().stream().map(ComparisonResolvedValue::number);
        BigDecimal best = (preference == ComparisonPreference.HIGHER ? numbers.max(BigDecimal::compareTo)
                : numbers.min(BigDecimal::compareTo)).orElseThrow();
        return resolved.entrySet().stream().filter(entry -> entry.getValue().number().compareTo(best) == 0)
                .map(Map.Entry::getKey).toList();
    }

    /** RAM ürünlerinin bellek nesli doğrulama sonucu; yalnız VERIFIED durumda hız ve gecikme karşılaştırılır. */
    private enum MemoryGenerations {
        /** Kategori RAM değil ya da bütün ürünlerin nesli güvenilir ve aynı. */
        VERIFIED,
        /** Güvenilir nesli bilinen ürünler arasında en az iki farklı nesil var. */
        DIFFER,
        /** Bir ürünün kaynakları birbiriyle çelişen nesil veriyor. */
        CONFLICTING,
        /** Bir ürünün neslini gösteren güvenilir veri yok. */
        UNKNOWN
    }

    /** Nesil durumu ve bellek nesli eksik (güvenilir değeri olmayan) ürünler; `untyped` yalnız UNKNOWN durumunda dolu olabilir. */
    private record MemoryCheck(MemoryGenerations state, Set<UUID> untyped) { }

    /**
     * RAM için nesil durumunu hesaplar. Bilinen nesiller farklıysa diğer ürünlerin verisi ne olursa olsun kesin
     * uyuşmazlıktır (DIFFER). Aksi halde nesli çelişkili veya eksik tek bir ürün bile varsa karşılaştırma güvenilmez
     * olur: DDR5 ile nesli bilinmeyen ürünün hız ve gecikme değerleri aynı nesilde kıyaslanamaz.
     */
    private MemoryCheck memoryGenerations(ComponentCategory category, Map<UUID, List<CatalogSourceSpecs>> sources) {
        if (category != ComponentCategory.RAM) return new MemoryCheck(MemoryGenerations.VERIFIED, Set.of());
        var typeByProduct = new LinkedHashMap<UUID, ComparisonResolvedValue>();
        sources.forEach((id, specs) -> typeByProduct.put(id, ComparisonValueResolver.resolve(ComparisonCriterion.RAM_MEMORY_TYPE, specs)));
        var types = typeByProduct.values();
        long known = types.stream().filter(value -> value.text() != null)
                .map(value -> ComparisonValueResolver.normalizeText(value.text())).distinct().count();
        if (known > 1) return new MemoryCheck(MemoryGenerations.DIFFER, Set.of());
        if (types.stream().anyMatch(ComparisonResolvedValue::conflict)) return new MemoryCheck(MemoryGenerations.CONFLICTING, Set.of());
        var untyped = typeByProduct.entrySet().stream().filter(entry -> entry.getValue().isMissing())
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        return new MemoryCheck(untyped.isEmpty() ? MemoryGenerations.VERIFIED : MemoryGenerations.UNKNOWN, untyped);
    }
}
