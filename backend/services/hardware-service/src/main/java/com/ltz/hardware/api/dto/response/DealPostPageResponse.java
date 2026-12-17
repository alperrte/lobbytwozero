package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Kampanya gönderisi sayfası. */
public record DealPostPageResponse(List<DealPostResponse> items, int page, int size,
        long totalElements, int totalPages) { }
