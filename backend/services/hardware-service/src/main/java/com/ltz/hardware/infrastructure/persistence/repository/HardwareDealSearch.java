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

/** Feed filters and orders. Every order ends with createdAt DESC, id DESC so paging is stable. */
@Component
public class HardwareDealSearch {
    public static final Duration POPULAR_WINDOW = Duration.ofDays(7);

    public Specification<HardwareDealPost> feed(DealCategory category, String query, DealSort sort, Instant now) {
        return (root, criteria, cb) -> {
            var parts = new ArrayList<Predicate>();
            parts.add(cb.equal(root.get("status"), DealContentStatus.VISIBLE));
            if (category != null) parts.add(cb.equal(root.get("category"), category));
            if (sort == DealSort.POPULAR) {
                parts.add(cb.greaterThanOrEqualTo(root.get("createdAt"), now.minus(POPULAR_WINDOW)));
            }
            var pattern = pattern(query);
            if (pattern != null) {
                parts.add(cb.or(cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("body")), pattern, '\\')));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    public Sort order(DealSort sort) {
        var tie = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        return switch (sort) {
            case NEW -> tie;
            case POPULAR -> Sort.by(Sort.Order.desc("popularityScore")).and(tie);
            case COMMENTED -> Sort.by(Sort.Order.desc("commentCount")).and(tie);
        };
    }

    private static String pattern(String query) {
        if (query == null || query.isBlank()) return null;
        var escaped = query.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
