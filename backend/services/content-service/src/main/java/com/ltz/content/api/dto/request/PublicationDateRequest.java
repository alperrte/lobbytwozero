package com.ltz.content.api.dto.request;

import java.time.LocalDate;

import jakarta.validation.constraints.PastOrPresent;

/** Haber kaynağının isteğe bağlı tek yayın tarihi. */
public record PublicationDateRequest(@PastOrPresent LocalDate date) {
}
