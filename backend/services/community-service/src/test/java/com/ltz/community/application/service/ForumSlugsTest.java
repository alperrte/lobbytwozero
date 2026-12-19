package com.ltz.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.ltz.community.domain.entity.Forum;

class ForumSlugsTest {

	@Test
	void turkishTitlesBecomeLowercaseKebabCase() {
		assertThat(ForumSlugs.fromTitle("Çılgın Şövalye: Işık & Gölge Forumu")).isEqualTo("cilgin-sovalye-isik-golge-forumu");
		assertThat(ForumSlugs.fromTitle("  ELDEN RING  Forumu ")).isEqualTo("elden-ring-forumu");
	}

	@Test
	void titlesWithoutEnoughLettersFallBackToForum() {
		assertThat(ForumSlugs.fromTitle("!!")).isEqualTo("forum");
		assertThat(ForumSlugs.fromTitle("ab")).isEqualTo("forum");
	}

	@Test
	void longTitlesLeaveRoomForTheSuffixAndStayValid() {
		String base = ForumSlugs.fromTitle("uzun ".repeat(40));
		String suffixed = ForumSlugs.withSuffix(base);

		assertThat(base.length()).isLessThanOrEqualTo(ForumSlugs.BASE_MAX_LENGTH);
		assertThat(base).doesNotEndWith("-").matches(Forum.SLUG_PATTERN);
		assertThat(suffixed.length()).isLessThanOrEqualTo(ForumSlugs.MAX_LENGTH);
		assertThat(suffixed).matches(Forum.SLUG_PATTERN).startsWith(base + "-");
	}
}
