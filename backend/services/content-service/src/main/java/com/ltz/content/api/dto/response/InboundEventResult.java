package com.ltz.content.api.dto.response;

import java.util.UUID;

import com.ltz.content.domain.enums.InboundEventOutcome;

/**
 * {@code POST /internal/events} yanıtı: hangi olayın ({@code eventId}) nasıl sonuçlandığı. Değerlerin anlamı için bkz.
 * {@link InboundEventOutcome}; üçü de başarı yanıtıdır.
 */
public record InboundEventResult(UUID eventId, InboundEventOutcome outcome) {
}
