package com.ltz.event.api.dto.request;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.enums.EventPlatform;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Etkinlik güncelleme isteği (EVT-14). Tam yerine koymadır: verilmeyen {@code gameId}, {@code platforms} ve
 * {@code capacity} kaldırılmış sayılır. Tür, sahip ve durum değiştirilemez (bilinmeyen alanlar reddedilir).
 */
public record UpdateEventRequest(
		@NotBlank
		@Size(max = Event.TITLE_MAX_LENGTH)
		@Pattern(regexp = Event.TITLE_ALLOWED_CHARACTERS, message = EventRequestValues.CONTROL_CHARACTERS)
		String title,
		@NotBlank
		@Size(max = Event.DESCRIPTION_MAX_LENGTH)
		@Pattern(regexp = Event.DESCRIPTION_ALLOWED_CHARACTERS, message = EventRequestValues.CONTROL_CHARACTERS)
		String description,
		@NotNull
		Instant startsAt,
		@NotNull
		Instant endsAt,
		UUID gameId,
		@Size(max = CreateEventRequest.MAX_PLATFORMS)
		List<EventPlatform> platforms,
		@Min(1)
		@Max(Event.MAX_CAPACITY)
		Integer capacity) {

	/** Seçim yapılmadığında boş küme döner. Aynı platform etkinliğe yalnız bir kez bağlanır. */
	public Set<EventPlatform> platformSet() {
		return EventRequestValues.distinct(platforms);
	}
}
