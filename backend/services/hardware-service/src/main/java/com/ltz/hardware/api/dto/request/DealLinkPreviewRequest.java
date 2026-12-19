package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.DealUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Önizlemesi istenen mağaza bağlantısı; yalnız izin listesindeki adresler sunucuda okunur. */
public record DealLinkPreviewRequest(@NotBlank @Size(max = DealUrl.MAX_LENGTH) String url) { }
