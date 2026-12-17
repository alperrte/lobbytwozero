package com.ltz.hardware.api.dto.response;

/** Bileşen değişikliği sonucu; istemci sonraki istek için yeni profil sürümünü buradan alır. */
public record ComponentMutationResponse(long profileVersion, HardwareComponentResponse component) { }
