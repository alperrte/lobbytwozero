package com.ltz.notification.application.service;

import java.util.List;

import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

/** Bir sayfa bildirim; sonrası yoksa {@code nextCursor} {@code null}. */
public record NotificationPage(List<NotificationRepository.Row> items, String nextCursor) {
}
