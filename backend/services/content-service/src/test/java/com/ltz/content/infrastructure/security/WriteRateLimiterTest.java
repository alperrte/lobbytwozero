package com.ltz.content.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ltz.content.domain.enums.CampaignStatus;
import com.ltz.content.domain.exception.WriteRateLimitExceededException;

/** Sabit pencereli sayacın süre sonunda açılması ve kampanya durumunun sınır anları. */
class WriteRateLimiterTest {

	private static final class MovingClock extends Clock {

		private Instant now = Instant.parse("2026-12-01T10:00:00Z");

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	@Test
	void theWindowReopensAfterItEndsAndRulesAreCountedSeparately() {
		MovingClock clock = new MovingClock();
		WriteRateLimiter limiter = new WriteRateLimiter(clock);
		WriteRateLimiter.Rule write = new WriteRateLimiter.Rule("write", 2, Duration.ofMinutes(1));
		WriteRateLimiter.Rule upload = new WriteRateLimiter.Rule("image-upload", 1, Duration.ofHours(1));
		UUID user = UUID.randomUUID();
		limiter.acquire(user, write);
		limiter.acquire(user, write);

		clock.now = clock.now.plusSeconds(20);
		assertThatThrownBy(() -> limiter.acquire(user, write)).isInstanceOfSatisfying(
				WriteRateLimitExceededException.class,
				exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(40));
		assertThatCode(() -> limiter.acquire(user, upload)).doesNotThrowAnyException();

		clock.now = clock.now.plusSeconds(40);
		assertThatCode(() -> limiter.acquire(user, write)).doesNotThrowAnyException();
	}

	@Test
	void campaignStatusUsesAnInclusiveStartAndAnExclusiveEnd() {
		Instant start = Instant.parse("2026-12-01T00:00:00Z");
		Instant end = Instant.parse("2026-12-08T00:00:00Z");

		assertThat(CampaignStatus.of(start, end, start.minusMillis(1))).isEqualTo(CampaignStatus.UPCOMING);
		assertThat(CampaignStatus.of(start, end, start)).isEqualTo(CampaignStatus.ACTIVE);
		assertThat(CampaignStatus.of(start, end, end.minusMillis(1))).isEqualTo(CampaignStatus.ACTIVE);
		assertThat(CampaignStatus.of(start, end, end)).isEqualTo(CampaignStatus.EXPIRED);
		assertThat(CampaignStatus.of(null, end, start.minusSeconds(86_400))).isEqualTo(CampaignStatus.ACTIVE);
	}
}
