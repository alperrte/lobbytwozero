package com.ltz.lfp.infrastructure.persistence.repository;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.jpa.domain.Specification;

import com.ltz.lfp.domain.entity.Listing;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;

/** {@link ListingOwnerCounts} uygulaması; gruplu sayım sorgusunu Criteria ile kurar. */
class ListingOwnerCountsImpl implements ListingOwnerCounts {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Map<UUID, Long> countByOwner(Specification<Listing> specification) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Listing> root = query.from(Listing.class);
        Path<UUID> owner = root.get("ownerId");
        query.multiselect(owner, cb.count(root))
                .where(specification.toPredicate(root, query, cb))
                .groupBy(owner);
        return entityManager.createQuery(query).getResultStream()
                .collect(Collectors.toMap(row -> row.get(0, UUID.class), row -> row.get(1, Long.class)));
    }
}
