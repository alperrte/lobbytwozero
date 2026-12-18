package com.ltz.library.api.dto.response;

import java.util.UUID;

/** Tek oyunun çağıran kullanıcıya ait kişisel durumu. Kayıt yoksa üç alan da {@code false} döner (404 değildir). */
public record LibraryGameStateResponse(UUID gameId, boolean inCollection, boolean favorite, boolean completed) { }
