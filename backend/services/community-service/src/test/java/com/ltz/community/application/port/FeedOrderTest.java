package com.ltz.community.application.port;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ltz.community.domain.enums.PostSort;
import com.ltz.community.domain.exception.InvalidPostQueryException;

class FeedOrderTest {

	@Test
	void noCriteriaMeansNewestFirst() {
		assertThat(FeedOrder.of(null)).isEqualTo(FeedOrder.NEWEST);
		assertThat(FeedOrder.of(List.of())).isEqualTo(FeedOrder.NEWEST);
		assertThat(FeedOrder.NEWEST.ascending()).isFalse();
	}

	@Test
	void criteriaKeepTheirPriorityAndNewestBreaksTiesWhenNoTimeDirectionIsGiven() {
		FeedOrder order = FeedOrder.of(List.of(PostSort.MOST_LIKED, PostSort.MOST_REPOSTED));

		assertThat(order.keys()).containsExactly(PostSort.MOST_LIKED, PostSort.MOST_REPOSTED, PostSort.NEWEST);
		assertThat(order.signature()).isEqualTo("MOST_LIKED,MOST_REPOSTED,NEWEST");
		assertThat(order.ascending()).isFalse();
	}

	@Test
	void aGivenTimeDirectionStaysWhereItWasChosen() {
		FeedOrder oldestFirst = FeedOrder.of(List.of(PostSort.OLDEST, PostSort.MOST_LIKED));

		assertThat(oldestFirst.keys()).containsExactly(PostSort.OLDEST, PostSort.MOST_LIKED);
		assertThat(oldestFirst.ascending()).isTrue();
		assertThat(FeedOrder.of(List.of(PostSort.MOST_REPOSTED, PostSort.OLDEST)).keys())
				.containsExactly(PostSort.MOST_REPOSTED, PostSort.OLDEST);
	}

	@Test
	void newestAndOldestTogetherAreContradictory() {
		List<PostSort> newestThenOldest = List.of(PostSort.NEWEST, PostSort.OLDEST);
		List<PostSort> bothAfterLikes = List.of(PostSort.MOST_LIKED, PostSort.OLDEST, PostSort.NEWEST);

		assertThatThrownBy(() -> FeedOrder.of(newestThenOldest))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("cannot be combined");
		assertThatThrownBy(() -> FeedOrder.of(bothAfterLikes))
				.isInstanceOf(InvalidPostQueryException.class);
	}

	@Test
	void repeatedMissingOrTooManyCriteriaAreRejected() {
		List<PostSort> repeated = List.of(PostSort.MOST_LIKED, PostSort.MOST_LIKED);
		List<PostSort> withMissing = Arrays.asList(PostSort.MOST_LIKED, null);
		List<PostSort> five = List.of(PostSort.MOST_LIKED, PostSort.MOST_REPOSTED, PostSort.POPULAR, PostSort.NEWEST,
				PostSort.OLDEST);

		assertThatThrownBy(() -> FeedOrder.of(repeated))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("only once");
		assertThatThrownBy(() -> FeedOrder.of(withMissing))
				.isInstanceOf(InvalidPostQueryException.class);
		assertThatThrownBy(() -> FeedOrder.of(five))
				.isInstanceOf(InvalidPostQueryException.class)
				.hasMessageContaining("At most");
	}

	@Test
	void anOrderWithoutExactlyOneTimeDirectionCannotBeBuilt() {
		List<PostSort> noTime = List.of(PostSort.MOST_LIKED);
		List<PostSort> twoTimes = List.of(PostSort.NEWEST, PostSort.OLDEST);
		List<PostSort> repeated = List.of(PostSort.MOST_LIKED, PostSort.MOST_LIKED, PostSort.NEWEST);

		assertThatThrownBy(() -> new FeedOrder(noTime)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new FeedOrder(twoTimes)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new FeedOrder(repeated)).isInstanceOf(IllegalArgumentException.class);
	}
}
