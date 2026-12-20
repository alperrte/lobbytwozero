package com.ltz.content.api.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

/**
 * {@code PUT /contents/{id}/campaign} gövdesi (yalnız ADMIN): bitiş zorunlu ve gelecekte; başlangıç isteğe bağlı ve bitişten
 * önce olmalıdır. Gelecekte/önce kuralı saate bağlı olduğu için bean doğrulamasında değil {@code ContentCampaignService}'tedir.
 */
public record CampaignRequest(Instant startsAt, @NotNull Instant endsAt) {
}
