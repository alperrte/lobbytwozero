package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DealLinkPreviewRequest(@NotBlank @Size(max = 2048) String url) { }
