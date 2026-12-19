package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;

/** Kendi yorum listesinde yorumun ait olduğu ürünün kısa özeti; markasız ürünlerde brandName null olur. */
public record ReviewProductSummary(String productName, String brandName, ComponentCategory category) { }
