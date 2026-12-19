package com.ltz.mail.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Properties;

import org.junit.jupiter.api.Test;

import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.NoticeKind;

/** Dil dosyalarındaki ortak metinlerin testleri. */
class MailTextsTest {

    /** Her dilde her bildirim türünün etiketi vardır. */
    @Test
    void everyLanguageHasALabelForEveryNoticeKind() {
        for (MailLocale locale : MailLocale.values()) {
            assertThat(MailTexts.load(locale).noticeLabels()).containsOnlyKeys(NoticeKind.values());
        }
    }

    /** Eksik metin açılışı durdurur ve eksik anahtarı söyler. */
    @Test
    void aMissingTextStopsStartupAndNamesTheKey() {
        Properties empty = new Properties();

        assertThatThrownBy(() -> MailTexts.from("texts.test", empty))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("texts.test", "notice.label.INFO");
    }
}
