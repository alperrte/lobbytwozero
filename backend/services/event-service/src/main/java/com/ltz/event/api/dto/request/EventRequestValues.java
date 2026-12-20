package com.ltz.event.api.dto.request;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Etkinlik formları ve sorgu filtreleri için ortak doğrulama metni ve seçim dönüşümü. */
final class EventRequestValues {

	static final String CONTROL_CHARACTERS = "must not contain control characters";

	private EventRequestValues() {
	}

	/** Eksik listeyi boş kabul eder. Boş öğeler ve tekrarlar doğrulamadan sonra ayıklanır. */
	static <T> Set<T> distinct(List<T> values) {
		return values == null ? Set.of() : values.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
	}
}
