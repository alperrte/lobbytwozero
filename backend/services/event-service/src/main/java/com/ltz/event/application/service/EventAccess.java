package com.ltz.event.application.service;

import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.exception.EventActionForbiddenException;
import com.ltz.event.domain.exception.EventNotFoundException;
import com.ltz.event.infrastructure.persistence.repository.EventRepository;

/**
 * Yönetim, katılımcı listesi ve oylama use-case'lerinin ortak erişim kuralları: etkinlik yoksa 404, yönetim işlemi
 * organizatör değilse 403. Kilitleyen yöntemler çağıranın transaction'ında çalışır ve satırı yüklemeden önce kilitler.
 */
@Component
public class EventAccess {

	private final EventRepository eventRepository;

	public EventAccess(EventRepository eventRepository) {
		this.eventRepository = eventRepository;
	}

	/** Kimlikten etkinliği yükler. Kayıt yoksa ortak bulunamadı hatasını üretir. */
	public Event require(UUID eventId) {
		return eventRepository.findById(eventId).orElseThrow(EventNotFoundException::new);
	}

	/** Düzenleyici kimliğini oturum sahibiyle karşılaştırarak başkasının etkinliğine yazmayı engeller. */
	public Event requireOwned(UUID eventId, UUID userId) {
		Event event = require(eventId);
		if (!Objects.equals(event.getOrganizerId(), userId)) {
			throw EventActionForbiddenException.notOrganizer();
		}
		return event;
	}

	/** Eşzamanlı güncelleme ve iptal yarışmasın diye sahipliği satır kilidini aldıktan sonra denetler. */
	public Event lockOwned(UUID eventId, UUID userId) {
		eventRepository.lockForUpdate(eventId);
		return requireOwned(eventId, userId);
	}

	/** Güncelleme ve iptali bekletir; aynı kilidi alan oy işlemlerini birbirine bekletmez. */
	public Event lockShared(UUID eventId) {
		eventRepository.lockForShare(eventId);
		return require(eventId);
	}
}
