package com.ltz.hardware.api.dto.response;

import java.util.List;

/** Katalog (ürün, marka, kampanya) listeleri için ortak sayfa zarfı. */
public record HardwareCatalogPageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) { }
