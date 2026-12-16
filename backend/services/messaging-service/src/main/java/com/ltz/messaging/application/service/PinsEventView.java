package com.ltz.messaging.application.service;

import java.util.UUID;

/** {@code pins} akış olayının yükü: istemci bu sohbetin sabit mesajlarını yeniden çeker. */
public record PinsEventView(UUID conversationId) {
}
