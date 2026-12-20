package com.ltz.community.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Zaman kaynağı: servisler {@link Clock} enjekte eder; testler sabit saat verebilsin diye {@code Instant.now()} doğrudan çağrılmaz. */
@Configuration
public class ClockConfig {

	/** Üretimde UTC sistem saati. */
	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}
}
