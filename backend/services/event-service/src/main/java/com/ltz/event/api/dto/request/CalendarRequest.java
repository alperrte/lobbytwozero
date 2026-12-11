package com.ltz.event.api.dto.request;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.ltz.event.domain.enums.EventPlatform;
import com.ltz.event.domain.enums.EventType;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Takvim parametreleri (EVT-07). {@code from} ve {@code to} zorunludur (UTC), aralık en çok {@value #MAX_DAYS} gündür
 * (ay görünümü ve komşu haftalar). Filtreler EVT-06 ile aynı anlamdadır.
 */
public record CalendarRequest(
		@NotNull
		Instant from,
		@NotNull
		Instant to,
		@Size(max = EventListRequest.MAX_TYPES)
		List<EventType> type,
		@Size(max = EventListRequest.MAX_PLATFORMS)
		List<EventPlatform> platform,
		UUID gameId) {

	public static final int MAX_DAYS = 62;

	public Set<EventType> typeSet() {
		return type == null ? Set.of() : type.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
	}

	public Set<EventPlatform> platformSet() {
		return platform == null ? Set.of()
				: platform.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
	}

	/** Sınırlar içinde, {@code to > from} ve en çok {@value #MAX_DAYS} günlük aralık (eksik değer ayrıca bildirilir). */
	@AssertTrue(message = "from and to must be valid UTC instants, to must be after from and the range at most 62 days")
	public boolean isRangeValid() {
		if (from == null || to == null) {
			return true;
		}
		return !from.isBefore(EventListRequest.MIN_INSTANT) && !to.isAfter(EventListRequest.MAX_INSTANT)
				&& to.isAfter(from) && Duration.between(from, to).compareTo(Duration.ofDays(MAX_DAYS)) <= 0;
	}
}
