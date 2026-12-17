package com.ltz.notification.api.dto.response;

/** Okunmamış bildirim sayısı; 100'de kesilir (istemci "99+" gösterir). */
public record UnreadCountResponse(int unreadCount) {
}
