package com.ltz.notification.api.dto.response;

import java.util.List;

/** Keyset sayfası: {@code nextCursor} null ise son sayfadır. */
public record NotificationPageResponse(List<NotificationResponse> items, String nextCursor) {
}
