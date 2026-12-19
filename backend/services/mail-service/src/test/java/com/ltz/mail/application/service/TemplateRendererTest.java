package com.ltz.mail.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.ltz.mail.IntegrationTestSupport;
import com.ltz.mail.application.port.MailDeliveryException;
import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.MailType;
import com.ltz.mail.domain.enums.NoticeKind;

/** Gerçek şablon dosyalarıyla e-posta üretiminin testleri. */
class TemplateRendererTest extends IntegrationTestSupport {

    private static final Instant OCCURRED_AT = Instant.parse("2026-10-31T12:30:00Z");

    @Autowired
    private TemplateRenderer renderer;

    /** Her e-posta türü için geçerli örnek yük hazırlar. */
    private static MailPayload payloadFor(MailType type) {
        return switch (type) {
            case EMAIL_VERIFICATION -> new MailPayload("123456", null, 600, null);
            case PASSWORD_RESET_LINK, ACCOUNT_DELETION_CONFIRMATION -> new MailPayload(null, RESET_LINK, 900, null);
            case NOTICE -> new MailPayload(null, null, null, null,
                    new NoticeContent(NoticeKind.INFO, "Başlık", "Mesaj", null, null));
            default -> new MailPayload(null, null, null, OCCURRED_AT);
        };
    }

    /** Java dışına taşınan sabit metinler: alt bilgi, bildirim etiketi ve düğme yedeği birebir korunur. */
    @Test
    void noticeTextsStayExactlyTheSameInBothLanguages() {
        NoticeContent content = new NoticeContent(NoticeKind.WARNING, "T", "M", "Aç", RESET_LINK);
        MailPayload payload = new MailPayload(null, null, null, null, content);

        RenderedMail turkish = renderer.render(MailType.NOTICE, MailLocale.TR, payload);
        RenderedMail english = renderer.render(MailType.NOTICE, MailLocale.EN, payload);

        assertThat(turkish.html()).contains(">UYARI</p>", "Düğme çalışmazsa bu adresi tarayıcına yapıştır:");
        assertThat(english.html()).contains(">WARNING</p>",
                "If the button does not work, paste this address into your browser:");
        assertThat(turkish.text()).endsWith("""
                LobbyTwoZero
                Oyunları keşfet, oyuncularla bağlantı kur, deneyimlerini paylaş.
                Bu e-postayı LTZ hesabınla ilgili bir işlem nedeniyle aldın. Otomatik gönderilmiştir; lütfen yanıtlama.
                Gizlilik Politikası, KVKK Aydınlatma Metni ve Kullanım Koşulları LTZ sitesinde yer alır.
                © %d LobbyTwoZero. Tüm hakları saklıdır.""".formatted(Year.now(ZoneOffset.UTC).getValue()));
        assertThat(english.text()).endsWith("""
                LobbyTwoZero
                Discover games, connect with players, share your experiences.
                You received this email because of an action on your LTZ account. It was sent automatically; please do not reply.
                The Privacy Policy, KVKK Privacy Notice and Terms of Use are available on the LTZ website.
                © %d LobbyTwoZero. All rights reserved.""".formatted(Year.now(ZoneOffset.UTC).getValue()));
    }

    /** Her tür her dil seçeneğinde üretilir ve çözülmemiş yer tutucu kalmaz. */
    @Test
    void everyTypeRendersInEveryLanguageModeWithoutUnresolvedPlaceholders() {
        for (MailType type : MailType.values()) {
            for (MailLocale locale : Arrays.asList(null, MailLocale.TR, MailLocale.EN)) {
                RenderedMail mail = renderer.render(type, locale, payloadFor(type));

                assertThat(mail.subject()).isNotBlank().doesNotContain("{{").doesNotContain("\n");
                assertThat(mail.html()).contains("cid:ltz-logo", "<title>").doesNotContain("{{");
                assertThat(mail.text()).isNotBlank().doesNotContain("{{");
            }
        }
    }

    /** Koyu marka tasarımı kullanılır, açık tema desteği korunur. */
    @Test
    void mailsUseTheDarkBrandDesignAndKeepTheLightSchemeAsAnEnhancement() {
        RenderedMail mail = renderer.render(MailType.EMAIL_VERIFICATION, MailLocale.TR, payloadFor(MailType.EMAIL_VERIFICATION));

        assertThat(mail.html()).contains("background:#141419", "#e11d2e", "prefers-color-scheme: light",
                "E-POSTA DOĞRULAMA", "123456");
        assertThat(mail.html()).doesNotContain("#6d28d9");
    }

    /** Hoş geldin maili iki dilde de değişken gerektirmeden üretilir. */
    @Test
    void welcomeMailGreetsInBothLanguagesWithoutNeedingAnyVariable() {
        MailPayload payload = payloadFor(MailType.WELCOME);

        RenderedMail turkish = renderer.render(MailType.WELCOME, MailLocale.TR, payload);
        RenderedMail english = renderer.render(MailType.WELCOME, MailLocale.EN, payload);
        RenderedMail both = renderer.render(MailType.WELCOME, null, payload);

        assertThat(turkish.subject()).isEqualTo("LTZ'ye hoş geldin");
        assertThat(turkish.html()).contains("HOŞ GELDİN", "KEŞFET", "TOPLULUK", "LTZ PERFORMANCE");
        assertThat(english.subject()).isEqualTo("Welcome to LTZ");
        assertThat(english.html()).contains("WELCOME", "DISCOVER", "COMMUNITY");
        assertThat(both.subject()).isEqualTo("LTZ'ye hoş geldin / Welcome to LTZ");
    }

    /** Platform bildirimi tek dilli, kaçışlanmış ve türüne göre etiketlidir. */
    @Test
    void noticeIsSingleLanguageAndEscapedWithLabelPerKindAndLanguage() {
        NoticeContent content = new NoticeContent(NoticeKind.DANGER, "Dikkat <b>hesap</b>\r\nX",
                "Birinci\n\nİkinci <script>", "Aç", "https://app.ltz.test/x?a=1&b=2");
        MailPayload payload = new MailPayload(null, null, null, null, content);

        RenderedMail turkish = renderer.render(MailType.NOTICE, null, payload);
        RenderedMail english = renderer.render(MailType.NOTICE, MailLocale.EN, payload);

        assertThat(turkish.subject()).isEqualTo("Dikkat <b>hesap</b> X");
        assertThat(turkish.html()).contains("<html lang=\"tr\"", "ÖNEMLİ", "Dikkat &lt;b&gt;hesap&lt;/b&gt;",
                "<p style=\"margin:0 0 18px 0\">Birinci</p>", "İkinci &lt;script&gt;", "Düğme çalışmazsa")
                .contains("href=\"https://app.ltz.test/x?a=1&amp;b=2\"").doesNotContain("<script>", "All rights reserved");
        assertThat(english.html()).contains("<html lang=\"en\"", "IMPORTANT", "If the button does not work", "All rights reserved")
                .doesNotContain("Tüm hakları saklıdır");
        assertThat(english.text()).contains("Aç: https://app.ltz.test/x?a=1&b=2", "Birinci", "<script>");
    }

    /** Düğmesiz bildirimde eylem yoktur; içeriksiz bildirim şablon hatasıdır. */
    @Test
    void noticeWithoutAButtonHasNoActionAndWithoutContentItIsATemplateError() {
        NoticeContent content = new NoticeContent(NoticeKind.SUCCESS, "Tamam", "Hazır", null, null);

        RenderedMail mail = renderer.render(MailType.NOTICE, MailLocale.TR, new MailPayload(null, null, null, null, content));

        assertThat(mail.html()).contains("BAŞARILI", "Hazır").doesNotContain("Düğme çalışmazsa");
        assertThatThrownBy(() -> renderer.render(MailType.NOTICE, MailLocale.TR, new MailPayload(null, null, null, null)))
                .isInstanceOfSatisfying(MailDeliveryException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo("TEMPLATE_ERROR"));
    }

    /** Altbilgide marka, gönderim nedeni ve yasal metin her dilde bulunur. */
    @Test
    void footerCarriesBrandReasonAndLegalNoticeInEachLanguage() {
        RenderedMail turkish = renderer.render(MailType.PASSWORD_CHANGED, MailLocale.TR, payloadFor(MailType.PASSWORD_CHANGED));
        RenderedMail english = renderer.render(MailType.PASSWORD_CHANGED, MailLocale.EN, payloadFor(MailType.PASSWORD_CHANGED));
        RenderedMail both = renderer.render(MailType.PASSWORD_CHANGED, null, payloadFor(MailType.PASSWORD_CHANGED));
        String year = String.valueOf(Year.now(ZoneOffset.UTC).getValue());

        assertThat(turkish.html()).contains("LobbyTwoZero", "hesabınla ilgili bir işlem nedeniyle aldın",
                "KVKK Aydınlatma Metni", "© " + year + " LobbyTwoZero. Tüm hakları saklıdır.");
        assertThat(turkish.text()).contains("KVKK Aydınlatma Metni", "lütfen yanıtlama");
        assertThat(english.html()).contains("because of an action on your LTZ account", "KVKK Privacy Notice");
        assertThat(both.html()).contains("Tüm hakları saklıdır.", "All rights reserved.");
    }

    /** HTML'de değerler kaçışlanır, düz metinde olduğu gibi kalır. */
    @Test
    void valuesAreHtmlEscapedButTextStaysPlain() {
        RenderedMail mail = renderer.render(MailType.EMAIL_VERIFICATION, MailLocale.EN,
                new MailPayload("<script>x</script>", null, 600, null));

        assertThat(mail.html()).contains("&lt;script&gt;x&lt;/script&gt;").doesNotContain("<script>");
        assertThat(mail.text()).contains("<script>x</script>");
    }

    /** Bağlantı HTML özniteliği içinde kaçışlanır. */
    @Test
    void linksAreEscapedInsideAttributes() {
        RenderedMail mail = renderer.render(MailType.PASSWORD_RESET_LINK, MailLocale.EN,
                new MailPayload(null, "https://app.ltz.test/r?a=1&b=\"2\"", 900, null));

        assertThat(mail.html()).contains("href=\"https://app.ltz.test/r?a=1&amp;b=&quot;2&quot;\"");
    }

    /** Tarih dile göre biçimlenir, süre yukarı yuvarlanarak dakikaya çevrilir. */
    @Test
    void timeAndValidityAreFormattedPerLanguage() {
        RenderedMail turkish = renderer.render(MailType.PASSWORD_CHANGED, MailLocale.TR, payloadFor(MailType.PASSWORD_CHANGED));
        RenderedMail english = renderer.render(MailType.PASSWORD_CHANGED, MailLocale.EN, payloadFor(MailType.PASSWORD_CHANGED));
        RenderedMail code = renderer.render(MailType.EMAIL_VERIFICATION, MailLocale.TR,
                new MailPayload("123456", null, 90, null));

        assertThat(turkish.text()).contains("31.10.2026 12:30 UTC");
        assertThat(english.text()).contains("2026-10-31 12:30 UTC");
        assertThat(code.text()).contains("2 dakika");
    }

    /** İki dilli mailde iki dil de vardır ve {@code lang} ilk dildir. */
    @Test
    void bilingualMailHasBothLanguagesAndLanguageAttributeOfTheFirst() {
        RenderedMail mail = renderer.render(MailType.ACCOUNT_BANNED, null, payloadFor(MailType.ACCOUNT_BANNED));

        assertThat(mail.subject()).isEqualTo("LTZ hesabın yasaklandı / Your LTZ account was banned");
        assertThat(mail.html()).contains("<html lang=\"tr\"", "Hesabın yasaklandı", "Your account was banned");
        assertThat(mail.text()).contains(List.of("Tarih:", "Date:").toArray(new String[0]));
    }

    /** Hesap ele geçirme belirtisi türlerinde tarih ve uyarı iki dilde de yazılır. */
    @Test
    void accountTakeoverTypesRenderDateAndWarningInBothLanguages() {
        for (MailType type : List.of(MailType.TWO_FACTOR_ENABLED, MailType.TWO_FACTOR_DISABLED,
                MailType.RECOVERY_CODE_USED, MailType.EXTERNAL_IDENTITY_LINKED)) {
            RenderedMail turkish = renderer.render(type, MailLocale.TR, payloadFor(type));
            RenderedMail english = renderer.render(type, MailLocale.EN, payloadFor(type));

            assertThat(turkish.text()).contains("Tarih: 31.10.2026 12:30 UTC",
                    "Bu işlemi sen yapmadıysan hemen parolanı sıfırla ve destek ile iletişime geç.");
            assertThat(english.text()).contains("Date: 2026-10-31 12:30 UTC",
                    "reset your password immediately and contact support.");
            assertThat(turkish.html()).contains("31.10.2026 12:30 UTC").doesNotContain("{{");
            assertThat(english.html()).contains("2026-10-31 12:30 UTC").doesNotContain("{{");
        }
    }

    /** Silme iptali ve şüpheli giriş mailleri tarih ve öneri metnini iki dilde taşır. */
    @Test
    void deletionCancelledAndSuspiciousLoginRenderDateAndAdviceInBothLanguages() {
        RenderedMail cancelledTr = renderer.render(MailType.ACCOUNT_DELETION_CANCELLED, MailLocale.TR,
                payloadFor(MailType.ACCOUNT_DELETION_CANCELLED));
        RenderedMail cancelledEn = renderer.render(MailType.ACCOUNT_DELETION_CANCELLED, MailLocale.EN,
                payloadFor(MailType.ACCOUNT_DELETION_CANCELLED));
        RenderedMail loginTr = renderer.render(MailType.SUSPICIOUS_LOGIN, MailLocale.TR,
                payloadFor(MailType.SUSPICIOUS_LOGIN));
        RenderedMail loginEn = renderer.render(MailType.SUSPICIOUS_LOGIN, MailLocale.EN,
                payloadFor(MailType.SUSPICIOUS_LOGIN));
        RenderedMail loginBoth = renderer.render(MailType.SUSPICIOUS_LOGIN, null, payloadFor(MailType.SUSPICIOUS_LOGIN));

        assertThat(cancelledTr.subject()).isEqualTo("LTZ hesap silme talebin iptal edildi");
        assertThat(cancelledTr.text()).contains("Tarih: 31.10.2026 12:30 UTC", "silinmeyecek");
        assertThat(cancelledEn.subject()).isEqualTo("Your LTZ account deletion request was cancelled");
        assertThat(cancelledEn.text()).contains("Date: 2026-10-31 12:30 UTC", "will not be deleted");
        assertThat(loginTr.subject()).isEqualTo("LTZ hesabına tanımadığımız bir cihazdan giriş yapıldı");
        assertThat(loginTr.text()).contains("Tarih: 31.10.2026 12:30 UTC", "Bu giriş sen değilsen hemen parolanı değiştir");
        assertThat(loginEn.text()).contains("Date: 2026-10-31 12:30 UTC", "If this was not you, change your password");
        assertThat(loginBoth.subject()).contains(" / ");
        assertThat(loginTr.html()).doesNotContain("{{");
    }

    /** Eksik değişken kalıcı {@code TEMPLATE_ERROR} hatasıdır. */
    @Test
    void missingVariableIsAPermanentTemplateError() {
        MailPayload withoutDate = new MailPayload(null, null, null, null);

        assertThatThrownBy(() -> renderer.render(MailType.PASSWORD_CHANGED, MailLocale.TR, withoutDate))
                .isInstanceOfSatisfying(MailDeliveryException.class, exception -> {
                    assertThat(exception.isPermanent()).isTrue();
                    assertThat(exception.errorCode()).isEqualTo("TEMPLATE_ERROR");
                });
    }
}
