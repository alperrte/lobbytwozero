package com.ltz.messaging.application.service;

import java.util.UUID;

/** Canlı akışın {@code typing} olayı: kim, hangi sohbette yazıyor. Yazılan metin taşınmaz, hiçbir yere kaydedilmez. */
public record TypingEventView(UUID conversationId, UUID userId) {
}
