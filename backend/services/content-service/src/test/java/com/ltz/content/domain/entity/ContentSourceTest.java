package com.ltz.content.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ContentSourceTest {

	private static final UUID CONTENT_ID = UUID.fromString("0198a3c2-9999-7d44-9a55-3f1c2b4d5e66");

	@Test
	void aSourceMayHaveOnlyATitleOrOnlyALink() {
		ContentSource titleOnly = ContentSource.of(CONTENT_ID, "IGN", null, null, 0);
		ContentSource linkOnly = ContentSource.of(CONTENT_ID, null, "https://www.ign.com/a", LocalDate.of(2026, 11, 1), 1);

		assertThat(titleOnly.getTitle()).isEqualTo("IGN");
		assertThat(titleOnly.getUrl()).isNull();
		assertThat(titleOnly.getSortOrder()).isZero();
		assertThat(linkOnly.getTitle()).isNull();
		assertThat(linkOnly.getUrl()).isEqualTo("https://www.ign.com/a");
		assertThat(linkOnly.getSourceDate()).isEqualTo(LocalDate.of(2026, 11, 1));
		assertThat(linkOnly.getContentId()).isEqualTo(CONTENT_ID);
	}

	@Test
	void aSourceWithoutTitleAndLinkIsRejectedBeforeItReachesTheDatabase() {
		assertThatThrownBy(() -> ContentSource.of(CONTENT_ID, null, null, null, 0))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("title or a link");
	}
}
