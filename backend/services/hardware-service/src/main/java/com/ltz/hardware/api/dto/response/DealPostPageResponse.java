package com.ltz.hardware.api.dto.response;

import java.util.List;

public record DealPostPageResponse(List<DealPostResponse> items, int page, int size,
        long totalElements, int totalPages) { }
