package com.ltz.notification.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.domain.exception.NotificationErrorCode;
import com.ltz.notification.domain.exception.NotificationException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

/** Kullanıcının kendi bildirimleri (FR-NOT): listeleme, okunmamış sayısı, okundu işaretleme. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final String SEPARATOR = "_";

    private final NotificationRepository notifications;
    private final Clock clock;

    /** İmleç: son satırın {@code updatedAt_id} bilgisinin Base64 hali; istemci için opaktır. */
    private record Cursor(Instant at, UUID id) {

        static Cursor parse(String value) {
            try {
                String text = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.US_ASCII);
                int split = text.indexOf(SEPARATOR);
                return new Cursor(Instant.parse(text.substring(0, split)),
                        UUID.fromString(text.substring(split + 1)));
            } catch (RuntimeException exception) {
                throw new NotificationException(NotificationErrorCode.INVALID_CURSOR, exception);
            }
        }

        String encode() {
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString((at + SEPARATOR + id).getBytes(StandardCharsets.US_ASCII));
        }
    }

    @Transactional(readOnly = true)
    public NotificationPage list(UUID userId, boolean unreadOnly, String cursor, int limit) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new NotificationException(NotificationErrorCode.INVALID_LIMIT);
        }
        Cursor before = cursor == null ? null : Cursor.parse(cursor);
        List<NotificationRepository.Row> rows = notifications.page(userId, unreadOnly,
                before == null ? null : before.at(), before == null ? null : before.id(), limit + 1);
        if (rows.size() <= limit) {
            return new NotificationPage(rows, null);
        }
        List<NotificationRepository.Row> page = rows.subList(0, limit);
        NotificationRepository.Row last = page.getLast();
        return new NotificationPage(page, new Cursor(last.updatedAt(), last.id()).encode());
    }

    @Transactional(readOnly = true)
    public int unreadCount(UUID userId) {
        return notifications.unreadCount(userId);
    }

    @Transactional
    public void markRead(UUID userId, UUID id) {
        if (!notifications.markRead(userId, id, now())) {
            // Başkasının bildirimi de "yok" sayılır: varlığı açığa vurulmaz.
            throw new NotificationException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
        }
    }

    /** {@code subjectId} verilirse yalnız o sohbetin bildirimleri okunur. */
    @Transactional
    public void markAllRead(UUID userId, UUID subjectId) {
        notifications.markAllRead(userId, subjectId, now());
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
