package com.ltz.performance.api.dto.response;

/** Yayın öncesi önizleme: yayımlanırsa görünecek donanım özeti. */
public record ExperiencePreviewResponse(HardwareSummaryResponse hardware, boolean publishable) { }
