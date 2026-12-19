package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.IcecatCatalogPort.Entry;
import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareCatalogContent;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Asset;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Feature;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Group;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareReviewText;
import com.ltz.hardware.domain.entity.HardwareSpecifications;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Icecat live API yanıtını {@code HardwareCatalogContent}'e çevirir. Yalnız İngilizce özellik
 * adları eşlenir, birimler açık kalır, bilinmeyen değerler null olur. Kimlik/kategori uyuşmazlığı
 * veya demo hesap içeriği reddedilir. Görseller yalnız herkese açık ve izinli türlerden, en çok 4
 * adet alınır. Icecat iptal edildiğinden (2026-11-07) şu an main koddan çağrılmaz.
 */
@Component
public class IcecatProductParser {
    private static final Pattern GTIN = Pattern.compile("\\d{8,14}");
    private static final String VALUE = "Value";
    /** Bir ürün için saklanan en çok GTIN sayısı. */
    private static final int MAX_GTINS = 30;
    /** Bir ürün için alınan en çok özellik grubu ve grup başına özellik sayısı; yanıtı sınırlar. */
    private static final int MAX_GROUPS = 40;
    private static final int MAX_FEATURES = 100;
    /** Özellik grubu ve özellik adları; ürün modeliyle aynı 160 karakter üst sınırını paylaşır. */
    private static final int FEATURE_TEXT_MAX_LENGTH = HardwareProduct.MODEL_MAX_LENGTH;
    /** Bir ürün için alınan en çok görsel sayısı. */
    private static final int MAX_ASSETS = 4;
    /** Icecat özellik/görsel kimliği, ham değer, birim ve görsel adresi için uzunluk sınırları. */
    private static final int MAX_ID_LENGTH = 64;
    private static final int MAX_RAW_VALUE_LENGTH = 500;
    private static final int MAX_UNIT_LENGTH = 32;
    private static final int MAX_URL_LENGTH = 2048;
    /** Görsel kaynağı: yalnız bu türler kullanılır, her biri herkese açık (IsPrivate=0) olmalıdır. */
    private static final List<String> ALLOWED_ASSET_TYPES = List.of("ProductImage", "PackshotFront-Center",
            "ProductDetailImage", "ProductPackagingImage");

    /**
     * Zarfı doğrular (OK, demo olmayan, beklenen kimlik ve kategori) ve katalog içeriğine çevirir.
     * Standart özellikler {@code IcecatSpecificationMapping} ile tipli alanlara düşer; ham veri
     * parmak izi içerik değişimini saptamak içindir.
     */
    public HardwareCatalogContent parse(JsonNode envelope, Entry entry, Map<String, ComponentCategory> taxonomy) {
        if (!"OK".equals(envelope.path("msg").asString())
                || envelope.path("data").path("DemoAccount").asBoolean(false)) {
            throw new IllegalArgumentException("ICECAT_NOT_AUTHORIZED_CONTENT");
        }
        var data = envelope.path("data");
        var general = data.path("GeneralInfo");
        String id = general.path("IcecatId").asString();
        var category = taxonomy.get(general.path("Category").path("CategoryID").asString());
        if (!entry.id().equals(id) || category != entry.category()) {
            throw new IllegalArgumentException("ICECAT_IDENTITY_MISMATCH");
        }
        String model = text(general.path("Title"), HardwareProduct.MODEL_MAX_LENGTH);
        String brand = text(general.path("Brand"), HardwareBrand.NAME_MAX_LENGTH);
        String mpn = optional(general.path("BrandPartCode"), HardwareProduct.MODEL_MAX_LENGTH);
        var gtins = new ArrayList<String>();
        for (var value : general.path("GTIN")) {
            if (!GTIN.matcher(value.asString()).matches()) continue;
            if (gtins.size() < MAX_GTINS) gtins.add(value.asString());
        }
        var specs = new LinkedHashMap<String, Value>();
        var groups = groups(data.path("FeaturesGroups"), specs, category);
        var standard = new HardwareSpecifications(new HardwareSpecifications.Values(
                integer(specs, "capacityGb"), integer(specs, "baseClockMhz"), integer(specs, "coreCount"),
                integer(specs, "powerWatts"), string(specs, "memoryType"), string(specs, "socket"),
                string(specs, "interfaceType"), string(specs, "formFactor")));
        return new HardwareCatalogContent(id, category, model, brand, mpn, List.copyOf(gtins), "EN",
                entry.updatedAt(), standard, Map.copyOf(specs), groups, assets(data.path("Gallery"), model),
                HardwareReviewText.hash(data.toString()));
    }

    private List<Group> groups(JsonNode input, Map<String, Value> output, ComponentCategory category) {
        var groups = new ArrayList<Group>();
        var iterator = input.iterator();
        while (iterator.hasNext() && groups.size() < MAX_GROUPS) {
            var group = iterator.next();
            var features = features(group.path("Features"), output, category);
            if (!features.isEmpty()) {
                groups.add(new Group(text(group.path("FeatureGroup").path("Name").path(VALUE), FEATURE_TEXT_MAX_LENGTH),
                        List.copyOf(features)));
            }
        }
        return List.copyOf(groups);
    }

    private List<Feature> features(JsonNode input, Map<String, Value> output, ComponentCategory category) {
        var features = new ArrayList<Feature>();
        var iterator = input.iterator();
        while (iterator.hasNext() && features.size() < MAX_FEATURES) {
            Feature feature = feature(iterator.next());
            if (feature != null) {
                features.add(feature);
                IcecatSpecificationMapping.map(output, category, feature.name(), feature.value(), feature.unit(),
                        feature.id());
            }
        }
        return features;
    }

    private Feature feature(JsonNode input) {
        var definition = input.path("Feature");
        String id = optional(definition.path("ID"), MAX_ID_LENGTH);
        String name = optional(definition.path("Name").path(VALUE), FEATURE_TEXT_MAX_LENGTH);
        String value = optional(input.path("RawValue"), MAX_RAW_VALUE_LENGTH);
        if (value == null) value = optional(input.path(VALUE), MAX_RAW_VALUE_LENGTH);
        if (name == null || value == null || id == null) return null;
        String unit = optional(definition.path("Measure").path("Sign"), MAX_UNIT_LENGTH);
        if (unit == null) unit = optional(definition.path("Sign"), MAX_UNIT_LENGTH);
        return new Feature(id, name, value, unit);
    }

    private List<Asset> assets(JsonNode gallery, String model) {
        var result = new ArrayList<Asset>();
        var iterator = gallery.iterator();
        while (iterator.hasNext() && result.size() < MAX_ASSETS) {
            var asset = asset(iterator.next(), model);
            if (asset != null) result.add(asset);
        }
        return List.copyOf(result);
    }

    /**
     * Yalnız herkese açık (IsPrivate=0) ve izinli türdeki 500x500 görseli alır; adres resmi Icecat
     * ana makinesi olmalıdır.
     */
    private Asset asset(JsonNode image, String model) {
        String type = image.path("Type").asString();
        if (!"0".equals(image.path("IsPrivate").asString())
                || !ALLOWED_ASSET_TYPES.contains(type)) {
            return null;
        }
        String url = optional(image.path("Pic500x500"), MAX_URL_LENGTH);
        String id = optional(image.path("ID"), MAX_ID_LENGTH);
        if (url == null || id == null) return null;
        var uri = URI.create(url);
        IcecatHttpClient.requireOfficial(uri);
        return new Asset(id, uri, model, "Y".equals(image.path("IsMain").asString()));
    }

    /**
     * HTML etiketlerini temizler ve uzunluğu sınırlar; boş veya değer olmayan düğüm için null
     * döner.
     */
    static String optional(JsonNode value, int limit) {
        if (!value.isValueNode() || value.isNull()) return null;
        String raw = value.asString().replaceAll("<[^>]*>", "").strip();
        return raw.isBlank() ? null : CatalogText.clean(raw, limit);
    }

    /** {@link #optional} gibidir, ancak alan zorunludur; boşsa içe aktarma reddedilir. */
    static String text(JsonNode value, int limit) {
        String result = optional(value, limit);
        if (result == null) throw new IllegalArgumentException("ICECAT_REQUIRED_FIELD");
        return result;
    }

    /** Tipli sayısal alan; tam sayıya sığmıyorsa veya yoksa null (bilinmeyen değer uydurulmaz). */
    private static Integer integer(Map<String, Value> values, String name) {
        var value = values.get(name);
        if (value == null || value.number() == null) return null;
        try { return value.number().intValueExact(); }
        catch (ArithmeticException _) { return null; }
    }

    /** Tipli metin alanı; boş veya {@link HardwareSpecifications#TEXT_MAX_LENGTH} karakterden uzunsa null. */
    private static String string(Map<String, Value> values, String name) {
        var value = values.get(name);
        return value == null || value.text() == null || value.text().length() > HardwareSpecifications.TEXT_MAX_LENGTH ? null : value.text();
    }
}
