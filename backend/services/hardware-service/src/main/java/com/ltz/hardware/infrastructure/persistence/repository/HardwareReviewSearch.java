package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.api.dto.response.HardwareProductResponse.CatalogReviewSummary;
import com.ltz.hardware.api.dto.response.HardwareReviewPageResponse.RatingSummary;
import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy.Decision;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

@Repository
public class HardwareReviewSearch {
    private static final String RATING = "rating";
    private final EntityManager entityManager;
    public HardwareReviewSearch(EntityManager entityManager) { this.entityManager = entityManager; }

    /** REPEATABLE_READ liste transaction'ının aynı snapshot'ındaki tüm adaylar; yorum gövdesi yüklenmez. */
    public Set<UUID> authors(UUID productId) {
        return authors(Set.of(productId));
    }

    public Set<UUID> authors(Set<UUID> productIds) {
        return new HashSet<>(entityManager.createQuery("""
                select distinct r.userId from HardwareReview r
                where r.productId in :productIds and r.status = 'VISIBLE' order by r.userId
                """, UUID.class).setParameter("productIds", productIds)
                .setMaxResults(HardwareReviewAudiencePolicy.MAX_AUTHORS + 1).getResultList());
    }

    public Specification<HardwareReview> visible(UUID productId, UUID viewer, Decision decision) {
        return (root, query, cb) -> filter(root, cb, productId, viewer, decision);
    }

    private Predicate filter(Root<HardwareReview> root, CriteriaBuilder cb,
            UUID productId, UUID viewer, Decision decision) {
        return cb.and(cb.equal(root.get("productId"), productId), visibleTo(root, cb, viewer, decision));
    }

    private Predicate visibleTo(Root<HardwareReview> root, CriteriaBuilder cb, UUID viewer, Decision decision) {
        var own = cb.equal(root.get("userId"), viewer);
        Predicate audience = own;
        if (decision.allowOthers()) {
            audience = decision.blockedAuthors().isEmpty() ? cb.conjunction()
                    : cb.or(own, cb.not(root.get("userId").in(decision.blockedAuthors())));
        }
        return cb.and(cb.equal(root.get("status"), HardwareReviewStatus.VISIBLE), audience);
    }

    public RatingSummary summary(UUID productId, UUID viewer, Decision decision) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(HardwareReview.class);
        query.select(cb.tuple(cb.count(root.get(RATING)), cb.avg(root.<BigDecimal>get(RATING))))
                .where(filter(root, cb, productId, viewer, decision));
        var result = entityManager.createQuery(query).getSingleResult();
        long count = ((Number) result.get(0)).longValue();
        return new RatingSummary(count, roundedAverage((Number) result.get(1)));
    }

    public Map<UUID, CatalogReviewSummary> catalogSummaries(Set<UUID> productIds, UUID viewer, Decision decision) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(HardwareReview.class);
        var product = root.<UUID>get("productId");
        query.select(cb.tuple(product, cb.count(root), cb.avg(root.<BigDecimal>get(RATING))))
                .where(product.in(productIds), visibleTo(root, cb, viewer, decision)).groupBy(product);
        Map<UUID, CatalogReviewSummary> summaries = new HashMap<>();
        for (var row : entityManager.createQuery(query).getResultList()) {
            summaries.put(row.get(0, UUID.class),
                    new CatalogReviewSummary(row.get(1, Long.class), roundedAverage((Number) row.get(2))));
        }
        return summaries;
    }

    private static BigDecimal roundedAverage(Number average) {
        return average == null ? null : BigDecimal.valueOf(average.doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }
}
