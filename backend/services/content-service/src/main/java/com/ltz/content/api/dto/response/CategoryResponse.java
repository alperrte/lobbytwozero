package com.ltz.content.api.dto.response;

import com.ltz.content.domain.enums.CategoryKind;

/** {@code GET /categories} öğesi: sabit kategori kodu, türü ve iki dildeki adı. */
public record CategoryResponse(String code, CategoryKind kind, String nameTr, String nameEn) {
}
