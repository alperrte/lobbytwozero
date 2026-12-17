package com.ltz.notification.infrastructure.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.ltz.notification.infrastructure.messaging.inbox.InboxEventStore;
import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository;

/**
 * Saklama (docs/database.md §5): işlenmiş inbox kayıtları ve eski bildirimler parti halinde silinir, tablolar sınırsız
 * büyümez. Her turda en çok bir parti silinir; kalan sonraki turda temizlenir.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "ltz.notification.retention", name = "enabled", havingValue = "true")
public class NotificationRetentionJob {

	private static final Logger log = LoggerFactory.getLogger(NotificationRetentionJob.class);
	private static final int BATCH_SIZE = 5000;

	private final InboxEventStore inbox;
	private final NotificationJdbcRepository notifications;
	private final Clock clock;
	private final Duration inboxRetention;
	private final Duration notificationRetention;

	public NotificationRetentionJob(InboxEventStore inbox, NotificationJdbcRepository notifications, Clock clock,
			@Value("${ltz.notification.retention.inbox-days:30}") long inboxDays,
			@Value("${ltz.notification.retention.notification-days:90}") long notificationDays) {
		this.inbox = inbox;
		this.notifications = notifications;
		this.clock = clock;
		this.inboxRetention = Duration.ofDays(inboxDays);
		this.notificationRetention = Duration.ofDays(notificationDays);
	}

	@Scheduled(fixedDelayString = "${ltz.notification.retention.interval:PT1H}",
			initialDelayString = "${ltz.notification.retention.interval:PT1H}")
	public void purge() {
		Instant now = clock.instant();
		try {
			int inboxPurged = inbox.purgeProcessedBefore(now.minus(inboxRetention), BATCH_SIZE);
			int notificationsPurged = notifications.purgeCreatedBefore(now.minus(notificationRetention), BATCH_SIZE);
			if (inboxPurged + notificationsPurged > 0) {
				log.info("Retention purged {} inbox records and {} notifications", inboxPurged, notificationsPurged);
			}
		} catch (RuntimeException exception) {
			// Bir tur hatası zamanlayıcıyı durdurmaz; sonraki turda tekrar denenir.
			log.warn("Notification retention failed: {}", exception.getClass().getSimpleName());
		}
	}
}
