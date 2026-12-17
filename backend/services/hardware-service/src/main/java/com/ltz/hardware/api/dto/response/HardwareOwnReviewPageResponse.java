package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Kullanıcının kendi yorumları sayfası; her yorumda ürün özeti bulunur. */
public record HardwareOwnReviewPageResponse(List<HardwareReviewResponse> items, int page, int size,
        long totalElements, int totalPages) { }
