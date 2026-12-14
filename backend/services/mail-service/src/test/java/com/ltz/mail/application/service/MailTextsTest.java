package com.ltz.mail.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Properties;

import org.junit.jupiter.api.Test;

import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.NoticeKind;

class MailTextsTest {

    @Test
    void everyLanguageHasALabelForEveryNoticeKind() {
        for (MailLocale locale : MailLocale.values()) {
            assertThat(MailTexts.load(locale).noticeLabels()).containsOnlyKeys(NoticeKind.values());
        }
    }

    @Test
    void aMissingTextStopsStartupAndNamesTheKey() {
        Properties empty = new Properties();

        assertThatThrownBy(() -> MailTexts.from("texts.test", empty))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("texts.test", "notice.label.INFO");
    }
}
