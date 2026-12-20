package com.ltz.content.api.dto.request;

import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.enums.ManagedScope;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Yönetim listesi sorgusu. {@code scope} varsayılanı {@code OWN}; {@code OFFICIAL} yalnız {@code ADMIN} içindir ve bütün
 * resmî duyuruları listeler. {@code limit} varsayılanı 20, üst sınırı 50'dir. {@code GET /me/contents} sorgusudur; yazar
 * filtresi istekte yoktur, her zaman token'dan gelir.
 */
public record ManagedContentRequest(
		ManagedScope scope,
		ContentStatus status,
		ContentType type,
		@Pattern(regexp = "tr|en", message = "must be one of: tr, en") String locale,
		@Min(1) @Max(50) Integer limit,
		@Size(max = 200) String cursor) {
}
