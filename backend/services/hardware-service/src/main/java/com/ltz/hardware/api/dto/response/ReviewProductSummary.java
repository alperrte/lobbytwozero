package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.Locale;

/** Kendi yorum listesinde yorumun ait olduğu ürünün kısa özeti; markasız ürünlerde brandName null olur. */
public record ReviewProductSummary(String productName, String brandName, ComponentCategory category) {

    /**
     * Ürün sayfasındaki başlıkla aynı görünen ad: model marka adıyla başlamıyorsa başına marka eklenir, markasız
     * üründe yalnız model döner. Bildirim metni bu adı kullanır.
     */
    public String displayName() {
        if (brandName == null
                || productName.toLowerCase(Locale.ROOT).startsWith(brandName.toLowerCase(Locale.ROOT))) {
            return productName;
        }
        return brandName + " " + productName;
    }
}
