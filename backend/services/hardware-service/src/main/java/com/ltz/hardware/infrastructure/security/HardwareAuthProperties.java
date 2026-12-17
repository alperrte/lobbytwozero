package com.ltz.hardware.infrastructure.security;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
  * Auth servisi bağlantı ayarları ({@code ltz.hardware.auth}): JWKS kaynağı, beklenen
  * issuer/audience
 * ve HTTP zaman aşımları (0-30 sn). Servis adresi yol/sorgu/kullanıcı bilgisi içermeyen bir
 * HTTP(S) origin olmak zorundadır; aksi hâlde uygulama açılmaz.
 */
@ConfigurationProperties("ltz.hardware.auth")
public record HardwareAuthProperties(URI serviceUrl, String issuer, String audience,
        Duration connectTimeout, Duration readTimeout) {
    private static final Duration MAX_HTTP_TIMEOUT = Duration.ofSeconds(30);

    public HardwareAuthProperties {
        if (serviceUrl == null || serviceUrl.getHost() == null || serviceUrl.getRawUserInfo() != null
                || serviceUrl.getRawQuery() != null || serviceUrl.getRawFragment() != null
                || !("http".equals(serviceUrl.getScheme()) || "https".equals(serviceUrl.getScheme()))
                || !(serviceUrl.getPath().isEmpty() || "/".equals(serviceUrl.getPath()))) {
            throw new IllegalArgumentException("Auth service URL must be an HTTP(S) origin");
        }
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("Auth issuer and audience are required");
        }
        requireTimeout(connectTimeout);
        requireTimeout(readTimeout);
    }

    private static void requireTimeout(Duration timeout) {
        if (timeout == null || timeout.isNegative() || timeout.isZero()
                || timeout.compareTo(MAX_HTTP_TIMEOUT) > 0) {
            throw new IllegalArgumentException("Auth HTTP timeout must be positive and at most 30 seconds");
        }
    }

    /** Token imza anahtarlarının alındığı sabit JWKS adresi. */
    public URI jwksUri() { return serviceUrl.resolve("/api/v1/auth/.well-known/jwks.json"); }
}
