package com.ltz.hardware.application.service;

import com.ltz.hardware.domain.entity.CatalogSourceSpecs;
import com.ltz.hardware.domain.entity.ComparisonSourceKey;
import com.ltz.hardware.domain.enums.ComparisonCriterion;
import com.ltz.hardware.domain.enums.ComparisonPreference;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Bir ürünün DOĞRULANMIŞ kaynaklarından bir ölçüt için tek güvenilir değer çıkarır.
 *
 * <p>Güvenilirlik kuralları: null, sıfır veya negatif sayı eksiktir; birimi tabloda olmayan değer eksiktir;
 * anahtar bir featureId şartı koşuyorsa başka featureId'li değer eksiktir. Aynı ürünün birden fazla
 * kaynağı yüzde 1'den fazla ayrışırsa (sayı) veya farklı metin verirse sonuç çelişkidir.
 *
 * <p>RAM gerçek gecikmesi: {@code CL * 2000 / hız(MT/s)} nanosaniye (DDR çift hızlı olduğundan saat =
 * hız/2 ve gecikme = CL / saat). Yalnız CL ve hız ikisi de güvenilirse hesaplanır; CAS tek başına asla
 * karşılaştırılmaz. Kaynakta ilk kelime gecikmesi (ns) varsa hesapla 0,05 ns'den fazla ayrışması çelişkidir.
 */
final class ComparisonValueResolver {
    /** Aynı ürünün kaynakları arasında izin verilen bağıl sapma (yüzde 1); aşılırsa kaynaklar çelişir. */
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");
    /** Hesaplanan gecikme ile kaynaktaki ilk kelime gecikmesi arasında izin verilen mutlak fark (ns). */
    private static final BigDecimal LATENCY_TOLERANCE_NS = new BigDecimal("0.05");
    /**
     * Gecikme formülündeki çarpan: 2 (DDR saat başına iki aktarım yapar, saat = hız / 2) x 1000 (MHz ile
     * bölünen mikrosaniyeyi nanosaniyeye çevirir); yani {@code ns = CL * 2000 / MT/s}.
     */
    private static final BigDecimal LATENCY_FACTOR = BigDecimal.valueOf(2000);
    /** Gecikme ondalık basamağı (0,001 ns); 0,05 ns'lik tolerans bu hassasiyetin çok üstündedir. */
    private static final int LATENCY_SCALE = 3;
    private static final List<ComparisonSourceKey> CAS_KEYS = List.of(
            ComparisonSourceKey.pcPart("casLatency"), ComparisonSourceKey.icecat("casLatency"));
    private static final List<ComparisonSourceKey> FIRST_WORD_KEYS = List.of(ComparisonSourceKey.pcPart("firstWordLatencyNs"));

    private ComparisonValueResolver() { }

    /** Ölçüt türüne göre çözümleyiciyi seçer: MATCH için metin, gerçek gecikme için formül, diğerleri için sayı. */
    static ComparisonResolvedValue resolve(ComparisonCriterion criterion, List<CatalogSourceSpecs> sources) {
        if (criterion.preference() == ComparisonPreference.MATCH) return text(sources, criterion);
        if (criterion == ComparisonCriterion.RAM_TRUE_LATENCY) return ramTrueLatency(sources);
        return number(sources, criterion.sourceKeys(), criterion.unit());
    }

    /**
     * Anahtarlarla eşleşen tüm güvenilir sayıları kanonik birime çevirip toplar. Değerler en büyüğün yüzde 1'i
     * içinde kalırsa ilk değer kabul edilir (kaynaklar arası yuvarlama farkı çelişki sayılmaz); aksi halde çelişkidir.
     */
    static ComparisonResolvedValue number(List<CatalogSourceSpecs> sources, List<ComparisonSourceKey> keys, String unit) {
        var values = new ArrayList<BigDecimal>();
        forEachMatch(sources, keys, (source, key) -> reliableNumber(source, key, unit).ifPresent(values::add));
        if (values.isEmpty()) return ComparisonResolvedValue.absent();
        var max = values.stream().max(BigDecimal::compareTo).orElseThrow();
        var min = values.stream().min(BigDecimal::compareTo).orElseThrow();
        if (max.subtract(min).compareTo(max.multiply(TOLERANCE)) > 0) return ComparisonResolvedValue.conflicting();
        return ComparisonResolvedValue.ofNumber(values.getFirst());
    }

    /** Metin ölçütü: harf ve boşluk farkı yok sayılarak tek değere iner; farklı metinler çelişkidir. */
    static ComparisonResolvedValue text(List<CatalogSourceSpecs> sources, ComparisonCriterion criterion) {
        var values = new ArrayList<String>();
        forEachMatch(sources, criterion.sourceKeys(), (source, key) -> {
            var value = source.typedSpecs() == null ? null : source.typedSpecs().get(key.key());
            if (value != null && value.text() != null && !value.text().isBlank()) values.add(value.text().strip());
        });
        if (values.isEmpty()) return ComparisonResolvedValue.absent();
        if (values.stream().map(ComparisonValueResolver::normalizeText).distinct().count() > 1) {
            return ComparisonResolvedValue.conflicting();
        }
        return ComparisonResolvedValue.ofText(values.getFirst());
    }

    /** Metin eşleşmesinde büyük/küçük harf ve tekrar eden boşluk farkı yok sayılır. */
    static String normalizeText(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /**
     * RAM gerçek gecikmesi (ns) = CL x {@link #LATENCY_FACTOR} / hız(MT/s), {@link #LATENCY_SCALE} basamağa
     * yuvarlanır. Hız veya CL çelişkiliyse sonuç çelişki, biri eksikse eksiktir. Kaynakta ilk kelime gecikmesi
     * de varsa hesapla uyumu çapraz kontrol edilir (veri setindeki hatalı CL/hız çiftini yakalamak için).
     */
    static ComparisonResolvedValue ramTrueLatency(List<CatalogSourceSpecs> sources) {
        var rate = number(sources, ComparisonCriterion.RAM_DATA_RATE.sourceKeys(), ComparisonCriterion.RAM_DATA_RATE.unit());
        var cas = number(sources, CAS_KEYS, "");
        if (rate.conflict() || cas.conflict()) return ComparisonResolvedValue.conflicting();
        if (rate.isMissing() || cas.isMissing()) return ComparisonResolvedValue.absent();
        var computed = cas.number().multiply(LATENCY_FACTOR).divide(rate.number(), LATENCY_SCALE, RoundingMode.HALF_UP);
        var firstWord = number(sources, FIRST_WORD_KEYS, "ns");
        if (firstWord.conflict()) return ComparisonResolvedValue.conflicting();
        if (!firstWord.isMissing() && computed.subtract(firstWord.number()).abs().compareTo(LATENCY_TOLERANCE_NS) > 0) {
            return ComparisonResolvedValue.conflicting();
        }
        return ComparisonResolvedValue.ofNumber(computed);
    }

    /** Güvenilirlik: pozitif sayı, varsa beklenen featureId ve çevrilebilir birim (anahtar birim veriyorsa kaynak etiketi yerine o kullanılır). */
    private static Optional<BigDecimal> reliableNumber(CatalogSourceSpecs source, ComparisonSourceKey key, String unit) {
        var value = source.typedSpecs() == null ? null : source.typedSpecs().get(key.key());
        if (value == null || value.number() == null || value.number().signum() <= 0) return Optional.empty();
        if (key.featureId() != null && !key.featureId().equals(value.featureId())) return Optional.empty();
        var from = key.unit() != null ? key.unit() : value.unit();
        return Optional.ofNullable(ComparisonUnits.convert(value.number(), from, unit));
    }

    /** Kaynak sağlayıcısına uyan anahtarlar için işlemi çalıştırır (örneğin pcPart anahtarı Icecat kaynağına uygulanmaz). */
    private static void forEachMatch(List<CatalogSourceSpecs> sources, List<ComparisonSourceKey> keys,
            BiConsumer<CatalogSourceSpecs, ComparisonSourceKey> action) {
        for (var source : sources) {
            for (var key : keys) {
                if (key.matches(source.provider())) action.accept(source, key);
            }
        }
    }
}
