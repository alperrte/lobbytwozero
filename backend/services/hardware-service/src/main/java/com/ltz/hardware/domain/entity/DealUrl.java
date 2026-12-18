package com.ltz.hardware.domain.entity;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Kullanıcının girdiği fırsat bağlantılarının doğrulaması. Bağlantılar yalnız saklanır ve
 * gösterilir; sunucu tarafında yalnız izin listesindeki bağlantı önizlemesi bunlara istek atar.
 */
public final class DealUrl {
    /** Bağlantının en çok karakter sayısı; DTO sourceUrl alanları ve {@code source_url} kolonlarıyla aynıdır. */
    public static final int MAX_LENGTH = 2048;
    /** HTTPS varsayılan portu; açıkça yazılırsa yalnız bu değer kabul edilir. */
    private static final int HTTPS_PORT = 443;
    /** {@link URI#getPort()} port belirtilmemişse bu değeri döner. */
    private static final int NO_PORT = -1;
    private static final String INVALID_URL = "Geçersiz bağlantı";
    private static final Pattern IPV4 = Pattern.compile("^[0-9.]+$");

    private DealUrl() { }

    /**
     * Bağlantıyı doğrular: yalnız https, 443 portu (veya port yok), userinfo ve fragment yok,
     * boşluk/kontrol karakteri yok, en çok {@value #MAX_LENGTH} karakter. Boş değer için null döner.
     * Dönen metin kırpılmış hâlidir; adres yeniden yazılmaz.
     */
    public static String clean(String value) {
        if (value == null || value.isBlank()) return null;
        var text = value.strip();
        if (text.length() > MAX_LENGTH
                || text.codePoints().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new IllegalArgumentException(INVALID_URL);
        }
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException(INVALID_URL, exception);
        }
        if (!isSupportedHttps(uri)) {
            throw new IllegalArgumentException("Yalnız https bağlantıları kabul edilir");
        }
        if (isRejectedHost(uri.getHost())) {
            throw new IllegalArgumentException("Bağlantı ana makinesi kabul edilmiyor");
        }
        return text;
    }

    private static boolean isSupportedHttps(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && uri.getFragment() == null && (uri.getPort() == NO_PORT || uri.getPort() == HTTPS_PORT);
    }

    /**
     * Dahili ağ hedeflerini dışarıda bırakır: noktasız ad, {@code [} ile başlayan IPv6 literali,
     * yalnız rakam ve noktadan oluşan IPv4 literali, localhost ve .local/.internal/.lan
     * uzantıları. Çözülmüş IP denetimi burada değil, önizleme istemcisindedir.
     */
    private static boolean isRejectedHost(String host) {
        var lower = host.toLowerCase(Locale.ROOT);
        return !lower.contains(".") || lower.startsWith("[") || IPV4.matcher(lower).matches()
                || "localhost".equals(lower) || lower.endsWith(".localhost") || lower.endsWith(".local")
                || lower.endsWith(".internal") || lower.endsWith(".lan");
    }
}
