package com.ltz.messaging.application.service;

import java.util.UUID;

/** Canlı akışın {@code conversation} olayı: yalnız kimlik; istemci güncel bilgiyi yetkili uçtan okur. */
public record ConversationEventView(UUID conversationId) {
}
