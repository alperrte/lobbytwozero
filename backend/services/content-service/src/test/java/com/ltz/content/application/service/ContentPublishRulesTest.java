package com.ltz.content.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.ltz.content.domain.enums.PublishIssue;

/** Yayın kuralları taslak kurallarından ayrıdır: taslak kaydedilebilir ama yayınlanamaz olabilir. */
class ContentPublishRulesTest {

	private static String text(int length) {
		return "a".repeat(length);
	}

	@Test
	void theMvpMinimumsAreFiveForTheTitleAndThirtyForTheBody() {
		assertThat(ContentPublishRules.MIN_TITLE_LENGTH).isEqualTo(5);
		assertThat(ContentPublishRules.MIN_BODY_LENGTH).isEqualTo(30);
	}

	@Test
	void contentAtTheMinimumsHasNoIssues() {
		assertThat(ContentPublishRules.check(text(5), text(30), false)).isEmpty();
	}

	@Test
	void aBareTitleIsAValidDraftButNotPublishable() {
		assertThat(ContentPublishRules.check("Hi", null, false)).containsExactly(PublishIssue.TITLE_TOO_SHORT, PublishIssue.BODY_TOO_SHORT);
	}

	@Test
	void eachMinimumIsReportedSeparately() {
		assertThat(ContentPublishRules.check(text(4), text(30), false)).containsExactly(PublishIssue.TITLE_TOO_SHORT);
		assertThat(ContentPublishRules.check(text(5), text(29), false)).containsExactly(PublishIssue.BODY_TOO_SHORT);
	}

	@Test
	void theSummaryHasNoMinimum() {
		// check yalnız başlık ve gövdeyi alır: özet yayın için zorunlu ya da uzunluk sınırlı değildir.
		assertThat(ContentPublishRules.check(text(5), text(30), false)).isEmpty();
	}

	@Test
	void surroundingWhitespaceDoesNotCountTowardsLength() {
		assertThat(ContentPublishRules.check("   " + text(4) + "   ", "  " + text(30) + "  ", false))
				.containsExactly(PublishIssue.TITLE_TOO_SHORT);
		assertThat(ContentPublishRules.check(text(5), "\n\t " + text(29) + " \n", false))
				.containsExactly(PublishIssue.BODY_TOO_SHORT);
	}

	@Test
	void aBlankTitleOrBodyCountsAsEmpty() {
		assertThat(ContentPublishRules.check("     ", "          ", false)).containsExactly(PublishIssue.TITLE_TOO_SHORT, PublishIssue.BODY_TOO_SHORT);
	}
}
