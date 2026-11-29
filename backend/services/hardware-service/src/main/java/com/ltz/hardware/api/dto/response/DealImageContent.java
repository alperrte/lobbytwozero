package com.ltz.hardware.api.dto.response;

/** Yeniden kodlanmış görsel baytları; yalnız GET görsel ucunun gövdesidir. */
public record DealImageContent(byte[] content, String mimeType) { }
