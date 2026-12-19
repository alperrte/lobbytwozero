package com.ltz.hardware.api.dto.response;

import java.util.Arrays;
import java.util.Objects;

/** Yeniden kodlanmış görsel baytları; yalnız GET görsel ucunun gövdesidir. */
public record DealImageContent(byte[] content, String mimeType) {
    /** Dizi içeriği değere göre karşılaştırılır; kayıtların varsayılan karşılaştırması diziyi referansa göre bakar. */
    @Override
    public boolean equals(Object other) {
        return other instanceof DealImageContent(byte[] otherContent, String otherType)
                && Arrays.equals(content, otherContent) && Objects.equals(mimeType, otherType);
    }

    /** {@link #equals(Object)} ile tutarlı olacak şekilde dizi içeriğinden hesaplanır. */
    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(content) + Objects.hashCode(mimeType);
    }

    /** Görsel baytları loga düşmesin diye yalnız bayt sayısı yazılır. */
    @Override
    public String toString() {
        return "DealImageContent[content=" + (content == null ? 0 : content.length) + " bytes, mimeType=" + mimeType + "]";
    }
}
