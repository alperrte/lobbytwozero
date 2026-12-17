package com.ltz.messaging.application.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Sabit mesajlar (en son sabitlenen önce) ve her birini kimin, ne zaman sabitlediği. */
public record PinnedMessagesView(List<MessageView> items, List<Mark> marks) {

    public record Mark(UUID messageId, UUID pinnedBy, Instant pinnedAt) {
    }
}
