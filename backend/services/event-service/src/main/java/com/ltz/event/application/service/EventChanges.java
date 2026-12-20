package com.ltz.event.application.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.enums.EventPlatform;

/**
 * Güncellemeden önceki/sonraki bildirimle ilgili alanlar (NOT-EVT-03). Zamanlar veritabanı hassasiyetinde
 * (mikrosaniye) karşılaştırılır; böylece aynı değerin yeniden kaydı "değişti" sayılmaz.
 */
record EventChanges(String title, String description, Instant startsAt, Instant endsAt, UUID gameId,
		Set<EventPlatform> platforms, Integer capacity) {

	/** Güncelleme öncesi alanları kopyalar. Yönetilen nesnedeki değişiklikler bu kopyaya yansımaz. */
	static EventChanges of(Event event) {
		return new EventChanges(event.getTitle(), event.getDescription(), micros(event.getStartsAt()),
				micros(event.getEndsAt()), event.getGameId(), Set.copyOf(event.getPlatforms()), event.getCapacity());
	}

	/** Değişen alanların sözleşmedeki adları; değişiklik yoksa boş. */
	Set<String> changedTo(EventChanges after) {
		Set<String> changed = new LinkedHashSet<>();
		addIf(changed, "title", title, after.title);
		addIf(changed, "description", description, after.description);
		addIf(changed, "startsAt", startsAt, after.startsAt);
		addIf(changed, "endsAt", endsAt, after.endsAt);
		addIf(changed, "game", gameId, after.gameId);
		addIf(changed, "platforms", platforms, after.platforms);
		addIf(changed, "capacity", capacity, after.capacity);
		return changed;
	}

	private static void addIf(Set<String> changed, String field, Object before, Object after) {
		if (!Objects.equals(before, after)) {
			changed.add(field);
		}
	}

	/** Bildirim karşılaştırmasını veritabanının mikrosaniye duyarlılığına indirger. */
	private static Instant micros(Instant instant) {
		return instant == null ? null : instant.truncatedTo(ChronoUnit.MICROS);
	}
}
