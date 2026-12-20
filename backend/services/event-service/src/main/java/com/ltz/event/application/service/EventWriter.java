package com.ltz.event.application.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.infrastructure.persistence.repository.EventRepository;

/**
 * Etkinlik kaydının TEK yazma yolu (oyuna bağlı yeni referans yazan tek yer). Oyun bağlantısı varsa GAME-26 yazma engeli,
 * kayıtla AYNI transaction'da denetlenir: oyun kilidi paylaşımlı alınır, açık bir kimlik operasyonu varsa 409
 * {@code GAME_IDENTITY_OPERATION_IN_PROGRESS} döner. Böylece "hazırlama sayımı sonrası yeni etkinlik" ya sayımda görülür ya da engellenir.
 */
@Component
public class EventWriter {

	private final EventRepository events;
	private final GameIdentityGuard guard;

	public EventWriter(EventRepository events, GameIdentityGuard guard) {
		this.events = events;
		this.guard = guard;
	}

	/** Oyun bağlantısını koruyan kilidi kayıtla aynı işlemde alır. */
	@Transactional
	public Event save(Event event) {
		if (event.getGameId() != null) {
			guard.requireWritable(event.getGameId());
		}
		return events.save(event);
	}
}
