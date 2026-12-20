package com.ltz.content.api.dto.response;

import java.time.LocalDate;

/** İçeriğin kaynağı (CONT-16): kaynak adı, (varsa) https bağlantısı ve (varsa) kaynak tarihi; bağlantı yoksa {@code url} null. */
public record ContentSourceResponse(String title, String url, LocalDate date) {
}
