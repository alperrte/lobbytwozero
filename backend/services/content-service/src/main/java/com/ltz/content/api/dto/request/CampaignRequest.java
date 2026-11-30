package com.ltz.content.api.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

/** Kampanya geçerliliği: bitiş zorunlu ve gelecekte; başlangıç isteğe bağlı ve bitişten önce olmalıdır. */
public record CampaignRequest(Instant startsAt, @NotNull Instant endsAt) {
}
