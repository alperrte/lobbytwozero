package com.ltz.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Uygulamanın bütün bağlamıyla açılabildiğini sınayan duman testi. */
class MailServiceApplicationTests extends IntegrationTestSupport {

	/** Bağlam yüklenir. */
	@Test
	void contextLoads() {
		assertThat(mockMvc).isNotNull();
	}

}
