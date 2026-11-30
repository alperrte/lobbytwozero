package com.ltz.performance.api.dto.request;

import jakarta.validation.constraints.NotNull;

/** Yeniden yayın için açık onay. */
public record ExperienceConsentRequest(@NotNull Boolean consent) { }
