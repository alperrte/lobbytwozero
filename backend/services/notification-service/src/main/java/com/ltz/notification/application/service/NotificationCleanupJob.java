package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.infrastructure.config.RetentionProperties;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

/** Saklama süresi dolan bildirim ve inbox kayıtlarını siler; tablolar sınırsız büyümez. */
@Component
@RequiredArgsConstructor
public class NotificationCleanupJob {

    private final NotificationRepository notifications;
    private final RetentionProperties retention;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${ltz.notification.cleanup-interval}",
            initialDelayString = "${ltz.notification.cleanup-interval}")
    @Transactional
    public void run() {
        Instant now = Instant.now(clock);
        notifications.deleteNotificationsBefore(now.minus(retention.notifications()));
        notifications.deleteEventsBefore(now.minus(retention.events()));
    }
}
