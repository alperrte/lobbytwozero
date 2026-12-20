package com.ltz.content.api.dto.request;

import java.time.LocalDate;

import com.ltz.content.domain.entity.ContentSource;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * Bir kaynak: ad veya HTTPS bağlantısından en az biri doludur. Tarih alanı eski istemciler için korunur;
 * yeni arayüz haber başına tek yayın tarihi kullanır.
 */
public record SourceRequest(
		@Size(max = ContentSource.TITLE_MAX_LENGTH)
		@Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters")
		String title,
		@Size(max = ContentSource.URL_MAX_LENGTH)
		@Pattern(regexp = "(https://\\S+)?", message = "must be empty or an https:// link without spaces")
		String url,
		@PastOrPresent LocalDate date) {
}
