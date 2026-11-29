package com.ltz.hardware.domain.entity;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/** User supplied links are stored and rendered; only the allowlisted link preview ever requests one. */
public final class DealUrl {
    private static final int MAX_LENGTH = 2048;
    private static final Pattern IPV4 = Pattern.compile("^[0-9.]+$");

    private DealUrl() { }

    public static String clean(String value) {
        if (value == null || value.isBlank()) return null;
        var text = value.strip();
        if (text.length() > MAX_LENGTH
                || text.codePoints().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new IllegalArgumentException("Geçersiz bağlantı");
        }
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Geçersiz bağlantı", exception);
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
                && uri.getFragment() == null && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    private static boolean isRejectedHost(String host) {
        var lower = host.toLowerCase(Locale.ROOT);
        return !lower.contains(".") || lower.startsWith("[") || IPV4.matcher(lower).matches()
                || "localhost".equals(lower) || lower.endsWith(".localhost") || lower.endsWith(".local")
                || lower.endsWith(".internal") || lower.endsWith(".lan");
    }
}
