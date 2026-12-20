package com.ltz.event.api.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ltz.event.domain.enums.EventPlatform;

class EventRequestValuesTest {

	@Test
	void platformSelectionsIgnoreMissingValuesAndDuplicatesAcrossRequests() {
		List<EventPlatform> platforms = Arrays.asList(EventPlatform.PC, null, EventPlatform.XBOX, EventPlatform.PC);
		CalendarRequest calendar = new CalendarRequest(null, null, null, platforms, null);
		CreateEventRequest create = new CreateEventRequest(null, null, null, null, null, null, platforms);

		assertThat(calendar.platformSet()).containsExactlyInAnyOrder(EventPlatform.PC, EventPlatform.XBOX);
		assertThat(create.platformSet()).isEqualTo(calendar.platformSet());
		assertThat(EventListRequest.paged(null, null, null).platformSet()).isEmpty();
	}
}
