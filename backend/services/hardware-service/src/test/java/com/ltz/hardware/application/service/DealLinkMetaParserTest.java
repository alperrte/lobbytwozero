package com.ltz.hardware.application.service;

import com.ltz.hardware.application.port.DealLinkSource.Page;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class DealLinkMetaParserTest {
    private static DealLinkMetaParser.Meta parse(String html) {
        return DealLinkMetaParser.parse(new Page(html.getBytes(StandardCharsets.UTF_8), "text/html; charset=utf-8"));
    }

    @Test
    void readsOpenGraphInAnyAttributeOrderAndQuoting() {
        var meta = parse("<META content='RTX 5070 &amp; kutu' property=\"og:title\"><meta name=description content=\"Genel\">"
                + "<meta property=\"og:description\" content=\"5 > 3 indirim\"/><meta property=og:image content=https://itopya.com/a.jpg>");
        assertThat(meta.title()).isEqualTo("RTX 5070 & kutu");
        assertThat(meta.description()).isEqualTo("5 3 indirim");
        assertThat(meta.image()).isEqualTo("https://itopya.com/a.jpg");
    }

    @Test
    void fallsBackToTitleElementAndDescription() {
        var meta = parse("<title>Sayfa\n  adı</title><meta name=\"description\" content=\"Açıklama\">");
        assertThat(meta.title()).isEqualTo("Sayfa adı");
        assertThat(meta.description()).isEqualTo("Açıklama");
        assertThat(meta.image()).isNull();
    }

    @Test
    void stripsMarkupControlsAndLimitsLength() {
        var meta = parse("<meta property=\"og:title\" content=\"&lt;script&gt;x&lt;/script&gt;" + "a".repeat(300) + "\">");
        assertThat(meta.title()).doesNotContain("<", ">", "script").hasSize(160);
        assertThat(parse("<meta property=\"og:title\" content=\"&#0;&lt;&gt;\">").title()).isNotEqualTo("<>");
    }

    @Test
    void honoursDeclaredCharsetAndSurvivesBrokenInput() {
        var html = "<meta charset=\"windows-1254\"><title>İndirim şöleni</title>";
        var page = new Page(html.getBytes(Charset.forName("windows-1254")), "text/html");
        assertThat(DealLinkMetaParser.parse(page).title()).isEqualTo("İndirim şöleni");
        assertThat(parse("<meta charset=\"olmayan\"><meta property=\"og:title\" content=\"kapanmayan").title()).isNull();
    }

    @Test
    void turkishCapitalsBeforeMetaDoNotShiftPositionsOrLowercaseValues() {
        var meta = parse("İİİİ<META PROPERTY=\"og:title\" CONTENT=\"Kampanya İndirimi\">"
                + "<Meta property=\"og:image\" content=\"https://itopya.com/Ürün/A.JPG\">");
        assertThat(meta.title()).isEqualTo("Kampanya İndirimi");
        assertThat(meta.image()).isEqualTo("https://itopya.com/Ürün/A.JPG");
    }
}
