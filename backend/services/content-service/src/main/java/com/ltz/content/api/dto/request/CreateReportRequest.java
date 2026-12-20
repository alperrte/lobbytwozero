package com.ltz.content.api.dto.request;

import com.ltz.content.domain.entity.ContentTranslation;
import com.ltz.content.domain.enums.ReportReason;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Haber ya da haber yorumu raporu: gerekçe zorunlu, açıklama isteğe bağlı (en çok 500 karakter, satır sonu ve sekme dışında
 * kontrol karakteri yok; boşluk metin "yok" sayılır).
 */
public record CreateReportRequest(
		@NotNull ReportReason reason,
		@Size(max = 500)
		@Pattern(regexp = ContentTranslation.TEXT_ALLOWED_CHARACTERS, message = "must not contain control characters")
		String detail) {
}
