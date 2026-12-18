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
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Ürün değerlerinden ölçüt bazlı içgörü üretir; saf mantıktır, veritabanına dokunmaz.
 *
 * <p><b>Yanıltıcı üstünlük üretmeme kuralı:</b> lider yalnız her ürünün güvenilir değeri olduğunda ve değerler
 * farklı olduğunda çıkar (LEADER). Herhangi bir ürünün verisi eksikse INCOMPLETE, kaynaklar çelişiyorsa
 * CONFLICT olur ve lider listesi boş kalır; eksik veriyle diğer ürün "üstün" ilan edilmez. Tüm değerler
 * eşitse TIE'dır. MATCH ölçütlerde (mimari, soket, tür...) lider yoktur; yalnız MATCH/MISMATCH/INCOMPLETE döner.
 *
 * <p>RAM hızı ve gerçek gecikme bellek nesilleri (DDR4/DDR5...) farklıysa MISMATCH olur ve lider çıkmaz;
 * değerler bilgi amaçlı yine döner. Genel durum: LEADER veya TIE ölçütü yoksa INSUFFICIENT_DATA, aksi halde
 * NO_SINGLE_WINNER; genel bir kazanan alanı yoktur.
 */
@Component
public class ComparisonInsightEvaluator {

    /**
     * Kategoriye ait her ölçüt için içgörü üretir. Giriş sırası (ürün kimliklerinin istek sırası) yanıtta korunur.
     * Genel sonuç hiçbir zaman tek kazanan ilan etmez: karar verilebilir ölçüt varsa NO_SINGLE_WINNER, yoksa
     * INSUFFICIENT_DATA döner.
     */
    public ComparisonInsightsResponse evaluate(ComponentCategory category, Map<UUID, List<CatalogSourceSpecs>> sources) {
        boolean generationsDiffer = category == ComponentCategory.RAM && memoryTypesDiffer(sources);
        var criteria = Arrays.stream(ComparisonCriterion.values()).filter(item -> item.category() == category)
                .map(item -> insight(item, sources, generationsDiffer)).toList();
        boolean decisive = criteria.stream().anyMatch(item -> item.status() == ComparisonInsightStatus.LEADER
                || item.status() == ComparisonInsightStatus.TIE);
        return new ComparisonInsightsResponse(category, List.copyOf(sources.keySet()),
                decisive ? ComparisonOverall.NO_SINGLE_WINNER : ComparisonOverall.INSUFFICIENT_DATA, criteria);
    }

    /** Tek ölçüt için her ürünün değerini çözer; lider yalnız LEADER durumunda, eksik ürünler ise her durumda listelenir. */
    private CriterionInsight insight(ComparisonCriterion criterion, Map<UUID, List<CatalogSourceSpecs>> sources,
            boolean generationsDiffer) {
        var resolved = new LinkedHashMap<UUID, ComparisonResolvedValue>();
        sources.forEach((id, specs) -> resolved.put(id, ComparisonValueResolver.resolve(criterion, specs)));
        var status = status(criterion, resolved, generationsDiffer);
        var leaders = status == ComparisonInsightStatus.LEADER ? leaders(criterion.preference(), resolved) : List.<UUID>of();
        var missing = resolved.entrySet().stream().filter(entry -> entry.getValue().isMissing()).map(Map.Entry::getKey).toList();
        var values = resolved.entrySet().stream()
                .map(entry -> new ProductValue(entry.getKey(), entry.getValue().number(), entry.getValue().text())).toList();
        return new CriterionInsight(criterion.key(), criterion.unit().isEmpty() ? null : criterion.unit(),
                criterion.preference(), status, leaders, missing, values);
    }

    /**
     * Durum sırası önemlidir: bellek nesli uyuşmazlığı, ardından çelişki, ardından eksik veri kontrol edilir; bu
     * kontrollerden biri tutarsa değerler karşılaştırılmaz. Yalnız hepsi güvenilirse MATCH/MISMATCH (metin) veya
     * TIE/LEADER (sayı) belirlenir.
     */
    private ComparisonInsightStatus status(ComparisonCriterion criterion, Map<UUID, ComparisonResolvedValue> resolved,
            boolean generationsDiffer) {
        if (criterion.generationBound() && generationsDiffer) return ComparisonInsightStatus.MISMATCH;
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

    /**
     * Güvenilir bellek türü (DDR4, DDR5...) bilinen ürünler arasında en az iki farklı tür var mı? Türü bilinmeyen
     * ürün tek başına uyuşmazlık sayılmaz; o ürünün hız/gecikme ölçütü zaten INCOMPLETE olur.
     */
    private boolean memoryTypesDiffer(Map<UUID, List<CatalogSourceSpecs>> sources) {
        return sources.values().stream().map(specs -> ComparisonValueResolver.resolve(ComparisonCriterion.RAM_MEMORY_TYPE, specs))
                .filter(value -> value.text() != null).map(value -> ComparisonValueResolver.normalizeText(value.text()))
                .distinct().count() > 1;
    }
}
