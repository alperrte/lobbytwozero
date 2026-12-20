package com.ltz.mail.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ltz.mail.application.service.MailTemplateDefinition.Block;
import com.ltz.mail.application.service.MailTemplateDefinition.BlockType;

/**
 * Şablon dosyası ayrıştırıcısı. Biçim satır tabanlıdır: {@code anahtar: değer}; boş satırlar ve {@code #} ile başlayan
 * satırlar yok sayılır. Başlık anahtarları {@code subject, kind, label, title} (zorunlu) ve {@code note-kind} (isteğe bağlı,
 * varsayılan warn); içerik anahtarları {@code text, code, button, link-fallback, date, note, feature} dosyadaki sırayla
 * blok olur. Değerlerde yalnız {@link #ALLOWED_VARIABLES} kullanılabilir. Hatalı dosya uygulamayı açtırmaz (fail-fast).
 */
final class MailTemplateParser {

    /**
     * Mail Service'in çözebildiği değişkenler ({@link MailPayload} alanlarından gelir; {@code validityMinutes}
     * süreden hesaplanır).
     */
    static final Set<String> ALLOWED_VARIABLES = Set.of("code", "link", "validityMinutes", "occurredAt");

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{([a-zA-Z]+)}}");
    private static final String DEFAULT_NOTE_KIND = "warn";

    /** Yalnız statik ayrıştırıcıdır; nesnesi oluşturulmaz. */
    private MailTemplateParser() {
    }

    /** @throws IllegalStateException biçim, anahtar, renk türü ya da değişken hatalıysa (mesaj dosya adını taşır) */
    static MailTemplateDefinition parse(String name, String source) {
        Draft draft = new Draft();
        String[] lines = source.split("\\R");
        for (int index = 0; index < lines.length; index++) {
            readLine(name, index, lines[index].strip(), draft);
        }
        return draft.build(name);
    }

    /**
     * Tek satırı ayrıştırır: yorum ve boş satırı atlar, başlık alanıysa taslağa yazar, değilse içerik bloğu ekler.
     */
    private static void readLine(String name, int index, String line, Draft draft) {
        if (line.isEmpty() || line.startsWith("#")) {
            return;
        }
        // İlk iki nokta ayırıcıdır; değerin içinde de iki nokta olabilir.
        int colon = line.indexOf(':');
        if (colon <= 0) {
            throw failure(name, index, "expected 'key: value'");
        }
        String key = line.substring(0, colon).strip();
        String value = line.substring(colon + 1).strip();
        if (value.isEmpty()) {
            throw failure(name, index, "empty value for '" + key + "'");
        }
        requireKnownVariables(name, index, value);
        // Başlık anahtarı değilse içerik bloğudur; dosyadaki sıra e-postadaki sıradır.
        if (!draft.setHeader(key, value)) {
            draft.blocks.add(block(name, index, key, value));
        }
    }

    /** İçerik bloğu oluşturur; bilinmeyen anahtarı ve hatalı {@code feature} biçimini reddeder. */
    private static Block block(String name, int index, String key, String value) {
        BlockType type = BlockType.fromKey(key);
        if (type == null) {
            throw failure(name, index, "unknown key '" + key + "'");
        }
        if (type == BlockType.FEATURE && value.split(" \\| ", -1).length != 2) {
            throw failure(name, index, "feature needs 'title | description'");
        }
        return new Block(type, value);
    }

    /** Değerdeki bütün yer tutucuların izinli değişken listesinde olduğunu denetler. */
    private static void requireKnownVariables(String name, int index, String value) {
        Matcher matcher = VARIABLE.matcher(value);
        while (matcher.find()) {
            if (!ALLOWED_VARIABLES.contains(matcher.group(1))) {
                throw failure(name, index, "unknown variable '" + matcher.group(1) + "'");
            }
        }
    }

    /** Dosya adı ve satır numarası içeren ayrıştırma hatası oluşturur. */
    private static IllegalStateException failure(String name, int index, String message) {
        return new IllegalStateException("Mail template " + name + " line " + (index + 1) + ": " + message);
    }

    /** Satır satır dolan taslak; zorunlu alan ve renk türü denetimi {@link #build} içindedir. */
    private static final class Draft {

        private String subject;
        private String kind;
        private String label;
        private String title;
        private String noteKind = DEFAULT_NOTE_KIND;
        private final List<Block> blocks = new ArrayList<>();

        /** @return anahtar bir başlık anahtarıysa {@code true} (içerik bloğu değil) */
        boolean setHeader(String key, String value) {
            switch (key) {
                case "subject" -> subject = value;
                case "kind" -> kind = value;
                case "label" -> label = value;
                case "title" -> title = value;
                case "note-kind" -> noteKind = value;
                default -> {
                    return false;
                }
            }
            return true;
        }

        /** Zorunlu alanları ve renk türlerini denetleyip değiştirilemez şablon tanımını kurar. */
        MailTemplateDefinition build(String name) {
            requireKind(name, "kind", kind);
            requireKind(name, "note-kind", noteKind);
            requirePresent(name);
            return new MailTemplateDefinition(subject, kind, label, title, noteKind, blocks);
        }

        /** {@code subject}, {@code label}, {@code title} dolu ve en az bir içerik bloğu var mı diye bakar. */
        private void requirePresent(String name) {
            if (subject == null || label == null || title == null) {
                throw new IllegalStateException("Mail template " + name + " needs subject, kind, label and title");
            }
            if (blocks.isEmpty()) {
                throw new IllegalStateException("Mail template " + name + " has no content blocks");
            }
        }

        /** Renk türünün {@code accent}, {@code warn}, {@code danger} veya {@code success} olduğunu denetler. */
        private static void requireKind(String name, String field, String value) {
            if (value == null || !MailBlocks.isKind(value)) {
                throw new IllegalStateException(
                        "Mail template " + name + ": " + field + " must be accent, warn, danger or success");
            }
        }
    }
}
