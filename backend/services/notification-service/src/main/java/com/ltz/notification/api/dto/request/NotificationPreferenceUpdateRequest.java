package com.ltz.notification.api.dto.request;

import jakarta.validation.constraints.NotNull;

/** Bir bildirim türünü uygulama içi kanalda açar/kapatır. */
public record NotificationPreferenceUpdateRequest(@NotNull Boolean enabled) {
}
