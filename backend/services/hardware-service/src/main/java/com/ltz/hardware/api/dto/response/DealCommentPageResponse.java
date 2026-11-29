package com.ltz.hardware.api.dto.response;

import java.util.List;

public record DealCommentPageResponse(List<DealCommentResponse> items, int page, int size,
        long totalElements, int totalPages) { }
