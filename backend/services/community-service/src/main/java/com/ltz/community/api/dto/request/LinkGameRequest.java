package com.ltz.community.api.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Gönderiyi bir oyuna bağlama isteği; oyun, game-service kataloğunda yayında olmalıdır (aksi halde 422). */
public record LinkGameRequest(@NotNull UUID gameId) {
}
