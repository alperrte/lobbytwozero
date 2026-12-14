package com.ltz.messaging.api.dto.response;

/** Tüm sohbetlerdeki okunmamış mesaj toplamı; {@code 100} "100 ya da daha fazla" demektir. */
public record UnreadCountResponse(long unreadCount) {
}
