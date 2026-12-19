package com.ltz.auth.api.controller;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import com.ltz.auth.application.port.LoginDeviceContext;
import com.ltz.auth.application.service.IssuedSession;
import com.ltz.auth.infrastructure.config.SecurityProfiles;
import com.ltz.auth.infrastructure.config.SessionProperties;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * D2: token'lar yalnız HttpOnly cookie'de taşınır (JavaScript okuyamaz).
 * <ul>
 *   <li>access: SameSite=Lax, Path=/ (OAuth dönüşü gibi üst düzey gezinmelerde de gönderilir).</li>
 *   <li>refresh: SameSite=Strict, Path=/api/v1/auth/session (yalnız yenileme/çıkış uçlarına gider).</li>
 * </ul>
 * Secure açıkken __Host-/__Secure- önekleri tarayıcıya ek kısıt uygulatır. prod profilinde Secure kapatılamaz.
 */
@Component
public class SessionCookies {

    static final String ACCESS_COOKIE = "ltz_access";
    static final String REFRESH_COOKIE = "ltz_refresh";
    static final String CSRF_COOKIE = "XSRF-TOKEN";
    static final String OAUTH_COOKIE = "ltz_oauth";
    /** Tarayiciyi tanimak icin rastgele, kimlik tasimayan HttpOnly deger (yalniz ozeti saklanir). */
    static final String DEVICE_COOKIE = "ltz_device";
    /** HttpOnly OLMAYAN, değer taşımayan oturum ipucu: arayüz oturum yokken `/me` ve yenileme isteklerini hiç atmaz. */
    static final String SESSION_HINT_COOKIE = "ltz_session";
    private static final Duration DEVICE_COOKIE_TTL = Duration.ofDays(365);
    private static final String HOST_PREFIX = "__Host-";
    private static final String SECURE_PREFIX = "__Secure-";
    private static final String ROOT_PATH = "/";
    private static final String SAME_SITE_LAX = "Lax";
    private static final String SAME_SITE_STRICT = "Strict";

    private final boolean secure;
    private final String accessCookieName;
    private final String refreshCookieName;
    private final String csrfCookieName;
    private final String oauthCookieName;
    private final String sessionHintCookieName;
    private final String deviceCookieName;
    private final LoginDeviceContext deviceContext;

    /** Cihaz bağlamı olmadan kurar (cihaz çerezi yazılmaz). */
    public SessionCookies(SessionProperties properties, Environment environment) {
        this(properties, environment, Optional::empty);
    }

    /**
     * Çerez adlarını güvenlik ayarına göre belirler; {@code dev}/{@code test} dışında Secure kapalıysa açılışı
     * durdurur.
     */
    @Autowired
    public SessionCookies(SessionProperties properties, Environment environment, LoginDeviceContext deviceContext) {
        this.deviceContext = deviceContext;
        if (!properties.secureCookies() && !SecurityProfiles.relaxedSecurityAllowed(environment)) {
            throw new IllegalStateException("ltz.auth.session.secure-cookies must be true unless the 'dev' or 'test' profile is active");
        }
        this.secure = properties.secureCookies();
        this.accessCookieName = secure ? HOST_PREFIX + ACCESS_COOKIE : ACCESS_COOKIE;
        this.refreshCookieName = secure ? SECURE_PREFIX + REFRESH_COOKIE : REFRESH_COOKIE;
        this.csrfCookieName = secure ? HOST_PREFIX + CSRF_COOKIE : CSRF_COOKIE;
        this.oauthCookieName = secure ? HOST_PREFIX + OAUTH_COOKIE : OAUTH_COOKIE;
        this.sessionHintCookieName = secure ? HOST_PREFIX + SESSION_HINT_COOKIE : SESSION_HINT_COOKIE;
        this.deviceCookieName = secure ? HOST_PREFIX + DEVICE_COOKIE : DEVICE_COOKIE;
    }

    /** Access token çerezinin adını döner. */
    public String accessCookieName() {
        return accessCookieName;
    }

    /** CSRF çerezinin adını döner. */
    public String csrfCookieName() {
        return csrfCookieName;
    }

    /** Cihaz tanıma çerezinin adını döner. */
    public String deviceCookieName() {
        return deviceCookieName;
    }

    /** Oturum ipucu çerezinin adını döner. */
    public String sessionHintCookieName() {
        return sessionHintCookieName;
    }

    /** Açılan oturumun access, refresh, ipucu ve (varsa) cihaz çerezlerini yanıta yazar. */
    public void write(HttpServletResponse response, IssuedSession session, Instant now) {
        add(response, accessCookie(session.accessToken(), Duration.between(now, session.accessTokenExpiresAt())));
        add(response, refreshCookie(session.refreshToken(), Duration.between(now, session.refreshTokenExpiresAt())));
        add(response, sessionHintCookie("1", Duration.between(now, session.refreshTokenExpiresAt())));
        // Cihaz çerezi yalnız giriş isteklerinde vardır (LoginDeviceFilter); yenilemede boştur ve yazılmaz.
        deviceContext.deviceToken().ifPresent(token -> add(response, deviceCookie(token)));
    }

    /** Tarayıcıyı sonraki girişlerde tanımak için uzun ömürlü cihaz çerezini kurar. */
    private ResponseCookie deviceCookie(String value) {
        return ResponseCookie.from(deviceCookieName, value)
                .httpOnly(true).secure(secure).sameSite(SAME_SITE_LAX).path(ROOT_PATH).maxAge(DEVICE_COOKIE_TTL).build();
    }

    /** Oturum çerezlerini (access, refresh, ipucu) siler; cihaz çerezi kalır. */
    public void clear(HttpServletResponse response) {
        add(response, accessCookie("", Duration.ZERO));
        add(response, refreshCookie("", Duration.ZERO));
        add(response, sessionHintCookie("", Duration.ZERO));
    }

    /**
     * Harici giriş akışının state cookie'si: callback'i başlatan tarayıcıya bağlar (login CSRF koruması).
     * Sağlayıcıdan dönüş üst düzey GET gezinmesi olduğundan SameSite=Lax gerekir; Path=/ __Host- önekinin şartıdır.
     */
    public void writeOAuthState(HttpServletResponse response, String state, Duration ttl) {
        add(response, oauthStateCookie(state, ttl));
    }

    /** Harici giriş state çerezini siler. */
    public void clearOAuthState(HttpServletResponse response) {
        add(response, oauthStateCookie("", Duration.ZERO));
    }

    /** İstekteki harici giriş state değerini döner. */
    public Optional<String> oauthState(HttpServletRequest request) {
        return Optional.ofNullable(WebUtils.getCookie(request, oauthCookieName))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank());
    }

    /** Harici giriş state çerezini kurar. */
    private ResponseCookie oauthStateCookie(String value, Duration maxAge) {
        return ResponseCookie.from(oauthCookieName, value)
                .httpOnly(true).secure(secure).sameSite(SAME_SITE_LAX).path(ROOT_PATH).maxAge(maxAge).build();
    }

    /** İstekteki refresh token'ı döner. */
    public Optional<String> refreshToken(HttpServletRequest request) {
        return Optional.ofNullable(WebUtils.getCookie(request, refreshCookieName))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank());
    }

    /** Access token çerezini kurar. */
    private ResponseCookie accessCookie(String value, Duration maxAge) {
        return ResponseCookie.from(accessCookieName, value)
                .httpOnly(true).secure(secure).sameSite(SAME_SITE_LAX).path(ROOT_PATH).maxAge(maxAge).build();
    }

    /** Yalnız oturum yollarına gönderilen refresh token çerezini kurar. */
    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(refreshCookieName, value)
                .httpOnly(true).secure(secure).sameSite(SAME_SITE_STRICT).path(AuthApiPaths.SESSION).maxAge(maxAge)
                .build();
    }

    /**
     * Oturum ipucu: yenileme çerezinin ömrünce yaşar, her yenilemede yeniden yazılır, çıkışta silinir. Kimlik, token ya da
     * yetki taşımaz (yalnız "bu tarayıcıda oturum olabilir"); JS okuyabilsin diye HttpOnly değildir. Yetki kararı yine
     * yalnız sunucudadır. {@code __Host-} önekiyle uyumlu: Secure, Path=/, Domain yok.
     */
    private ResponseCookie sessionHintCookie(String value, Duration maxAge) {
        return ResponseCookie.from(sessionHintCookieName, value)
                .httpOnly(false).secure(secure).sameSite(SAME_SITE_LAX).path(ROOT_PATH).maxAge(maxAge) // NOSONAR java:S3330 kimlik taşımayan oturum ipucu, JS okur
                .build();
    }

    /** Çerezi {@code Set-Cookie} başlığı olarak ekler. */
    private static void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
