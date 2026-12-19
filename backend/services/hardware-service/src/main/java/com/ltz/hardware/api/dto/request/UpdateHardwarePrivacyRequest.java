package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.HardwarePrivacyField;
import com.ltz.hardware.domain.enums.HardwareVisibility;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Profil gizliliği: genel görünürlük ile alan (en çok {@value #MAX_FIELDS}) ve kategori (en çok
 * {@value #MAX_CATEGORIES}) bazlı görünürlük; profil sürümü gerekir. Harita sınırları enum değer sayılarıdır
 * ({@code HardwarePrivacyField}, {@code ComponentCategory}); anotasyon sabit gerektirdiği için sayı elle
 * tutulur ve enum'a değer eklenirse güncellenmelidir.
 */
public record UpdateHardwarePrivacyRequest(
        @NotNull @PositiveOrZero Long profileVersion,
        @NotNull HardwareVisibility visibility,
        @NotNull @Size(max = UpdateHardwarePrivacyRequest.MAX_FIELDS) Map<@NotNull HardwarePrivacyField, @NotNull HardwareVisibility> fields,
        @NotNull @Size(max = UpdateHardwarePrivacyRequest.MAX_CATEGORIES) Map<@NotNull ComponentCategory, @NotNull HardwareVisibility> categories) {
    /** {@code HardwarePrivacyField} değer sayısı. */
    public static final int MAX_FIELDS = 6;
    /** {@code ComponentCategory} değer sayısı. */
    public static final int MAX_CATEGORIES = 12;
}
