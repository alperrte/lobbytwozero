package com.ltz.hardware.infrastructure.client;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Mevcut servis adresleri ve Hardware client credential'ı; gerçek ENV dosyası okunmaz. */
@ConfigurationProperties("ltz.hardware.clients")
public record HardwareClientProperties(URI userServiceUrl, URI performanceServiceUrl, String clientSecret) {
    /** İstemci sırrı için üst sınır; kasıtlı biçimde bozuk yapılandırmayı erken yakalar. */
    private static final int MAX_CLIENT_SECRET_LENGTH = 256;

    public HardwareClientProperties {
        requireOrigin(userServiceUrl);
        requireOrigin(performanceServiceUrl);
        if (clientSecret == null) clientSecret = "";
        if (clientSecret.length() > MAX_CLIENT_SECRET_LENGTH) {
            throw new IllegalArgumentException("Geçersiz Hardware servis kimlik bilgisi");
        }
    }

    /**
     * Adres yalnız şema+makine(+port) olmalıdır; yol, sorgu, parça ve kullanıcı bilgisi reddedilir.
     */
    private static void requireOrigin(URI uri) {
        if (uri == null || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("Servis adresi bir HTTP(S) kökeni olmalı");
        }
    }

    /** Sır tanımlı değilse servisler arası çağrılar hiç denenmez (fail closed). */
    public boolean configured() { return !clientSecret.isBlank(); }

    @Override public String toString() { return "HardwareClientProperties[clientSecret=***]"; }
}
