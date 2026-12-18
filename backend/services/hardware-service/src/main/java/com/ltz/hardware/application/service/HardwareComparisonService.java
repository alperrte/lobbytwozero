package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CompareHardwareComponentsRequest;
import com.ltz.hardware.api.dto.request.CompareHardwareIdsRequest;
import com.ltz.hardware.api.dto.response.ComponentCountResponse;
import com.ltz.hardware.api.dto.response.HardwareComparisonResponse;
import com.ltz.hardware.api.dto.response.HardwareProfileComparisonItem;
import com.ltz.hardware.api.dto.response.HardwareTechnicalComparisonItem;
import com.ltz.hardware.application.mapper.HardwareComponentMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareComponent;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareProfile;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareComponentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProfileRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yan yana karşılaştırma. Profil ve profil bileşeni karşılaştırmasında iki taraf da isteyen kullanıcıya ait
 * olmalıdır (aksi 404). Katalog karşılaştırması iki aktif ürünün aynı kategoride olmasını ister. Kapasite
 * toplamı yalnız bilinen kapasiteleri sayar; kapasitesi bilinmeyen adetler ayrı raporlanır.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class HardwareComparisonService {
    private final HardwareProfileRepository profiles;
    private final HardwareComponentRepository components;
    private final HardwareProductRepository products;
    private final CurrentActor actor;
    private final HardwareComponentMapper mapper;

    public HardwareComparisonService(HardwareProfileRepository profiles, HardwareComponentRepository components,
            HardwareProductRepository products, CurrentActor actor, HardwareComponentMapper mapper) {
        this.profiles = profiles;
        this.components = components;
        this.products = products;
        this.actor = actor;
        this.mapper = mapper;
    }

    /** İki profil de çağıranın olmalıdır; sayımlar tek toplu sorguyla ({@code countsByProfiles}) alınır. */
    public HardwareComparisonResponse<HardwareProfileComparisonItem> profiles(CompareHardwareIdsRequest request) {
        var userId = actor.requireUserId();
        var left = owned(request.leftId(), userId);
        var right = owned(request.rightId(), userId);
        var counts = components.countsByProfiles(List.of(left.getId(), right.getId()));
        return new HardwareComparisonResponse<>(summary(left, counts), summary(right, counts));
    }

    /** Sahiplik denetimi (IDOR): başkasının veya olmayan profil aynı 404 ile döner. */
    private HardwareProfile owned(UUID id, UUID userId) {
        return profiles.findByIdAndUserId(id, userId).orElseThrow(HardwareNotFoundException::new);
    }

    /**
     * Toplu sayımdan bu profile ait satırları ayıklar. Kayıtsız kategori 0/0 görünür; RAM ve depolama için bilinen
     * kapasite toplamı ile kapasitesi bilinmeyen adet ayrı tutulur (bilinmeyen adet 0 GB sayılmaz).
     */
    private HardwareProfileComparisonItem summary(HardwareProfile profile,
            List<HardwareComponentRepository.ProfileCategoryCount> counts) {
        var categories = new EnumMap<ComponentCategory, ComponentCountResponse>(ComponentCategory.class);
        for (var category : ComponentCategory.values()) categories.put(category, new ComponentCountResponse(0, 0));
        var ram = new HardwareProfileComparisonItem.Capacity(0, 0);
        var storage = new HardwareProfileComparisonItem.Capacity(0, 0);
        for (var count : counts) {
            if (!count.getProfileId().equals(profile.getId())) continue;
            categories.put(count.getCategory(), new ComponentCountResponse(count.getEntries(), count.getUnits()));
            var capacity = new HardwareProfileComparisonItem.Capacity(count.getKnownCapacityGb(), count.getUnitsWithoutCapacity());
            if (count.getCategory() == ComponentCategory.RAM) ram = capacity;
            if (count.getCategory() == ComponentCategory.STORAGE) storage = capacity;
        }
        return new HardwareProfileComparisonItem(profile.getId(), profile.getDeviceType(), categories, ram, storage);
    }

    /** Her iki bileşen de çağıranın profillerinden olmalıdır ve aynı kategoride olmalıdır. */
    public HardwareComparisonResponse<HardwareTechnicalComparisonItem> components(CompareHardwareComponentsRequest request) {
        var userId = actor.requireUserId();
        var left = component(request.left(), userId);
        var right = component(request.right(), userId);
        sameCategory(left.getCategory(), right.getCategory());
        return new HardwareComparisonResponse<>(technical(left), technical(right));
    }

    /** Önce profil sahipliği, sonra bileşenin o profile ait olması denetlenir; biri tutmazsa 404. */
    private HardwareComponent component(CompareHardwareComponentsRequest.Reference ref, UUID userId) {
        owned(ref.profileId(), userId);
        return components.findByIdAndProfileId(ref.componentId(), ref.profileId()).orElseThrow(HardwareNotFoundException::new);
    }

    private HardwareTechnicalComparisonItem technical(HardwareComponent component) {
        return new HardwareTechnicalComparisonItem(component.getId(), component.getCategory(), component.getModelName(),
                component.getQuantity(), mapper.toSpecificationsResponse(component.getSpecifications()));
    }

    /** Katalog ürünleri herkese açık bilgidir; yalnız kimlik doğrulanır, iki ürün aktif ve aynı kategoride olmalıdır. */
    public HardwareComparisonResponse<HardwareTechnicalComparisonItem> catalogProducts(CompareHardwareIdsRequest request) {
        actor.requireUserId();
        var left = activeProduct(request.leftId());
        var right = activeProduct(request.rightId());
        sameCategory(left.getCategory(), right.getCategory());
        return new HardwareComparisonResponse<>(technical(left), technical(right));
    }

    /** Arşivli veya olmayan ürün 404 döner. */
    private HardwareProduct activeProduct(UUID id) {
        return products.findByIdAndStatus(id, CatalogStatus.ACTIVE).orElseThrow(HardwareNotFoundException::new);
    }

    private HardwareTechnicalComparisonItem technical(HardwareProduct product) {
        return new HardwareTechnicalComparisonItem(product.getId(), product.getCategory(), product.getModel(), null,
                mapper.toSpecificationsResponse(product.getSpecifications()));
    }

    private void sameCategory(ComponentCategory left, ComponentCategory right) {
        if (left != right) throw new IllegalArgumentException("Aynı kategoride iki bileşen gerekli");
    }
}
