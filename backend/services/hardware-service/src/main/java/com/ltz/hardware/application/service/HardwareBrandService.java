package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.ArchiveCatalogEntryRequest;
import com.ltz.hardware.api.dto.request.CreateHardwareBrandRequest;
import com.ltz.hardware.api.dto.request.UpdateHardwareBrandRequest;
import com.ltz.hardware.api.dto.response.HardwareBrandResponse;
import com.ltz.hardware.api.dto.response.HardwareCatalogPageResponse;
import com.ltz.hardware.application.mapper.HardwareCatalogMapper;
import com.ltz.hardware.application.port.CatalogWriteAccess;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareBrandRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogAuditRepository;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Katalog markası yönetimi. Yazma işlemleri katalog yazma yetkisi ister, iyimser sürüm kontrolü yapar ve
 * denetim kaydını aynı işlemde yazar. Okumalar kimlik doğrulaması ister ve yalnız ACTIVE markaları gösterir.
 */
@Service
public class HardwareBrandService {
    private final HardwareBrandRepository brands;
    private final HardwareCatalogAuditRepository audit;
    private final CatalogWriteAccess access;
    private final CurrentActor actor;
    private final HardwareCatalogMapper mapper;

    public HardwareBrandService(HardwareBrandRepository brands, HardwareCatalogAuditRepository audit,
            CatalogWriteAccess access, CurrentActor actor, HardwareCatalogMapper mapper) {
        this.brands = brands;
        this.audit = audit;
        this.access = access;
        this.actor = actor;
        this.mapper = mapper;
    }

    /** Yazma yetkisi doğrulanır; kayıt ve denetim satırı tek işlemde yazılır (biri başarısızsa ikisi de geri alınır). */
    @Transactional
    public HardwareBrandResponse create(CreateHardwareBrandRequest request) {
        UUID actorId = access.requireWriter();
        var brand = brands.saveAndFlush(new HardwareBrand(request.name()));
        audit.append(actorId, "CREATE_BRAND", brand.getId(), request.reason());
        return mapper.brand(brand);
    }

    /**
     * Marka satırı yazma kilidiyle okunur ({@code findForUpdate}), ardından istemcinin sürümü doğrulanır; böylece
     * eşzamanlı iki güncellemeden biri sürüm çakışması alır. {@code flush} çakışmayı denetim kaydından önce ortaya çıkarır.
     */
    @Transactional
    public HardwareBrandResponse update(UUID id, UpdateHardwareBrandRequest request) {
        UUID actorId = access.requireWriter();
        var brand = findForUpdate(id);
        brand.requireVersion(request.version());
        brand.rename(request.name());
        brands.flush();
        audit.append(actorId, "UPDATE_BRAND", id, request.reason());
        return mapper.brand(brand);
    }

    /** Markayı silmez, ARCHIVED yapar; okuma uçlarında, seçimde ve ürün yanıtlarında görünmez. */
    @Transactional
    public void archive(UUID id, ArchiveCatalogEntryRequest request) {
        UUID actorId = access.requireWriter();
        var brand = findForUpdate(id);
        brand.requireVersion(request.version());
        brand.archive();
        brands.flush();
        audit.append(actorId, "ARCHIVE_BRAND", id, request.reason());
    }

    /** Arşivlenmiş marka da bulunamadı (404) sayılır; varlığı sızdırılmaz. */
    @Transactional(readOnly = true)
    public HardwareBrandResponse detail(UUID id) {
        actor.requireUserId();
        return mapper.brand(brands.findByIdAndStatus(id, CatalogStatus.ACTIVE)
                .orElseThrow(HardwareNotFoundException::new));
    }

    /** ACTIVE markalar normalizedName ve id sırasıyla sayfalanır; id eşit adlarda sırayı kararlı tutar. */
    @Transactional(readOnly = true)
    public HardwareCatalogPageResponse<HardwareBrandResponse> list(int page, int size) {
        actor.requireUserId();
        var result = brands.findByStatus(CatalogStatus.ACTIVE,
                PageRequest.of(page, size, Sort.by("normalizedName", "id")));
        return new HardwareCatalogPageResponse<>(result.map(mapper::brand).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    private HardwareBrand findForUpdate(UUID id) {
        return brands.findForUpdate(id).orElseThrow(HardwareNotFoundException::new);
    }
}
