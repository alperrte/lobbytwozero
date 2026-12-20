package com.ltz.content.api.dto.request;

import java.time.LocalDate;

import jakarta.validation.constraints.PastOrPresent;

/**
 * {@code PUT /contents/{id}/publication-date} gövdesi: haber kaynağının isteğe bağlı tek yayın tarihi. Gelecek tarih
 * reddedilir; {@code null} tarihi temizler.
 */
public record PublicationDateRequest(@PastOrPresent LocalDate date) {
}
