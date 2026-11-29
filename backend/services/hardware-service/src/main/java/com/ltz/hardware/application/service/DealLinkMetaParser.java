package com.ltz.hardware.application.service;

import com.ltz.hardware.application.port.DealLinkSource.Page;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * Sayfanın yalnız meta/title etiketlerini okur, betik çalıştırmaz ve DOM kurmaz. Çıktı düz metindir:
 * işaretleme ve kontrol karakterleri atılır, uzunluk gönderi sınırlarına kesilir.
 */
final class DealLinkMetaParser {
    private static final int SNIFF_BYTES = 4096;
    private static final int TITLE_LIMIT = 160;
    private static final int DESCRIPTION_LIMIT = 1000;
    private static final int TAG_LIMIT = 8192;
    private static final Pattern CHARSET = Pattern.compile("charset\\s*=\\s*[\"']?([A-Za-z0-9_-]{1,40})", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTRIBUTE = Pattern.compile(
            "([A-Za-z:_-]{1,40})\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))");
    private static final Pattern TITLE = Pattern.compile("<title[^>]{0,200}>([^<]{1,1000})", Pattern.CASE_INSENSITIVE);

    record Meta(String title, String description, String image) { }

    private DealLinkMetaParser() { }

    static Meta parse(Page page) {
        var html = new String(page.body(), charset(page));
        var tags = metaTags(html);
        var title = first(tags, "og:title", "twitter:title");
        if (title == null) {
            var matcher = TITLE.matcher(html);
            title = matcher.find() ? matcher.group(1) : null;
        }
        return new Meta(text(title, TITLE_LIMIT), text(first(tags, "og:description", "twitter:description", "description"),
                DESCRIPTION_LIMIT), address(first(tags, "og:image:secure_url", "og:image", "twitter:image")));
    }

    private static Map<String, String> metaTags(String html) {
        var tags = new HashMap<String, String>();
        var lower = html.toLowerCase(Locale.ROOT);
        // Küçük harfe çevirme bazı karakterlerde uzunluğu değiştirir; konumlar kaymasın diye aynı metin taranır.
        var source = lower.length() == html.length() ? html : lower;
        for (int at = lower.indexOf("<meta"); at >= 0; at = lower.indexOf("<meta", at + 5)) {
            int end = tagEnd(source, at);
            if (end > 0) collect(tags, source.substring(at + 5, end));
        }
        return tags;
    }

    /** Tırnak içindeki > etiketi bitirmez. */
    private static int tagEnd(String html, int from) {
        char quote = 0;
        for (int i = from; i < Math.min(html.length(), from + TAG_LIMIT); i++) {
            char c = html.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i;
            }
        }
        return -1;
    }

    private static void collect(Map<String, String> tags, String attributes) {
        String name = null;
        String content = null;
        var matcher = ATTRIBUTE.matcher(attributes);
        while (matcher.find()) {
            var key = matcher.group(1).toLowerCase(Locale.ROOT);
            if ("content".equals(key)) content = value(matcher);
            else if ("property".equals(key) || "name".equals(key)) name = value(matcher).toLowerCase(Locale.ROOT).strip();
        }
        if (name != null && content != null && !content.isBlank()) tags.putIfAbsent(name, content);
    }

    private static String value(Matcher matcher) {
        if (matcher.group(2) != null) return matcher.group(2);
        return matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
    }

    private static String first(Map<String, String> tags, String... names) {
        for (var name : names) {
            if (tags.containsKey(name)) return tags.get(name);
        }
        return null;
    }

    private static String text(String raw, int limit) {
        if (raw == null) return null;
        var plain = Normalizer.normalize(HtmlUtils.htmlUnescape(raw), Normalizer.Form.NFKC)
                .replaceAll("<[^<>]{0,500}>", " ").replaceAll("[<>\\p{Cntrl}]", " ").replaceAll("(?U)\\s+", " ").strip();
        if (plain.isEmpty()) return null;
        if (plain.length() <= limit) return plain;
        int end = Character.isHighSurrogate(plain.charAt(limit - 1)) ? limit - 1 : limit;
        return plain.substring(0, end).strip();
    }

    private static String address(String raw) {
        return raw == null ? null : HtmlUtils.htmlUnescape(raw).strip();
    }

    private static Charset charset(Page page) {
        var declared = CHARSET.matcher(page.contentType());
        if (declared.find()) return named(declared.group(1));
        var head = new String(page.body(), 0, Math.min(page.body().length, SNIFF_BYTES), StandardCharsets.ISO_8859_1);
        var sniffed = CHARSET.matcher(head);
        return sniffed.find() ? named(sniffed.group(1)) : StandardCharsets.UTF_8;
    }

    private static Charset named(String name) {
        try {
            return Charset.forName(name);
        } catch (IllegalArgumentException exception) {
            return StandardCharsets.UTF_8;
        }
    }
}
