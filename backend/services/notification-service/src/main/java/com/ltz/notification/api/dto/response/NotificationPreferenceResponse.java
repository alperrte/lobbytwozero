package com.ltz.notification.api.dto.response;

/** Bir bildirim türünün uygulama içi kanaldaki durumu. */
public record NotificationPreferenceResponse(String type, boolean enabled) {
}
