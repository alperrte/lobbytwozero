package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareProductSourceView;
import com.ltz.hardware.domain.enums.CatalogStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Katalog ürün listesi için JPA {@code Specification} üretir. Değerler bağlı parametredir; SQL
 * kimlikleri istekten gelmez. Arama {@code LIKE} ile yapılır, özel karakterler {@code '!'} ile
 * kaçışlanır.
 */
public final class HardwareCatalogSearch {
    private static final String JSONB_EXTRACT_PATH_TEXT = "jsonb_extract_path_text";
    private static final String TYPED_SPECS = "typedSpecs";
    private static final String STATUS = "status";
    /** {@code typed_specs} içindeki sayısal ve metinsel değer alanlarının JSON anahtarları. */
    private static final String JSON_NUMBER = "number";
    private static final String JSON_TEXT = "text";
    private HardwareCatalogSearch() { }

    public record NumericRange(String attribute, Integer min, Integer max) { }
    /** Değerlerden herhangi biriyle büyük/küçük harf duyarsız eşleşme; değer yoksa koşul yoktur. */
    public record TextValue(String attribute, List<String> values) { }
    /** Sütun değerlerden birine eşit olmalıdır; değer yoksa koşul yoktur. */
    public record NumericIn(String attribute, List<Integer> values) { }
    /**
     * Kaynağın {@code typed_specs} JSON'undaki bir anahtarda tam eşleşme; {@code key} her zaman
     * sunucu tarafı izin listesinden gelir. Birden çok değer alternatiftir (OR).
     */
    public record TypedSpec(String key, List<String> texts, List<Integer> numbers) {
        public TypedSpec {
            texts = texts == null ? List.of() : texts.stream().filter(t -> t != null && !t.isBlank()).toList();
            numbers = numbers == null ? List.of() : numbers.stream().filter(java.util.Objects::nonNull).toList();
        }
        public boolean active() { return !texts.isEmpty() || !numbers.isEmpty(); }
    }
    /**
     * {@code key} altındaki metin {@code prefixes} değerlerinden biriyle (küçük harf, sunucu izin
     * listesinden) başlamalıdır.
     */
    public record TypedPrefix(String key, List<String> prefixes) { }

    /**
     * {@code required} ise anahtar dolu olmalıdır: null, boş veya {@code "false"} olmayan bir
     * değer.
     */
    public record TypedPresence(String key, boolean required) { }
    public record Selection(String model, CatalogStatus status,
            com.ltz.hardware.domain.enums.ComponentCategory category, List<UUID> brandIds, String brand) { }
    public record Constraints(List<NumericRange> ranges, List<NumericIn> numbers, List<TextValue> texts,
            List<TypedSpec> typed, List<TypedPrefix> prefixes, List<TypedPresence> present) { }

    /** Seçim ve kısıtlamaları tek bir koşulda birleştirir (hepsi AND). */
    public static Specification<HardwareProduct> matching(Selection selection, Constraints constraints) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get(STATUS), selection.status()));
            if (selection.category() != null) predicates.add(cb.equal(root.get("category"), selection.category()));
            search(root, query, cb, selection.model(), predicates);
            manufacturer(root, query, cb, selection.brandIds(), selection.brand(), predicates);
            Path<Object> specs = root.get("specifications");
            constraints.ranges().forEach(range -> range(cb, specs.get(range.attribute()), range, predicates));
            constraints.numbers().forEach(in -> numbersIn(specs.get(in.attribute()), in.values(), predicates));
            constraints.texts().forEach(text -> exact(cb, specs.get(text.attribute()), text.values(), predicates));
            typedSpecs(root, query, cb, constraints.typed(), constraints.prefixes(), constraints.present(), predicates);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Teknik değerler yalnız DOĞRULANMIŞ (VERIFIED) kaynaklarda aranır; ürünün en az bir kaynağı
     * tüm koşulları sağlamalıdır ({@code EXISTS} alt sorgusu). Sayısal değer
     * {@code jsonb_extract_path_text(typed_specs, anahtar, 'number')} ile, metin ise
     * {@code 'text'} ile okunur. Bu fonksiyon JPA'da tanımlı olmadığından Criteria
     * {@code function} çağrısıyla kullanılır; böylece sorgu yerel SQL'e düşmeden Specification
     * ile sayfalanabilir kalır.
     */
    private static void typedSpecs(Root<HardwareProduct> root, CriteriaQuery<?> query, CriteriaBuilder cb,
            List<TypedSpec> typed, List<TypedPrefix> prefixes, List<TypedPresence> present, List<Predicate> predicates) {
        List<TypedSpec> active = typed.stream().filter(TypedSpec::active).toList();
        List<TypedPrefix> prefixed = prefixes.stream().filter(p -> !p.prefixes().isEmpty()).toList();
        List<TypedPresence> required = present.stream().filter(TypedPresence::required).toList();
        if (active.isEmpty() && prefixed.isEmpty() && required.isEmpty()) return;
        Subquery<UUID> sources = query.subquery(UUID.class);
        Root<HardwareProductSourceView> source = sources.from(HardwareProductSourceView.class);
        List<Predicate> inner = new ArrayList<>();
        inner.add(cb.equal(source.get("quality"), "VERIFIED"));
        for (TypedSpec spec : active) {
            List<Predicate> alternatives = new ArrayList<>();
            if (!spec.numbers().isEmpty()) {
                Expression<String> value = cb.function(JSONB_EXTRACT_PATH_TEXT, String.class,
                        source.get(TYPED_SPECS), cb.literal(spec.key()), cb.literal(JSON_NUMBER));
                alternatives.add(((org.hibernate.query.criteria.JpaExpression<String>) value).cast(BigDecimal.class)
                        .in(spec.numbers().stream().map(BigDecimal::valueOf).toList()));
            }
            if (!spec.texts().isEmpty()) {
                Expression<String> value = cb.function(JSONB_EXTRACT_PATH_TEXT, String.class,
                        source.get(TYPED_SPECS), cb.literal(spec.key()), cb.literal(JSON_TEXT));
                alternatives.add(cb.lower(value).in(spec.texts().stream().map(t -> t.strip().toLowerCase(Locale.ROOT)).toList()));
            }
            inner.add(cb.or(alternatives.toArray(Predicate[]::new)));
        }
        for (TypedPrefix spec : prefixed) {
            Expression<String> value = cb.lower(cb.function(JSONB_EXTRACT_PATH_TEXT, String.class,
                    source.get(TYPED_SPECS), cb.literal(spec.key()), cb.literal(JSON_TEXT)));
            inner.add(cb.or(spec.prefixes().stream().map(p -> cb.like(value, p + "%")).toArray(Predicate[]::new)));
        }
        for (TypedPresence spec : required) {
            Expression<String> value = cb.function(JSONB_EXTRACT_PATH_TEXT, String.class,
                    source.get(TYPED_SPECS), cb.literal(spec.key()), cb.literal(JSON_TEXT));
            inner.add(cb.isNotNull(value));
            inner.add(cb.notEqual(cb.trim(value), ""));
            inner.add(cb.notEqual(cb.lower(cb.trim(value)), "false"));
        }
        sources.select(source.get("productId")).where(inner.toArray(Predicate[]::new));
        predicates.add(root.get("id").in(sources));
    }

    /** Serbest metin aramasında değerlendirilen en fazla belirteç sayısı (sorgu karmaşıklığını sınırlar). */
    private static final int MAX_SEARCH_TOKENS = 8;
    /**
     * Bu uzunluktan kısa belirteçler yalnız kelime başında eşleşir; uzun olanlar kelimenin içinde
     * de eşleşebilir.
     */
    private static final int SUBSTRING_FROM = 3;

    /**
     * Serbest metin araması: metin boşluklardan bölünür (en çok {@value #MAX_SEARCH_TOKENS}
     * belirteç) ve her belirteç modelle ya da markalardan biriyle eşleşmelidir;
     * {@code "amd ryzen 98"} Ryzen 9 9800X3D'yi bulur. {@code "r"} gibi kısa belirteç yalnız
     * kelime başında (model kelimeleri boşluk veya tireden sonra başlar), üç ve daha uzun belirteç
     * ({@code "x3d"}) kelime içinde de eşleşir.
     */
    private static void search(Root<HardwareProduct> root, CriteriaQuery<?> query, CriteriaBuilder cb, String text,
            List<Predicate> predicates) {
        if (text == null || text.isBlank()) return;
        String[] tokens = CatalogText.normalize(text, HardwareProduct.MODEL_MAX_LENGTH).split(" ");
        for (int index = 0; index < tokens.length && index < MAX_SEARCH_TOKENS; index++) {
            String token = tokens[index].replace("!", "!!").replace("%", "!%").replace("_", "!_");
            if (token.isEmpty()) continue;
            Subquery<UUID> brands = query.subquery(UUID.class);
            Root<HardwareProduct> owner = brands.from(HardwareProduct.class);
            Join<HardwareProduct, HardwareBrand> brand = owner.join("brands");
            brands.select(owner.get("id")).where(cb.equal(owner.get("id"), root.get("id")),
                    cb.equal(brand.get(STATUS), CatalogStatus.ACTIVE),
                    wordMatch(cb, brand.get("normalizedName"), token));
            predicates.add(cb.or(wordMatch(cb, root.get("normalizedModel"), token), cb.exists(brands)));
        }
    }

    /** {@code token} zaten {@code '!'} ile LIKE kaçışlıdır. */
    private static Predicate wordMatch(CriteriaBuilder cb, Expression<String> path, String token) {
        // Harf veya rakamla başlamayan belirtecin (kaçışlı "!"/"%"/"_" ya da noktalama)
        // bağlanacağı bir kelime başı yoktur; her yerde aranır.
        if (token.length() >= SUBSTRING_FROM || !Character.isLetterOrDigit(token.codePointAt(0))) {
            return cb.like(path, "%" + token + "%", '!');
        }
        return cb.or(cb.like(path, token + "%", '!'), cb.like(path, "% " + token + "%", '!'),
                cb.like(path, "%-" + token + "%", '!'));
    }

    /**
     * Marka kimliği veya adıyla süzer; yalnız aktif markalar sayılır, çoklu marka eşleşmesi için
     * sonuç DISTINCT yapılır.
     */
    private static void manufacturer(Root<HardwareProduct> root, CriteriaQuery<?> query, CriteriaBuilder cb,
            List<UUID> brandIds, String name, List<Predicate> predicates) {
        if (brandIds.isEmpty() && (name == null || name.isBlank())) return;
        Join<HardwareProduct, HardwareBrand> joined = root.join("brands");
        query.distinct(true);
        predicates.add(cb.equal(joined.get(STATUS), CatalogStatus.ACTIVE));
        if (!brandIds.isEmpty()) predicates.add(joined.get("id").in(brandIds));
        contains(cb, joined.get("normalizedName"), name, HardwareBrand.NAME_MAX_LENGTH, predicates);
    }

    /** Kaçışlı {@code LIKE '%metin%'} koşulu ekler; metin önce {@code limit} uzunluğa normalleştirilir. */
    private static void contains(CriteriaBuilder cb, Expression<String> path, String text, int limit,
            List<Predicate> predicates) {
        if (text == null || text.isBlank()) return;
        String escaped = CatalogText.normalize(text, limit).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        predicates.add(cb.like(path, "%" + escaped + "%", '!'));
    }

    private static void range(CriteriaBuilder cb, Expression<Integer> path, NumericRange range,
            List<Predicate> predicates) {
        if (range.min() != null) predicates.add(cb.ge(path, range.min()));
        if (range.max() != null) predicates.add(cb.le(path, range.max()));
    }

    private static void numbersIn(Expression<Integer> path, List<Integer> values, List<Predicate> predicates) {
        if (!values.isEmpty()) predicates.add(path.in(values));
    }

    private static void exact(CriteriaBuilder cb, Expression<String> path, List<String> values,
            List<Predicate> predicates) {
        List<String> lowered = values.stream().filter(v -> v != null && !v.isBlank())
                .map(v -> v.strip().toLowerCase(Locale.ROOT)).toList();
        if (!lowered.isEmpty()) predicates.add(cb.lower(path).in(lowered));
    }
}
