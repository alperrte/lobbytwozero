package com.ltz.hardware.api.dto.response;

/** Bir kategorideki kayıt sayısı ({@code entries}) ve adet toplamı ({@code units}). */
public record ComponentCountResponse(long entries, long units) { }
