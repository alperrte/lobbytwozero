package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealSort;
import jakarta.persistence.criteria.Predicate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/**
 * Fırsat akışı süzgeci ve sıralaması. Yalnız VISIBLE gönderiler listelenir; POPULAR sıralaması son
 * 7 günle sınırlıdır. Aramada başlık ve gövde küçük harfe çevrilip {@code LIKE} ile ({@code \}
 * kaçışlı) aranır. Her sıralama {@code createdAt DESC, id DESC} ile biter, böylece sayfalama
 * kararlı kalır.
 */
@Component
public class HardwareDealSearch {
    /** POPULAR akışının geriye bakış penceresi; eski gönderiler popüler listesinde yer almaz. */
    public static final Duration POPULAR_WINDOW = Duration.ofDays(7);
    private static final String CREATED_AT = "createdAt";

    /** Akış koşulunu üretir; kategori ve arama metni boşsa o süzgeç uygulanmaz. */
    public Specification<HardwareDealPost> feed(DealCategory category, String query, DealSort sort, Instant now) {
        return (root, criteria, cb) -> {
            var parts = new ArrayList<Predicate>();
            parts.add(cb.equal(root.get("status"), DealContentStatus.VISIBLE));
            if (category != null) parts.add(cb.equal(root.get("category"), category));
            if (sort == DealSort.POPULAR) {
                parts.add(cb.greaterThanOrEqualTo(root.get(CREATED_AT), now.minus(POPULAR_WINDOW)));
            }
            var pattern = pattern(query);
            if (pattern != null) {
                parts.add(cb.or(cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("body")), pattern, '\\')));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    /**
     * {@code popularityScore} veritabanında üretilen bir sütundur: (yukarı oy - aşağı oy) * 2 +
     * yorum sayısı.
     */
    public Sort order(DealSort sort) {
        var tie = Sort.by(Sort.Order.desc(CREATED_AT), Sort.Order.desc("id"));
        return switch (sort) {
            case NEW -> tie;
            case POPULAR -> Sort.by(Sort.Order.desc("popularityScore")).and(tie);
            case COMMENTED -> Sort.by(Sort.Order.desc("commentCount")).and(tie);
        };
    }

    /**
     * Kullanıcı metnindeki LIKE joker karakterlerini ({@code % _ \}) kaçışlayıp {@code %metin%}
     * desenini üretir.
     */
    private static String pattern(String query) {
        if (query == null || query.isBlank()) return null;
        var escaped = query.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
