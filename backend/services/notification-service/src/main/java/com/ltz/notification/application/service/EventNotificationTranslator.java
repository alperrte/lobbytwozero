package com.ltz.notification.application.service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.ltz.notification.application.port.InboundEvent;
import com.ltz.notification.application.port.InboundEventTranslator;
import com.ltz.notification.application.port.NotificationDraft;
import com.ltz.notification.domain.enums.NotificationTargetType;
import com.ltz.notification.domain.enums.NotificationType;
import com.ltz.notification.domain.exception.InvalidInboundEventException;

/**
 * event-service olaylarını (docs/architecture.md §6.3) bildirime çevirir: {@code EventReminderDue} (NOT-EVT-01),
 * {@code EventCancelled} (NOT-EVT-02) ve {@code EventUpdated} (NOT-EVT-03), hepsi sürüm 1. Alıcıları Event belirler;
 * bu çevirici yükü sıkı doğrular, işlemi yapan kullanıcıyı ({@code actorId}) alıcılardan ayrıca çıkarır ve başlamış
 * etkinliğin hatırlatmasını üretmez. Hatırlatmadaki kalan süre teslim anına göre hesaplanır; böylece geç teslim edilen
 * hatırlatma gerçek kalan süreyi gösterir.
 */
@Component
public class EventNotificationTranslator implements InboundEventTranslator {

	static final String PRODUCER = "event-service";
	static final String REMINDER_DUE = "EventReminderDue";
	static final String CANCELLED = "EventCancelled";
	static final String UPDATED = "EventUpdated";
	static final int SUPPORTED_VERSION = 1;

	static final int MAX_TITLE_LENGTH = 120;
	static final long REMINDER_WINDOW_MINUTES = 180;
	private static final String EVENT_TITLE = "eventTitle";
	private static final String STARTS_AT = "startsAt";
	private static final String ENDS_AT = "endsAt";

	static final Set<String> UPDATABLE_FIELDS = Set.of("title", "description", STARTS_AT, ENDS_AT, "game",
			"platforms", "capacity");

	private final int maxRecipients;

	public EventNotificationTranslator(@Value("${ltz.notification.ingest.max-recipients:500}") int maxRecipients) {
		this.maxRecipients = maxRecipients;
	}

	@Override
	public String producer() {
		return PRODUCER;
	}

	@Override
	public Set<String> eventTypes() {
		return Set.of(REMINDER_DUE, CANCELLED, UPDATED);
	}

	@Override
	public boolean supportsVersion(String eventType, int eventVersion) {
		return eventVersion == SUPPORTED_VERSION;
	}

	@Override
	public List<NotificationDraft> translate(InboundEvent event, Instant now) {
		Map<String, Object> payload = event.payload();
		UUID eventId = uuid(payload.get("eventId"), "eventId");
		if (!eventId.equals(event.aggregateId())) {
			throw new InvalidInboundEventException("The payload eventId does not match the aggregateId.");
		}
		String title = title(payload.get("title"));
		Set<UUID> recipients = recipients(payload.get("recipientIds"));
		Object actor = payload.get("actorId");
		if (actor != null) {
			recipients.remove(uuid(actor, "actorId"));
		}
		Map<String, Object> params = new LinkedHashMap<>();
		params.put(EVENT_TITLE, title);
		NotificationType type = switch (event.eventType()) {
			case REMINDER_DUE -> {
				Instant startsAt = instant(payload.get(STARTS_AT), STARTS_AT);
				if (!startsAt.isAfter(now)) {
					// Etkinlik başladı: hatırlatma artık anlamsız, bildirim üretilmez.
					recipients.clear();
				}
				params.put(STARTS_AT, startsAt.toString());
				params.put("minutesUntilStart", minutesUntil(now, startsAt));
				yield NotificationType.EVENT_REMINDER;
			}
			case CANCELLED -> NotificationType.EVENT_CANCELLED;
			case UPDATED -> {
				boolean scheduleChanged = changedFields(payload.get("changedFields")).stream()
						.anyMatch(field -> STARTS_AT.equals(field) || ENDS_AT.equals(field));
				params.put("scheduleChanged", scheduleChanged);
				if (scheduleChanged) {
					params.put(STARTS_AT, instant(payload.get(STARTS_AT), STARTS_AT).toString());
					params.put(ENDS_AT, instant(payload.get(ENDS_AT), ENDS_AT).toString());
				}
				yield NotificationType.EVENT_UPDATED;
			}
			default -> throw new InvalidInboundEventException("Unsupported event type.");
		};
		Map<String, Object> frozen = Map.copyOf(params);
		return recipients.stream()
				.map(userId -> new NotificationDraft(userId, type, frozen, NotificationTargetType.EVENT, eventId))
				.toList();
	}

	/** Kalan süre dakika olarak yukarı yuvarlanır ve 180 dakikayla sınırlanır (en az 1). */
	static long minutesUntil(Instant now, Instant startsAt) {
		long seconds = Math.max(0, Duration.between(now, startsAt).toSeconds());
		long minutes = (seconds + 59) / 60;
		return Math.clamp(minutes, 1, REMINDER_WINDOW_MINUTES);
	}

	private Set<UUID> recipients(Object value) {
		if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > maxRecipients) {
			throw new InvalidInboundEventException("recipientIds must contain 1.." + maxRecipients + " user ids.");
		}
		Set<UUID> result = new LinkedHashSet<>();
		for (Object item : list) {
			result.add(uuid(item, "recipientIds"));
		}
		return result;
	}

	private static List<String> changedFields(Object value) {
		if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > UPDATABLE_FIELDS.size()) {
			throw new InvalidInboundEventException("changedFields must list the changed event fields.");
		}
		return list.stream().map(item -> {
			if (!(item instanceof String field) || !UPDATABLE_FIELDS.contains(field)) {
				throw new InvalidInboundEventException("changedFields contains an unknown field.");
			}
			return field;
		}).toList();
	}

	private static String title(Object value) {
		if (!(value instanceof String text) || text.isBlank() || text.length() > MAX_TITLE_LENGTH) {
			throw new InvalidInboundEventException("title must be 1.." + MAX_TITLE_LENGTH + " characters.");
		}
		return text.strip();
	}

	private static UUID uuid(Object value, String field) {
		UUID parsed = value instanceof String text && text.length() == 36 ? parseUuid(text) : null;
		if (parsed == null) {
			throw new InvalidInboundEventException(field + " must be a UUID.");
		}
		return parsed;
	}

	private static UUID parseUuid(String text) {
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException _) {
			return null;
		}
	}

	private static Instant instant(Object value, String field) {
		Instant parsed = value instanceof String text && text.length() <= 40 ? parseInstant(text) : null;
		if (parsed == null) {
			throw new InvalidInboundEventException(field + " must be an ISO-8601 instant.");
		}
		return parsed;
	}

	private static Instant parseInstant(String text) {
		try {
			return Instant.parse(text);
		} catch (DateTimeParseException _) {
			return null;
		}
	}
}
