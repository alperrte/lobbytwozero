package com.ltz.event.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.ltz.event.application.service.EventReminderService;

/**
 * NOT-EVT-01 hatırlatma planlayıcısını zamanlar ({@code ltz.event.notifications.reminders.enabled}). Her tur sınırlı
 * bir parti işler; kalanlar sonraki turda alınır. Eski hatırlatma kayıtları saatte bir temizlenir.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "ltz.event.notifications.reminders", name = "enabled", havingValue = "true")
public class EventReminderWorker {

	private static final Duration PURGE_INTERVAL = Duration.ofHours(1);
	private static final Logger log = LoggerFactory.getLogger(EventReminderWorker.class);

	private final EventReminderService reminders;
	private final Clock clock;
	private Instant lastPurge = Instant.EPOCH;

	public EventReminderWorker(EventReminderService reminders, Clock clock) {
		this.reminders = reminders;
		this.clock = clock;
	}

	/** Vadesi gelen hatırlatmaları hazırlar. Eski kayıtların temizliğini saatlik aralıkla sınırlar. */
	@Scheduled(fixedDelayString = "${ltz.event.notifications.reminders.interval:PT1M}",
			initialDelayString = "${ltz.event.notifications.reminders.initial-delay:PT30S}")
	public void run() {
		try {
			int scheduled = reminders.scheduleDueReminders();
			if (scheduled > 0) {
				log.info("Scheduled {} event reminders", scheduled);
			}
			Instant now = clock.instant();
			if (Duration.between(lastPurge, now).compareTo(PURGE_INTERVAL) >= 0) {
				lastPurge = now;
				reminders.purgeOldReminders();
			}
		} catch (RuntimeException exception) {
			// Bir tur hatası zamanlayıcıyı durdurmaz; sonraki turda tekrar denenir.
			log.error("Event reminder scheduling failed: {}", exception.getClass().getSimpleName());
		}
	}
}
