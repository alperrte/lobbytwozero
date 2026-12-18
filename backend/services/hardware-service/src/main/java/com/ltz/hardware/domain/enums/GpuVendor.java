package com.ltz.hardware.domain.enums;

import java.util.List;
import java.util.Locale;

/**
 * Ekran kartı çip üreticisi. Kayıtlı yonga adının başından türetilir: kart markası (ASUS, MSI) ile
 * çip üreticisi farklı kavramlardır ve veri setinde ayrı bir çip üreticisi alanı yoktur.
 * "gt " ve "rx " önekindeki sondaki boşluk kelime sınırıdır: "gtx", "rx7" gibi başka
 * adların yanlışlıkla eşleşmesini önler.
 */
public enum GpuVendor {
    NVIDIA("geforce", "nvidia", "quadro", "titan", "tesla", "nvs", "rtx", "gtx", "gt "),
    AMD("radeon", "amd", "firepro", "rx "),
    INTEL("arc", "intel", "iris", "uhd");

    private final List<String> prefixes;

    GpuVendor(String... prefixes) { this.prefixes = List.of(prefixes); }

    /** Küçük harfli yonga adı önekleri. */
    public List<String> prefixes() { return prefixes; }

    /** Verilen üreticilerin önek listelerini tekrarsız birleştirir (süzgeç sorgusu için). */
    public static List<String> prefixes(List<GpuVendor> vendors) {
        return vendors.stream().flatMap(vendor -> vendor.prefixes.stream()).distinct().toList();
    }

    /**
     * Yonga adının üreticisi; tanınmıyorsa {@code null}. Önekler sırayla denenir ve ilk eşleşen
     * kazanır; bu yüzden enum sırası sonucu etkiler.
     */
    public static GpuVendor of(String chipset) {
        String name = chipset == null ? "" : chipset.strip().toLowerCase(Locale.ROOT);
        for (GpuVendor vendor : values()) {
            if (vendor.prefixes.stream().anyMatch(name::startsWith)) return vendor;
        }
        return null;
    }
}
