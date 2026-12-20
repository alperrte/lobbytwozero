package com.ltz.content.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Servislerin ortak {@link Clock} bean'i. Zamana bağlı kod ({@code Instant.now(clock)}) saati buradan alır; böylece testler
 * sabit bir saat verebilir ve tüm zaman damgaları UTC'de kalır.
 */
@Configuration
public class ClockConfig {

	/** Gerçek UTC sistem saati; test profillerinde yerine sabit saat tanımlanabilir. */
	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}
}
