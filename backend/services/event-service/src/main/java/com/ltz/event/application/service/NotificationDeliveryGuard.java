package com.ltz.event.application.service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore;
import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore.EventState;

/**
 * Teslim anında olayın hâlâ geçerli olup olmadığına karar verir. Hatırlatma (NOT-EVT-01) yalnız etkinlik iptal
 * edilmemiş, başlamamış ve başlangıcı hatırlatmanın planlandığı zamanla AYNI ise gönderilir; alıcılar o anda hâlâ
 * geçerli katılımcı olanlarla sınırlanır. Böylece Notification kapalıyken bekleyen eski hatırlatmalar, etkinlik iptal
 * edilince ya da yeniden planlanınca gönderilmez. İptal ve güncelleme bildirimleri gerçekleşmiş olayları anlattığından
 * olduğu gibi teslim edilir.
 */
@Component
public class NotificationDeliveryGuard {

	private final EventNotificationStore store;

	public NotificationDeliveryGuard(EventNotificationStore store) {
		this.store = store;
	}

	/** Teslim edilecek yük; olay artık geçersizse boş (olay düşürülür). */
	public Optional<Map<String, Object>> prepare(String eventType, Map<String, Object> payload, Instant now) {
		if (!EventNotifications.REMINDER_DUE.equals(eventType)) {
			return Optional.of(payload);
		}
		UUID eventId = parseUuid(payload.get("eventId"));
		Instant plannedStart = parseInstant(payload.get("startsAt"));
		if (eventId == null || plannedStart == null || !(payload.get("recipientIds") instanceof List<?> recipients)) {
			return Optional.empty();
		}
		Optional<EventState> state = store.eventState(eventId);
		if (state.isEmpty() || !stillUpcoming(state.get(), plannedStart, now)) {
			return Optional.empty();
		}
		List<UUID> stillActive = store.stillActive(eventId,
				recipients.stream().map(NotificationDeliveryGuard::parseUuid).filter(Objects::nonNull).toList());
		if (stillActive.isEmpty()) {
			return Optional.empty();
		}
		Map<String, Object> filtered = new LinkedHashMap<>(payload);
		filtered.put("recipientIds", stillActive.stream().map(UUID::toString).toList());
		return Optional.of(filtered);
	}

	/** Ertelenen hatırlatmayı yalnız aynı başlangıç zamanı hâlâ gelecekteyse ve etkinlik açıksa geçirir. */
	private static boolean stillUpcoming(EventState state, Instant plannedStart, Instant now) {
		boolean open = "PLANNED".equals(state.status()) || "ACTIVE".equals(state.status());
		Instant currentStart = state.startsAt().truncatedTo(ChronoUnit.MICROS);
		return open && currentStart.equals(plannedStart.truncatedTo(ChronoUnit.MICROS)) && currentStart.isAfter(now);
	}

	/** Bozuk kimliği boş değere çevirerek alıcıların süzülmesini sağlar. */
	private static UUID parseUuid(Object value) {
		if (!(value instanceof String text)) {
			return null;
		}
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException _) {
			return null;
		}
	}

	/** Yükteki başlangıç anı çözülemiyorsa hatırlatmanın elenmesi için boş değer döner. */
	private static Instant parseInstant(Object value) {
		if (!(value instanceof String text)) {
			return null;
		}
		try {
			return Instant.parse(text);
		} catch (DateTimeParseException _) {
			return null;
		}
	}
}
