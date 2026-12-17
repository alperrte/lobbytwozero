package com.ltz.notification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ltz.notification.infrastructure.persistence.PostgreSqlIntegrationTest;

/** Uygulama bağlamı, geçici test veritabanında Flyway (V151) ve {@code ddl-auto=validate} ile açılır. */
@SpringBootTest(properties = "logging.level.root=WARN")
class NotificationServiceApplicationTests extends PostgreSqlIntegrationTest {

	@DynamicPropertySource
	static void authProperties(DynamicPropertyRegistry registry) {
		registry.add("ltz.notification.auth.jwks-uri", AuthTestSupport::jwksUri);
	}

	@Test
	void contextLoads() {
	}

}
