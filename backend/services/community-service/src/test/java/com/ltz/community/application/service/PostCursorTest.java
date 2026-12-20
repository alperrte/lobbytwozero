package com.ltz.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.ltz.community.application.port.FeedOrder;
import com.ltz.community.application.port.PostSearchCriteria.FeedPosition;
import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.exception.InvalidPostQueryException;

class PostCursorTest {

	private static final String TIME = "2026-10-21T10:00:00Z";

	private static String encodeRaw(String raw) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	private static FeedOrder order(PostSort... keys) {
		return FeedOrder.of(List.of(keys));
	}

	@ParameterizedTest
	@EnumSource(PostSort.class)
	void roundTripPreservesEveryKeyValueAndMicrosecondPrecision(PostSort sort) {
		FeedPosition position = new FeedPosition(Instant.parse("2026-10-21T10:15:30.123456Z"), UUID.randomUUID(), 42, 7, 3);

		String cursor = PostCursor.encode(order(sort), position);

		assertThat(cursor).matches("[A-Za-z0-9_-]+");
		assertThat(PostCursor.decode(cursor, order(sort))).isEqualTo(position);
	}

	@Test
	void severalCriteriaRoundTripOnlyForTheSameOrder() {
		FeedOrder likedThenReposted = order(PostSort.MOST_LIKED, PostSort.MOST_REPOSTED, PostSort.OLDEST);
		FeedPosition position = new FeedPosition(Instant.parse(TIME), UUID.randomUUID(), 0, 9, 4);

		String cursor = PostCursor.encode(likedThenReposted, position);

		FeedOrder swapped = order(PostSort.MOST_REPOSTED, PostSort.MOST_LIKED, PostSort.OLDEST);
		FeedOrder shorter = order(PostSort.MOST_LIKED);

		assertThat(PostCursor.decode(cursor, likedThenReposted)).isEqualTo(position);
		assertThatThrownBy(() -> PostCursor.decode(cursor, swapped))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("different sort");
		assertThatThrownBy(() -> PostCursor.decode(cursor, shorter))
				.isInstanceOf(InvalidPostQueryException.class);
	}

	@Test
	void cursorIssuedForAnotherSortOrderIsRejected() {
		String newest = PostCursor.encode(FeedOrder.NEWEST, new FeedPosition(Instant.parse(TIME), UUID.randomUUID(), 0, 0, 0));

		FeedOrder popular = order(PostSort.POPULAR);
		FeedOrder oldest = order(PostSort.OLDEST);

		assertThatThrownBy(() -> PostCursor.decode(newest, popular))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("different sort");
		assertThatThrownBy(() -> PostCursor.decode(newest, oldest))
				.isInstanceOf(InvalidPostQueryException.class);
	}

	@Test
	void aLegacySingleSortCursorIsStillReadForThatSort() {
		UUID id = UUID.randomUUID();
		String legacy = encodeRaw("v2|POPULAR|5|" + TIME + "|" + id);

		FeedOrder mostLiked = order(PostSort.MOST_LIKED);

		assertThat(PostCursor.decode(legacy, order(PostSort.POPULAR)))
				.isEqualTo(new FeedPosition(Instant.parse(TIME), id, 5, 0, 0));
		assertThatThrownBy(() -> PostCursor.decode(legacy, mostLiked))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("different sort");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "not-base64!!", "bm9wZQ" })
	void malformedCursorsAreRejected(String cursor) {
		assertThatThrownBy(() -> PostCursor.decode(cursor, FeedOrder.NEWEST)).isInstanceOf(InvalidPostQueryException.class);
	}

	@Test
	void structurallyInvalidPayloadsAreRejected() {
		UUID id = UUID.randomUUID();
		for (String raw : new String[] {
				"v1|NEWEST|0|" + TIME + "|" + id,
				"v2|SIDEWAYS|0|" + TIME + "|" + id,
				"v2|NEWEST|many|" + TIME + "|" + id,
				"v2|NEWEST|-1|" + TIME + "|" + id,
				"v2|NEWEST|0|yesterday|" + id,
				"v2|NEWEST|0|" + TIME + "|not-a-uuid",
				"v2|NEWEST|0|" + TIME,
				"v2|NEWEST|0|" + TIME + "|" + id + "|extra",
				"v3|NEWEST|0|0|-1|" + TIME + "|" + id,
				"v3|NEWEST|0|x|0|" + TIME + "|" + id,
				"v3|NEWEST|0|0|0|" + TIME + "|not-a-uuid",
				"v3|NEWEST|0|0|0|" + TIME,
				"v4|NEWEST|0|0|0|" + TIME + "|" + id }) {
			String cursor = encodeRaw(raw);
			assertThatThrownBy(() -> PostCursor.decode(cursor, FeedOrder.NEWEST)).isInstanceOf(InvalidPostQueryException.class);
		}
	}
}
