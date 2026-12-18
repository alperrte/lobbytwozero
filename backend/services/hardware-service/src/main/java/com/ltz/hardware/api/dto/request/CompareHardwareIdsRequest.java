package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** İki profilin ya da iki katalog ürününün kimliğini taşır; yetki/aktiflik kontrolü serviste yapılır. */
public record CompareHardwareIdsRequest(@NotNull UUID leftId, @NotNull UUID rightId) { }
