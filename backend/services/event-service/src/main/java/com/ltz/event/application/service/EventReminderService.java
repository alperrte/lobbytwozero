package com.ltz.event.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore;
import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore.DueReminder;

/**
 * NOT-EVT-01 planlayıcısı. Her turda başlangıcına {@code lead-time} (3 saat) veya daha az kalmış, iptal edilmemiş
 * etkinliklerin geçerli katılımcıları için HENÜZ ÜRETİLMEMİŞ hatırlatmaları kaydeder ve aynı transaction'da outbox'a
 * yazar. Böylece: 3 saatten az kala katılan kullanıcı bir sonraki turda tek hatırlatma alır; aynı (etkinlik, kullanıcı,
 * başlangıç) için ikinci hatırlatma üretilmez (yeniden başlatma dahil); başlangıç değişirse yeni zamana göre yeniden
 * planlanır. Eski zamanın bekleyen hatırlatması teslim anında düşürülür ({@link NotificationDeliveryGuard}).
 */
@Service
public class EventReminderService {

	/** Başlangıcı bu kadar geçmiş hatırlatma kayıtları silinir (artık yeniden üretilemezler). */
	private static final Duration REMINDER_RETENTION = Duration.ofDays(1);

	private final EventNotificationStore store;
	private final EventNotifications notifications;
	private final Clock clock;
	private final Duration leadTime;
	private final int batchSize;

	public EventReminderService(EventNotificationStore store, EventNotifications notifications, Clock clock,
			@Value("${ltz.event.notifications.reminders.lead-time:PT3H}") Duration leadTime,
			@Value("${ltz.event.notifications.reminders.batch-size:1000}") int batchSize) {
		this.store = store;
		this.notifications = notifications;
		this.clock = clock;
		this.leadTime = leadTime;
		this.batchSize = batchSize;
	}

	/** Bir tur: zamanı gelen hatırlatmaları kaydeder ve olaylarını yazar; kaydedilen hatırlatma sayısını döner. */
	@Transactional
	public int scheduleDueReminders() {
		Instant now = clock.instant();
		List<DueReminder> due = store.claimDueReminders(now, now.plus(leadTime), batchSize);
		Map<EventStart, List<UUID>> byEvent = new LinkedHashMap<>();
		for (DueReminder reminder : due) {
			byEvent.computeIfAbsent(new EventStart(reminder.eventId(), reminder.startsAt()), ignored -> new ArrayList<>())
					.add(reminder.userId());
		}
		Set<UUID> eventIds = byEvent.keySet().stream().map(EventStart::eventId).collect(Collectors.toSet());
		Map<UUID, String> titles = store.titles(eventIds);
		byEvent.forEach((key, recipients) -> notifications.reminderDue(key.eventId(), titles.get(key.eventId()),
				key.startsAt(), recipients, now));
		return due.size();
	}

	/** Başlangıcı geçmiş eski hatırlatma kayıtlarını temizler. */
	@Transactional
	public int purgeOldReminders() {
		return store.purgeRemindersStartedBefore(clock.instant().minus(REMINDER_RETENTION));
	}

	private record EventStart(UUID eventId, Instant startsAt) {
	}
}
