package com.ltz.lfp.infrastructure.persistence.repository;

import java.util.Map;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import com.ltz.lfp.domain.entity.Listing;

/** Süzgece uyan ilanların sahip başına sayısı; toplam sayımda engelli sahipleri düşebilmek için. */
public interface ListingOwnerCounts {

    /** Koşula uyan ilanların sahip başına sayısı (engelli sahipleri toplamdan düşmek için). */
    Map<UUID, Long> countByOwner(Specification<Listing> specification);
}
