package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.HardwareComponent;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Profil bileşenleri. Toplam sorguları: {@code units} = adetlerin toplamı, {@code knownCapacityGb}
 * = adet * kapasite (kapasitesi bilinenler), {@code unitsWithoutCapacity} = kapasitesi bilinmeyen
 * adetler.
 */
public interface HardwareComponentRepository extends JpaRepository<HardwareComponent, UUID> {
    interface CategoryCount {
        ComponentCategory getCategory();
        long getEntries();
        long getUnits();
        long getKnownCapacityGb();
        long getUnitsWithoutCapacity();
    }

    interface ProfileCategoryCount extends CategoryCount {
        UUID getProfileId();
    }
    interface ProfileTotal {
        UUID getProfileId();
        long getTotal();
    }

    /** Profil başına bileşen kaydı sayısı (liste ekranları için toplu sayım). */
    @Query("select c.profileId as profileId, count(c) as total from HardwareComponent c where c.profileId in :profileIds group by c.profileId")
    List<ProfileTotal> totalsByProfiles(List<UUID> profileIds);

    /** Profil ve kategori başına kayıt, adet ve kapasite toplamları (toplu, profil başına sorgu yok). */
    @Query("""
        select c.profileId as profileId, c.category as category, count(c) as entries,
            sum(c.quantity) as units,
            sum(case when c.specifications.capacityGb is null then 0
                else c.quantity * c.specifications.capacityGb end) as knownCapacityGb,
            sum(case when c.specifications.capacityGb is null then c.quantity else 0 end) as unitsWithoutCapacity
        from HardwareComponent c where c.profileId in :profileIds group by c.profileId, c.category
        """)
    List<ProfileCategoryCount> countsByProfiles(List<UUID> profileIds);

    /** Kullanıcının tüm profillerindeki kategori bazlı toplamlar. */
    @Query("""
        select c.category as category, count(c) as entries, sum(c.quantity) as units,
            sum(case when c.specifications.capacityGb is null then 0
                else c.quantity * c.specifications.capacityGb end) as knownCapacityGb,
            sum(case when c.specifications.capacityGb is null then c.quantity else 0 end) as unitsWithoutCapacity
        from HardwareComponent c join HardwareProfile p on p.id = c.profileId
        where p.userId = :userId group by c.category
        """)
    List<CategoryCount> countsByCategory(UUID userId);
    Page<HardwareComponent> findAllByProfileId(UUID profileId, Pageable pageable);
    Page<HardwareComponent> findAllByProfileIdAndCategoryIn(UUID profileId,
            List<ComponentCategory> categories, Pageable pageable);
    Optional<HardwareComponent> findByIdAndProfileId(UUID id, UUID profileId);
    List<HardwareComponent> findAllByProfileIdAndSource(UUID profileId, String source);
    long countByProfileIdAndSource(UUID profileId, String source);
}
