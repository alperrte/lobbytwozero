package com.ltz.hardware.infrastructure.security;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Auth servisi bağlantı ayarları ({@code ltz.hardware.auth}): JWKS kaynağı, beklenen
 * issuer/audience ve HTTP zaman aşımları (0'dan büyük, en çok 30 sn). Servis adresi
 * yol/sorgu/kullanıcı bilgisi içermeyen bir HTTP(S) origin olmak zorundadır; aksi hâlde uygulama
 * açılmaz (yanlış yapılandırma erken yakalanır).
 */
@ConfigurationProperties("ltz.hardware.auth")
public record HardwareAuthProperties(URI serviceUrl, String issuer, String audience,
        Duration connectTimeout, Duration readTimeout) {
    private static final Duration MAX_HTTP_TIMEOUT = Duration.ofSeconds(30);
    private static final String HTTP = "http";
    private static final String HTTPS = "https";

    public HardwareAuthProperties {
        if (serviceUrl == null || serviceUrl.getHost() == null || serviceUrl.getRawUserInfo() != null
                || serviceUrl.getRawQuery() != null || serviceUrl.getRawFragment() != null
                || !(HTTP.equals(serviceUrl.getScheme()) || HTTPS.equals(serviceUrl.getScheme()))
                || !(serviceUrl.getPath().isEmpty() || "/".equals(serviceUrl.getPath()))) {
            throw new IllegalArgumentException("Auth service URL must be an HTTP(S) origin");
        }
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("Auth issuer and audience are required");
        }
        requireTimeout(connectTimeout);
        requireTimeout(readTimeout);
    }

    /** Zaman aşımı tanımlı, pozitif ve {@code MAX_HTTP_TIMEOUT} değerini aşmayan bir süre olmalıdır. */
    private static void requireTimeout(Duration timeout) {
        if (timeout == null || timeout.isNegative() || timeout.isZero()
                || timeout.compareTo(MAX_HTTP_TIMEOUT) > 0) {
            throw new IllegalArgumentException("Auth HTTP timeout must be positive and at most 30 seconds");
        }
    }

    /** Token imza anahtarlarının alındığı sabit JWKS adresi. */
    public URI jwksUri() { return serviceUrl.resolve("/api/v1/auth/.well-known/jwks.json"); }
}
