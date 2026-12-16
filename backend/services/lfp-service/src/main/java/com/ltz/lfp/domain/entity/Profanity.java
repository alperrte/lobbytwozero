package com.ltz.lfp.domain.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * İlan metinlerinde (açıklama, seviye, rol) küfür denetimi. Eşleştirme <b>kelime bazlıdır</b>: "klasik", "akşam", "sık"
 * gibi masum kelimeler yakalanmaz. Kısa kökler yalnız tam kelime, uzun ve belirsizliği olmayan kökler ek almış
 * biçimleriyle eşleşir. Harf tekrarı ("siiiktir"), harf yerine rakam ("5ik") ve harflerin ayrılması ("s.i.k") çözülür.
 * Liste eksiksiz değildir; kasıtlı gizlemelerin hepsini yakalamaz.
 */
final class Profanity {

    /** Türkçe küçük harf kuralıyla karşılaştırılır: "SIK" → "sık" (masum), "SİK" → küfür. */
    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    private static final Set<String> TURKISH_WORDS = Set.of("sik", "sikik", "sikim", "amk", "amq", "aq", "amına",
            "oç", "piç", "piçler", "göt", "götü", "götün", "ibne", "gavat", "puşt", "kaltak", "sürtük");

    private static final List<String> TURKISH_STEMS = List.of("orospu", "orosbu", "siktir", "sikey", "siker", "sikiş",
            "amınak", "götveren", "yarrak", "yavşak", "yavsak", "pezevenk", "kahpe");

    private static final Set<String> ENGLISH_WORDS = Set.of("cunt", "dick", "bitch", "bitches", "whore", "slut",
            "bastard", "retard", "faggot", "asshole");

    private static final List<String> ENGLISH_STEMS = List.of("fuck", "motherfuck", "shit", "nigger", "nigga");

    private static final Pattern SEPARATOR = Pattern.compile("[^\\p{L}\\p{N}@$]+");
    private static final Pattern STRETCHED = Pattern.compile("(.)\\1{2,}");
    private static final Pattern HAS_LETTER = Pattern.compile("\\p{L}");

    private Profanity() {
    }

    /** Metinde Türkçe ya da İngilizce küfür var mı? */
    static boolean containedIn(String text) {
        // İngilizce sözcükler kök yerelle ("SHIT" → "shit"), Türkçeler Türkçe yerelle ("SIK" → "sık") küçültülür.
        return matches(text.toLowerCase(TURKISH), TURKISH_WORDS, TURKISH_STEMS)
                || matches(text.toLowerCase(Locale.ROOT), ENGLISH_WORDS, ENGLISH_STEMS);
    }

    /** Kelimelerden biri listede tam olarak ya da kök olarak geçiyor mu? */
    private static boolean matches(String lowered, Set<String> exact, List<String> stems) {
        return words(lowered).stream().anyMatch(word ->
                exact.contains(word) || stems.stream().anyMatch(word::startsWith));
    }

    /** Metni kelimelere ayırır; art arda gelen tek harfler ("s i k") tek kelime sayılır. */
    private static List<String> words(String lowered) {
        List<String> words = new ArrayList<>();
        StringBuilder spelled = new StringBuilder();
        for (String token : SEPARATOR.split(lowered)) {
            if (token.codePointCount(0, token.length()) == 1) {
                spelled.append(token);
                continue;
            }
            flush(spelled, words);
            words.add(plain(token));
        }
        flush(spelled, words);
        return words;
    }

    /** Harf harf yazılmış kelimeyi birleştirip listeye ekler. */
    private static void flush(StringBuilder spelled, List<String> words) {
        if (!spelled.isEmpty()) {
            words.add(plain(spelled.toString()));
            spelled.setLength(0);
        }
    }

    /** Gizleme hilelerini (rakamla harf, harf uzatma) sadeleştirir. */
    private static String plain(String token) {
        String word = token;
        // Yalnız harf içeren kelimede rakamlar harf yerine geçmiş sayılır ("21" gibi sayılara dokunulmaz).
        if (HAS_LETTER.matcher(word).find()) {
            word = word.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a').replace('5', 's')
                    .replace('7', 't').replace('@', 'a').replace('$', 's');
        }
        return STRETCHED.matcher(word).replaceAll("$1");
    }
}
