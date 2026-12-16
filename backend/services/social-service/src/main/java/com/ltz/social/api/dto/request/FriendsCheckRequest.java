package com.ltz.social.api.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Toplu arkadaşlık sorgusu: bir kullanıcı ve en fazla 100 diğer kullanıcı. */
public record FriendsCheckRequest(@NotNull UUID userId,
                                  @NotEmpty @Size(max = 100) List<@NotNull UUID> otherUserIds) {
}
