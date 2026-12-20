package com.ltz.hardware.infrastructure.client;

import java.net.URI;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Mevcut servis adresleri ve Hardware client credential'ı; gerçek ENV dosyası okunmaz. */
@ConfigurationProperties("ltz.hardware.clients")
public record HardwareClientProperties(URI userServiceUrl, URI performanceServiceUrl, URI adminServiceUrl,
        URI notificationServiceUrl, String clientSecret) {
    private static final String EVENTS_PATH = "/internal/events";
    /** İstemci sırrı için üst sınır; kasıtlı biçimde bozuk yapılandırmayı erken yakalar. */
    private static final int MAX_CLIENT_SECRET_LENGTH = 256;

    public HardwareClientProperties {
        requireOrigin(userServiceUrl);
        requireOrigin(performanceServiceUrl);
        requireOrigin(adminServiceUrl);
        requireOrigin(notificationServiceUrl);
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

    /** User servisinin toplu gizlilik kararı ucu. */
    URI privacyDecisions() { return userServiceUrl.resolve("/internal/v1/privacy/decisions"); }

    /** Performance servisinin hesaba ait cihaz doğrulama ucu. */
    URI accountDevice(UUID accountId, UUID deviceId) { return account(accountId, "/devices/" + deviceId); }

    /** Performance servisinin donanım profili özeti ucu. */
    URI performanceSummary(UUID accountId, UUID hardwareProfileId) {
        return account(accountId, "/performance-summary?hardwareProfileId=" + hardwareProfileId);
    }

    /** Yönetim servisinin olay alım ucu. */
    URI adminEvents() { return adminServiceUrl.resolve(EVENTS_PATH); }

    /** Notification servisinin olay alım ucu. */
    URI notificationEvents() { return notificationServiceUrl.resolve(EVENTS_PATH); }

    private URI account(UUID accountId, String resource) {
        return performanceServiceUrl.resolve("/internal/v1/accounts/" + accountId + resource);
    }

    /** Sır tanımlı değilse servisler arası çağrılar hiç denenmez (fail closed). */
    public boolean configured() { return !clientSecret.isBlank(); }

    @Override public String toString() { return "HardwareClientProperties[clientSecret=***]"; }
}
