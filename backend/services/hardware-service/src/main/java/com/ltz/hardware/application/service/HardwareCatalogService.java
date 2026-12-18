package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.ArchiveCatalogEntryRequest;
import com.ltz.hardware.api.dto.request.CreateHardwareProductRequest;
import com.ltz.hardware.api.dto.request.HardwareCatalogFilter;
import com.ltz.hardware.api.dto.request.UpdateHardwareProductRequest;
import com.ltz.hardware.api.dto.response.HardwareCatalogPageResponse;
import com.ltz.hardware.api.dto.response.HardwareProductResponse;
import com.ltz.hardware.api.dto.response.HardwareProductResponse.CatalogReviewSummary;
import com.ltz.hardware.application.mapper.HardwareCatalogMapper;
import com.ltz.hardware.application.mapper.HardwareComponentMapper;
import com.ltz.hardware.application.port.CatalogWriteAccess;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.GpuVendor;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareBrandRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogAuditRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogSearch;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareCatalogSourceRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Katalog ürünü yönetimi ve arama. Yazma işlemleri yazma yetkisi, iyimser sürüm kontrolü ve aynı işlemde
 * denetim kaydı ister; markalar aktif olmalıdır. Okumalar yalnız ACTIVE ürünleri döner.
 */
@Service
public class HardwareCatalogService {
    /** Keşif (discovery) görünümünde gösterilen kategoriler; COOLING, PSU gibi diğer kategoriler dışarıda kalır. */
    private static final List<ComponentCategory> DISCOVERY_CATEGORIES = List.of(ComponentCategory.CPU,
            ComponentCategory.MOTHERBOARD, ComponentCategory.RAM, ComponentCategory.STORAGE, ComponentCategory.GPU);
    // Teknik özellik adları: ilk üçü HardwareSpecifications JPA alanı (aralık/liste süzgeci), CHIPSET ise kaynağın
    // typed_specs JSON anahtarıdır.
    private static final String CAPACITY_GB = "capacityGb";
    private static final String CLOCK_MHZ = "clockMhz";
    private static final String CORE_COUNT = "coreCount";
    private static final String CHIPSET = "chipset";

    private final HardwareProductRepository products;
    private final HardwareBrandRepository brands;
    private final HardwareCatalogAuditRepository audit;
    private final CatalogWriteAccess access;
    private final CurrentActor actor;
    private final HardwareCatalogMapper mapper;
    private final HardwareComponentMapper componentMapper;
    private final HardwareCatalogSourceRepository sources;
    private final HardwareReviewService reviews;

    public HardwareCatalogService(HardwareProductRepository products, HardwareBrandRepository brands,
            HardwareCatalogAuditRepository audit, CatalogWriteAccess access, CurrentActor actor,
            HardwareCatalogMapper mapper, HardwareComponentMapper componentMapper, HardwareCatalogSourceRepository sources,
            HardwareReviewService reviews) {
        this.products = products;
        this.brands = brands;
        this.audit = audit;
        this.access = access;
        this.actor = actor;
        this.mapper = mapper;
        this.componentMapper = componentMapper;
        this.sources = sources;
        this.reviews = reviews;
    }

    /** Markalar aktif olmalıdır; ürün ve denetim kaydı tek işlemde yazılır. */
    @Transactional
    public HardwareProductResponse create(CreateHardwareProductRequest request) {
        UUID actorId = access.requireWriter();
        var product = new HardwareProduct(request.category(), request.model(),
                componentMapper.toSpecifications(request.specifications()), selectBrands(request.brandIds()));
        product = products.saveAndFlush(product);
        audit.append(actorId, "CREATE_PRODUCT", product.getId(), request.reason());
        return mapper.product(product);
    }

    /** Ürün yazma kilidiyle okunur ve istemci sürümü doğrulanır; marka kümesi tümden değiştirilir. */
    @Transactional
    public HardwareProductResponse update(UUID id, UpdateHardwareProductRequest request) {
        UUID actorId = access.requireWriter();
        var product = findForUpdate(id);
        product.requireVersion(request.version());
        product.update(request.model(), componentMapper.toSpecifications(request.specifications()),
                selectBrands(request.brandIds()));
        products.flush();
        audit.append(actorId, "UPDATE_PRODUCT", id, request.reason());
        return mapper.product(product);
    }

    /** Ürün silinmez, ARCHIVED yapılır; profil bileşenleri model ve marka adını kendi satırında kopya taşır. */
    @Transactional
    public void archive(UUID id, ArchiveCatalogEntryRequest request) {
        UUID actorId = access.requireWriter();
        var product = findForUpdate(id);
        product.requireVersion(request.version());
        product.archive();
        products.flush();
        audit.append(actorId, "ARCHIVE_PRODUCT", id, request.reason());
    }

    /** Yalnız ACTIVE ürün döner; kaynak (Icecat/PC parça) içeriği {@code hardware_product_sources}'tan eklenir. */
    @Transactional(readOnly = true)
    public HardwareProductResponse detail(UUID id) {
        actor.requireUserId();
        return mapper.product(products.findByIdAndStatus(id, CatalogStatus.ACTIVE)
                .orElseThrow(HardwareNotFoundException::new)).withSource(sources.load(Set.of(id)).get(id));
    }

    /**
     * Normal katalog listesi. REPEATABLE_READ: sayfa, toplam sayı, marka ve kaynak içerikleri ayrı sorgularla
     * okunur; hepsinin aynı anlık görüntüden gelmesi gerekir.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareCatalogPageResponse<HardwareProductResponse> list(HardwareCatalogFilter filter, int page, int size) {
        return listPage(filter, page, size, false);
    }

    /** Keşif ekranı için liste; {@code discovery} true ise kategori kısıtı ve yorum özetleri eklenir (bkz. listPage). */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareCatalogPageResponse<HardwareProductResponse> list(HardwareCatalogFilter filter, int page, int size, boolean discovery) {
        return listPage(filter, page, size, discovery);
    }

    /**
     * Filtreden dinamik sorgu kurar; aralık geçersizse reddeder. {@code discovery} açıksa yalnız
     * {@link #DISCOVERY_CATEGORIES} döner ve aynı anlık görüntüden yorum özetleri eklenir. Sıralama normalizedModel, id'dir.
     * Sayfa yalnız ürün kimliklerini seçer; markalar ayrı toplu sorguyla (N+1 olmadan) getirilir.
     */
    private HardwareCatalogPageResponse<HardwareProductResponse> listPage(HardwareCatalogFilter filter, int page, int size, boolean discovery) {
        var viewer = actor.requireUserId();
        if (!filter.isRangesValid()) throw new IllegalArgumentException("Geçersiz teknik aralık");
        var criteria = HardwareCatalogSearch.matching(new HardwareCatalogSearch.Selection(filter.q(), CatalogStatus.ACTIVE, filter.category(),
                filter.brandId(), filter.brand()), new HardwareCatalogSearch.Constraints(List.of(
                        new HardwareCatalogSearch.NumericRange(CAPACITY_GB, filter.minCapacityGb(), filter.maxCapacityGb()),
                        new HardwareCatalogSearch.NumericRange(CLOCK_MHZ, filter.minClockMhz(), filter.maxClockMhz()),
                        new HardwareCatalogSearch.NumericRange(CORE_COUNT, filter.minCoreCount(), filter.maxCoreCount()),
                        new HardwareCatalogSearch.NumericRange("powerWatts", filter.minPowerWatts(), filter.maxPowerWatts())),
                List.of(
                        new HardwareCatalogSearch.NumericIn(CAPACITY_GB, filter.capacityGb()),
                        new HardwareCatalogSearch.NumericIn(CLOCK_MHZ, filter.clockMhz()),
                        new HardwareCatalogSearch.NumericIn(CORE_COUNT, filter.coreCount())),
                List.of(
                        new HardwareCatalogSearch.TextValue("memoryType", filter.memoryType()),
                        new HardwareCatalogSearch.TextValue("socket", filter.socket()),
                        new HardwareCatalogSearch.TextValue("interfaceType", filter.interfaceType()),
                        new HardwareCatalogSearch.TextValue("formFactor", filter.formFactor())),
                List.of(
                        new HardwareCatalogSearch.TypedSpec(CHIPSET, filter.chipset(), null),
                        new HardwareCatalogSearch.TypedSpec("storageType", filter.storageType(), null),
                        new HardwareCatalogSearch.TypedSpec("maximumMemoryGb", null, filter.maximumMemoryGb()),
                        new HardwareCatalogSearch.TypedSpec("memorySlots", null, filter.memorySlots()),
                        new HardwareCatalogSearch.TypedSpec("casLatency", null, filter.casLatency())),
                List.of(new HardwareCatalogSearch.TypedPrefix(CHIPSET,
                        GpuVendor.prefixes(filter.gpuVendor()))),
                List.of(new HardwareCatalogSearch.TypedPresence("integratedGraphics",
                        Boolean.TRUE.equals(filter.integratedGraphics())))));
        if (discovery) criteria = criteria.and((root, query, cb) -> root.get("category").in(DISCOVERY_CATEGORIES));
        var result = products.findAll(criteria,
                PageRequest.of(page, size, Sort.by("normalizedModel", "id")));
        if (result.isEmpty()) return new HardwareCatalogPageResponse<>(List.of(), page, size,
                result.getTotalElements(), result.getTotalPages());
        var hydrated = products.findWithBrands(result.stream().map(HardwareProduct::getId).toList()).stream()
                .collect(Collectors.toMap(HardwareProduct::getId, Function.identity()));
        var content = sources.load(hydrated.keySet());
        Map<UUID, CatalogReviewSummary> summaries = discovery ? reviews.catalogSummaries(viewer, hydrated.keySet()) : Map.of();
        var items = result.stream().map(p -> {
            var id = p.getId();
            var summary = discovery ? summaries.getOrDefault(id, CatalogReviewSummary.EMPTY) : null;
            return mapper.product(hydrated.get(id)).withCatalogDetails(content.get(id), summary);
        }).toList();
        return new HardwareCatalogPageResponse<>(items, page, size, result.getTotalElements(), result.getTotalPages());
    }

    /** İstenen her marka aktif olmalıdır; biri eksik veya arşivliyse 404 (hangisinin eksik olduğu açıklanmaz). */
    private Set<HardwareBrand> selectBrands(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) return Set.of();
        var selected = brands.findActiveForSelection(ids);
        if (selected.size() != ids.size()) throw new HardwareNotFoundException();
        return new HashSet<>(selected);
    }

    /** Ürünü yazma kilidiyle okur; aynı üründe eşzamanlı yazmalar sıraya girer. */
    private HardwareProduct findForUpdate(UUID id) {
        return products.findForUpdate(id).orElseThrow(HardwareNotFoundException::new);
    }
}
