package com.ltz.performance.infrastructure.client;

import com.ltz.performance.application.port.HardwareProfileDirectory;
import com.ltz.performance.application.port.HardwareSnapshot;
import com.ltz.performance.domain.exception.ServiceDependencyUnavailableException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Hardware Service HW-17 {@code POST /api/v1/hardware/profiles/batch}: owner-only; çağıranın kendi Bearer'ı
 * iletilir, Hardware sahip olmayan veya olmayan profil için 404 verir. Yalnızca sahiplik sorulur
 * (page 0, size 1). 404 dışındaki her belirsizlik kapalı başarısızlık olarak 503'e gider.
 * Gerçek Auth/Hardware/Performance/Gateway kabulü {@code ops/dev.mjs e2e performance} içinde owner profil seçimi,
 * yabancı/olmayan profil reddi ve Hardware kesintisinde kayıtsız 503 senaryolarını kapsar.
 */
@Component
public class HardwareServiceProfileDirectory implements HardwareProfileDirectory {
    private static final String UNAVAILABLE = ServiceDependencyUnavailableException.HARDWARE_SERVICE_UNAVAILABLE;
    private static final String BEARER_PREFIX = "Bearer ";
    private static final int SNAPSHOT_PAGE_SIZE = 100;
    private static final int SNAPSHOT_MAX_PAGES = 5;
    /** Deneyim tablosundaki {@code cpu_name}/{@code gpu_name} sütun uzunluğu; uzun adlar kesilir, kayıt reddedilmez. */
    private static final int MAX_NAME_LENGTH = 200;
    /** Makul bir bilgisayar için üst sınır; bozuk ya da uydurma kapasite değerleri özete girmez. */
    private static final int MAX_RAM_GB = 4096;

    private final BoundedJsonClient client;
    private final PerformanceClientProperties properties;
    private final ObjectMapper mapper;

    public HardwareServiceProfileDirectory(PerformanceClientProperties properties, ObjectMapper mapper) {
        this.client = new BoundedJsonClient(properties.connectTimeout(), properties.readTimeout());
        this.properties = properties;
        this.mapper = mapper;
    }

    /** Profilin çağırana ait olduğunu, Hardware'in yalnız sahibe yanıt veren batch ucundan doğrular (IDOR yok). */
    @Override
    public boolean isOwnedProfile(String authorization, UUID profileId) {
        return findProfile(authorization, profileId) != null;
    }

    /**
     * Sahip olunan profilin güncel sürümünü verir; ölçüm bağlamı bu sürüme bağlanır. Sürüm biçimi bozuksa tahmin
     * edilmez, kapalı başarısızlıkla 503 verilir.
     */
    @Override
    public OptionalLong ownedProfileVersion(String authorization, UUID profileId) {
        var profile = findProfile(authorization, profileId);
        if (profile == null) return OptionalLong.empty();
        var version = profile.path("profileVersion");
        if (!version.isIntegralNumber() || !version.canConvertToLong() || version.asLong() < 0) {
            throw new ServiceDependencyUnavailableException(UNAVAILABLE);
        }
        return OptionalLong.of(version.asLong());
    }

    /**
     * Donanım özeti: ilk CPU ve ilk GPU (productId + modelName) ile toplam RAM (capacityGb x quantity).
     * Yalnız bu alanlar çıkarılır; profil adı, seri no ve diğer bileşenler taşınmaz. Sayfalar sınırlıdır.
     */
    @Override
    public Optional<HardwareSnapshot> ownedSnapshot(String authorization, UUID profileId) {
        var summary = new SnapshotComponents();
        for (int page = 0; page < SNAPSHOT_MAX_PAGES; page++) {
            var profile = findProfile(authorization, profileId, page, SNAPSHOT_PAGE_SIZE);
            if (profile == null) return Optional.empty();
            var components = profile.path("components");
            if (!components.isArray()) throw new ServiceDependencyUnavailableException(UNAVAILABLE);
            for (JsonNode component : components) summary.add(component);
            if (!profile.path("page").path("hasNext").asBoolean(false)) break;
        }
        String gpuName = gpuDisplayName(authorization, summary.gpuId, summary.gpuName, summary.gpuBrand);
        return Optional.of(new HardwareSnapshot(summary.cpuId, summary.cpuName, summary.gpuId, gpuName, summary.ramCapacity()));
    }

    private static final class SnapshotComponents {
        private String cpuName;
        private String gpuName;
        private String gpuBrand;
        private UUID cpuId;
        private UUID gpuId;
        private long ramGb;

        private void add(JsonNode component) {
            String category = component.path("category").asString("");
            if ("RAM".equals(category)) {
                ramGb += ramOf(component);
                return;
            }
            String model = trimToNull(component.path("modelName").asString(""));
            if (model == null) return;
            String brand = trimToNull(component.path("brandName").asString(""));
            if ("CPU".equals(category) && cpuName == null) {
                cpuName = displayName(brand, model);
                cpuId = readUuid(component.path("productId"));
            } else if ("GPU".equals(category) && gpuName == null) {
                gpuName = model;
                gpuBrand = brand;
                gpuId = readUuid(component.path("productId"));
            }
        }

        private static long ramOf(JsonNode component) {
            var capacity = component.path("specifications").path("capacityGb");
            if (!capacity.isIntegralNumber() || capacity.asLong() <= 0) return 0;
            var quantity = component.path("quantity");
            long count = quantity.isIntegralNumber() && quantity.asLong() > 0 ? quantity.asLong() : 1;
            return capacity.asLong() * count;
        }

        private static UUID readUuid(JsonNode node) {
            if (node == null || !node.isString()) return null;
            try {
                return UUID.fromString(node.asString());
            } catch (IllegalArgumentException _) {
                return null;
            }
        }

        private Integer ramCapacity() {
            return ramGb > 0 && ramGb <= MAX_RAM_GB ? (int) ramGb : null;
        }
    }

    /**
     * Katalogda GPU modeli çoğunlukla üretici parça kodudur (ör. VCG507012TFXPB1); okunur ad ürünün "chipset"
     * alanındadır (GeForce RTX 5070). Okunabilirse "Marka Chipset" kullanılır, katalog okunamazsa marka + model'e düşülür.
     */
    private String gpuDisplayName(String authorization, UUID gpuId, String model, String brand) {
        String chipset = gpuId == null ? null : catalogChipset(authorization, gpuId);
        String name = chipset != null ? chipset : model;
        return displayName(brand == null ? "" : brand, name == null ? "" : name);
    }

    private String catalogChipset(String authorization, UUID productId) {
        try {
            var reply = client.get(properties.hardwareCatalogProductUri(productId), authorization);
            if (reply.status() != 200) return null;
            var text = mapper.readTree(reply.body()).path("source").path("typedSpecifications").path("chipset").path("text");
            return text.isString() ? trimToNull(text.asString()) : null;
        } catch (RestClientException | JacksonException | IllegalArgumentException | java.io.UncheckedIOException _) {
            return null;
        }
    }

    /** Marka varsa ve model adı markayla başlamıyorsa "Marka Model" yapar; yalnız parça kodu olan modeller okunur kalır. */
    private static String displayName(String brand, String model) {
        var cleanModel = trimToNull(model);
        var cleanBrand = trimToNull(brand);
        if (cleanModel == null || cleanBrand == null) return cleanModel;
        if (cleanModel.regionMatches(true, 0, cleanBrand, 0, cleanBrand.length())) return cleanModel;
        return trimToNull(cleanBrand + " " + cleanModel);
    }

    private static String trimToNull(String value) {
        var trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
    }

    private JsonNode findProfile(String authorization, UUID profileId) {
        return findProfile(authorization, profileId, 0, 1);
    }

    /**
     * Çağıranın kendi Bearer'ıyla Hardware HW-17 batch ucunu çağırır: yetkiyi Hardware verir, bu servis başka bir
     * kullanıcının profilini hiçbir yoldan okuyamaz. 404 "yok ya da başkasının" demektir (null); diğer her belirsizlik
     * (zaman aşımı, 5xx, bozuk gövde) kapalı başarısızlıktır: kayıt yazmak yerine 503 verilir.
     */
    private JsonNode findProfile(String authorization, UUID profileId, int page, int size) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)
                || authorization.length() <= BEARER_PREFIX.length()) {
            throw new ServiceDependencyUnavailableException(UNAVAILABLE);
        }
        var body = Map.of("profiles", List.of(Map.of("profileId", profileId, "page", page, "size", size)));
        try {
            var reply = client.post(properties.hardwareProfilesBatchUri(), body, authorization);
            if (reply.status() == 404) return null;
            if (reply.status() != 200) throw new ServiceDependencyUnavailableException(UNAVAILABLE);
            return readProfile(mapper.readTree(reply.body()), profileId);
        } catch (RestClientException | JacksonException | IllegalArgumentException _) {
            throw new ServiceDependencyUnavailableException(UNAVAILABLE);
        }
    }

    private static JsonNode readProfile(JsonNode root, UUID profileId) {
        JsonNode profiles = root == null ? null : root.get("profiles");
        if (profiles == null || !profiles.isArray() || profiles.size() != 1) {
            throw new ServiceDependencyUnavailableException(UNAVAILABLE);
        }
        JsonNode id = profiles.get(0).get("profileId");
        if (id == null || !id.isString() || !profileId.equals(UUID.fromString(id.asString()))) {
            throw new ServiceDependencyUnavailableException(UNAVAILABLE);
        }
        return profiles.get(0);
    }
}
