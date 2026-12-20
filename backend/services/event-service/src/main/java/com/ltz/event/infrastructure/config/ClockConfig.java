package com.ltz.event.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Etkinlik ve bildirim işlemlerine testlerde değiştirilebilen ortak bir saat sağlar. */
@Configuration
public class ClockConfig {

	/** Sunucunun yerel saat diliminden bağımsız UTC saati sağlar. */
	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}
}
