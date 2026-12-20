package com.ltz.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Uygulama bağlamının gerçek veritabanıyla ayağa kalktığını sınar. */
class UserServiceApplicationTests extends IntegrationTestSupport {

	/** Bağlam yüklenir ve veritabanı sorguya yanıt verir. */
	@Test
	void contextLoads() {
		// Bağlam ayağa kalktıysa ve Flyway şeması uygulandıysa veritabanı sorgusu yanıt verir.
		assertThat(jdbc.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
	}

}
