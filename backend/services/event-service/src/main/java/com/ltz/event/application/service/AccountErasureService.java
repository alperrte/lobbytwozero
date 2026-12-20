package com.ltz.event.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore;
import com.ltz.event.infrastructure.persistence.repository.EventParticipationRepository;
import com.ltz.event.infrastructure.persistence.repository.EventRepository;

/**
 * Hesap silme (KD-3). Tek transaction'da sırayla: (0) düzenleyicinin etkinlik satırları kilitlenir, (1) bitmemiş açık
 * etkinliklerinin katılımları etkinlik tarafından iptal edilir, (2) o etkinlikler iptal edilir, (3) oylama metinleri
 * sabit metne döner, (4) tüm etkinliklerinde başlık ve açıklama sabit metne döner ve düzenleyici bağlantısı kaldırılır,
 * (5) hesabın oyları silinir, (6) kendi katılımlarının tuttuğu kontenjan geri verilir, (7) katılım kayıtları silinir,
 * (8) hesabın hatırlatma kayıtları (NOT-EVT-01) silinir, (9) hesabın kimliği outbox bildirim yüklerinden çıkarılır
 * (alıcısı kalmayan bekleyen bildirim gönderilmez).
 * Bitmiş etkinlikler iptal edilmez. Tekrar çağrı zararsızdır (idempotent).
 */
@Service
public class AccountErasureService {

	private final EventParticipationRepository participationRepository;
	private final EventRepository eventRepository;
	private final Clock clock;
	private final EventNotificationStore notificationStore;

	public AccountErasureService(EventParticipationRepository participationRepository, EventRepository eventRepository,
			Clock clock, EventNotificationStore notificationStore) {
		this.participationRepository = participationRepository;
		this.eventRepository = eventRepository;
		this.clock = clock;
		this.notificationStore = notificationStore;
	}

	/** Etkinlikleri kilitler, sahiplik bağı kopmadan oylamaları anonimleştirir ve kullanıcı izlerini aynı işlemde temizler. */
	@Transactional
	public void erase(UUID accountId) {
		// Önce satırlar kilitlenir: sürmekte olan katılımlar tamamlanır ve aşağıdaki iptale dahil olur.
		eventRepository.lockOrganizerEvents(accountId);
		Instant now = Instant.now(clock);
		participationRepository.cancelParticipationsOfOrganizerEvents(accountId, now);
		participationRepository.cancelOpenEventsOfOrganizer(accountId, now);
		eventRepository.anonymizePollQuestionsOfOrganizer(accountId, now);
		eventRepository.anonymizePollOptionsOfOrganizer(accountId);
		participationRepository.detachOrganizer(accountId, now);
		eventRepository.deletePollVotesOfUser(accountId);
		participationRepository.releaseSeatsOfUser(accountId, now);
		participationRepository.deleteByUser(accountId);
		notificationStore.deleteRemindersOfUser(accountId);
		notificationStore.scrubOutboxOfUser(accountId);
	}
}
