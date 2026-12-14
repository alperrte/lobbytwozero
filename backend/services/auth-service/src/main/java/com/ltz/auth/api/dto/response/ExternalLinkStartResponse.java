package com.ltz.auth.api.dto.response;

/** Bağlama başlatma yanıtı: tarayıcının yönlendirileceği Google ya da Steam adresi (state HttpOnly çerezdedir). */
public record ExternalLinkStartResponse(String redirectUrl) {
}
