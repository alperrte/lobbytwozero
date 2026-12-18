package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Sayfalı kök yorum listesi; her kök yorumun yanıtları kendi içinde gelir. */
public record DealCommentPageResponse(List<DealCommentResponse> items, int page, int size,
        long totalElements, int totalPages) { }
