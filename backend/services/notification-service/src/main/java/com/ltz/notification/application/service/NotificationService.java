package com.ltz.notification.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.ltz.notification.api.dto.response.NotificationPageResponse;
import com.ltz.notification.api.dto.response.NotificationResponse;
import com.ltz.notification.application.port.CurrentUserPort;
import com.ltz.notification.domain.exception.InvalidRequestException;
import com.ltz.notification.domain.exception.InvalidRequestException.Code;
import com.ltz.notification.domain.exception.NotificationNotFoundException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository;
import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository.NotificationRow;

/**
 * Kullanıcının kendi bildirimleri: liste (keyset), okunmamış sayısı, okundu işaretleme. Kullanıcı kimliği yalnız
 * doğrulanmış token'dan gelir; başka kullanıcının bildirimi 404 döner (varlığı sızdırılmaz).
 */
@Service
public class NotificationService {

	static final int DEFAULT_LIMIT = 20;
	static final int MAX_LIMIT = 50;
	private static final int MAX_CURSOR_LENGTH = 128;
	private static final String SEPARATOR = "|";

	private final NotificationJdbcRepository notifications;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public NotificationService(NotificationJdbcRepository notifications, CurrentUserPort currentUser, Clock clock) {
		this.notifications = notifications;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	public NotificationPageResponse list(Integer limit, String cursor) {
		UUID userId = currentUser.requireUserId();
		int size = limit == null ? DEFAULT_LIMIT : limit;
		if (size < 1 || size > MAX_LIMIT) {
			throw new InvalidRequestException(Code.INVALID_PAGE_SIZE);
		}
		Instant afterCreatedAt = null;
		UUID afterId = null;
		if (cursor != null) {
			String[] parts = decodeCursor(cursor);
			afterCreatedAt = Instant.parse(parts[0]);
			afterId = UUID.fromString(parts[1]);
		}
		List<NotificationRow> rows = notifications.page(userId, afterCreatedAt, afterId, size);
		boolean hasMore = rows.size() > size;
		List<NotificationRow> page = hasMore ? rows.subList(0, size) : rows;
		String nextCursor = hasMore ? encodeCursor(page.getLast()) : null;
		return new NotificationPageResponse(page.stream().map(NotificationResponse::from).toList(), nextCursor);
	}

	public int unreadCount() {
		return notifications.countUnread(currentUser.requireUserId());
	}

	public void markRead(UUID notificationId) {
		if (!notifications.markRead(currentUser.requireUserId(), notificationId, clock.instant())) {
			throw new NotificationNotFoundException();
		}
	}

	public void markAllRead() {
		notifications.markAllRead(currentUser.requireUserId(), clock.instant());
	}

	static String encodeCursor(NotificationRow last) {
		String raw = last.createdAt() + SEPARATOR + last.id();
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/** İmleç opaktır ve sıkı doğrulanır; bozuk/uzun imleç 400 {@code INVALID_CURSOR}. */
	static String[] decodeCursor(String encoded) {
		if (encoded.isEmpty() || encoded.length() > MAX_CURSOR_LENGTH) {
			throw new InvalidRequestException(Code.INVALID_CURSOR);
		}
		try {
			String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
			String[] parts = raw.split("\\" + SEPARATOR, -1);
			if (parts.length != 2) {
				throw new InvalidRequestException(Code.INVALID_CURSOR);
			}
			Instant.parse(parts[0]);
			UUID.fromString(parts[1]);
			return parts;
		} catch (IllegalArgumentException | DateTimeParseException exception) {
			throw new InvalidRequestException(Code.INVALID_CURSOR, exception);
		}
	}
}
