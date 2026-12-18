package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.enums.HardwareReviewModerationAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Moderasyon kararı: yorum sürümü, aksiyon (HIDE/RESTORE) ve denetim gerekçesi. */
public record ModerateHardwareReviewRequest(@NotNull @PositiveOrZero Long reviewVersion,
        @NotNull HardwareReviewModerationAction action, @NotBlank @Size(max = RequestText.AUDIT_REASON_MAX_LENGTH) String reason) { }
