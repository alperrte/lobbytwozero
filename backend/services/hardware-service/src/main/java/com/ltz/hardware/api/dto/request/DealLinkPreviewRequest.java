package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Önizlemesi istenen mağaza bağlantısı; yalnız izin listesindeki adresler sunucuda okunur. */
public record DealLinkPreviewRequest(@NotBlank @Size(max = 2048) String url) { }
