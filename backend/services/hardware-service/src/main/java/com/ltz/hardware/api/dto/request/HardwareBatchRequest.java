package com.ltz.hardware.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Birden çok profil için sayfa penceresi isteği (en çok {@value #MAX_PROFILES} profil, sayfa boyutu en çok
 * {@value PagingLimits#MAX_PAGE_SIZE}); toplam satır sınırı serviste denetlenir.
 */
public record HardwareBatchRequest(@NotNull @Size(min = 1, max = HardwareBatchRequest.MAX_PROFILES)
        List<@NotNull @Valid ProfilePage> profiles) {
    /** Tek istekte okunabilecek en çok profil sayısı. */
    public static final int MAX_PROFILES = 20;

    /** Tek bir profil için istenen sayfa penceresi; sayfa numarası sıfırdan başlar. */
    public record ProfilePage(@NotNull UUID profileId,
            @NotNull @Min(0) @Max(PagingLimits.MAX_PAGE) Integer page,
            @NotNull @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) Integer size) { }
}
