package com.ltz.auth.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MvcResult;

import com.ltz.auth.ConcurrentRequests;
import com.ltz.auth.IntegrationTestSupport;
import com.ltz.auth.RecordingMailPortConfiguration;

import jakarta.servlet.http.Cookie;

/** Oturum yenileme, çıkış ve oturum doğrulama uçlarını doğrular. */
@Import(RecordingMailPortConfiguration.class)
class SessionControllerTest extends IntegrationTestSupport {

    /** Yenileme refresh token'ı döndürür ve yeni çerezleri yazar. */
    @Test
    void refreshTokeniDondururVeYeniCookieYazar() throws Exception {
        SessionCookiePair session = loginSession(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        MvcResult refreshed = refresh(session.refresh())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn();

        SessionCookiePair rotated = SessionCookiePair.from(refreshed);
        assertThat(rotated.refresh().getValue()).isNotEqualTo(session.refresh().getValue());
        assertThat(rotated.access().getValue()).isNotEqualTo(session.access().getValue());
        refresh(rotated.refresh()).andExpect(status().isOk());
    }

    /** Döndürülmüş token kısa süre içinde tekrar gelirse 409 döner, oturum korunur. */
    @Test
    void donmusTokenKisaSureIcindeTekrarGelirse409DonerOturumKorunur() throws Exception {
        SessionCookiePair session = loginSession(registerActiveAccount(uniqueEmail(), uniqueUsername()));
        SessionCookiePair rotated = SessionCookiePair.from(refresh(session.refresh()).andReturn());

        refresh(session.refresh()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFRESH_CONFLICT"));

        refresh(rotated.refresh()).andExpect(status().isOk());
    }

    /** Süre geçtikten sonra tekrar kullanım tüm oturum ailesini iptal eder. */
    @Test
    void sureSonrasiTekrarKullanimTumOturumAilesiniIptalEder() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);
        SessionCookiePair rotated = SessionCookiePair.from(refresh(session.refresh()).andReturn());
        jdbc.update("update refresh_tokens set rotated_at = rotated_at - interval '1 minute' where rotated_at is not null "
                + "and session_id in (select id from auth_sessions where account_id = ?)", accountId(email));

        refresh(session.refresh()).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_INVALID"));

        refresh(rotated.refresh()).andExpect(status().isUnauthorized());
        UUID accountId = accountId(email);
        assertThat(securityEventCount(accountId, "REFRESH_TOKEN_REUSE_DETECTED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select revoke_reason from auth_sessions where account_id = ?", String.class,
                accountId)).isEqualTo("REFRESH_REUSE");
    }

    /** Eşzamanlı iki yenilemeden yalnız biri token döndürür. */
    @Test
    void eszamanliIkiRefreshtenYalnizBiriDondurur() throws Exception {
        SessionCookiePair session = loginSession(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        List<Integer> statuses = ConcurrentRequests.run(2,
                index -> () -> refresh(session.refresh()).andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }

    /** Çıkıştan sonra yenileme reddedilir, çerezler silinir; tekrar çağrı güvenlidir. */
    @Test
    void logoutSonrasiRefreshReddedilirCookielerTemizlenirTekrarCagriGuvenlidir() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);

        MvcResult logout = mockMvc.perform(post(AuthApiPaths.SESSION_LOGOUT).with(xsrf()).cookie(session.refresh()))
                .andExpect(status().isNoContent()).andReturn();

        assertThat(logout.getResponse().getCookie(ACCESS_COOKIE).getMaxAge()).isZero();
        assertThat(logout.getResponse().getCookie(REFRESH_COOKIE).getMaxAge()).isZero();
        refresh(session.refresh()).andExpect(status().isUnauthorized());
        mockMvc.perform(post(AuthApiPaths.SESSION_LOGOUT).with(xsrf()).cookie(session.refresh()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(AuthApiPaths.TOTP_SETUP).with(xsrf()).cookie(session.access()))
                .andExpect(status().isUnauthorized());
        assertThat(securityEventCount(accountId(email), "LOGOUT")).isEqualTo(1);
    }

    /** me ucu kimlik ve rolleri döner, hassas alan döndürmez. */
    @Test
    void meGirisliKullanicininKimliginiVeRolleriniDonerHassasAlanDonmez() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);

        String body = mockMvc.perform(get(AuthApiPaths.ME).cookie(session.access()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.accountId").value(accountId(email).toString()))
                .andExpect(jsonPath("$.roles[0]").value("PLAYER"))
                .andExpect(jsonPath("$.authMethods[0]").value("pwd"))
                .andExpect(jsonPath("$.accessTokenExpiresAt").exists())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(email).doesNotContain("sid").doesNotContain("ver");
    }

    /** Oturum ipucu çerezi girişte yazılır, yenilemede sürer, çıkışta silinir. */
    @Test
    void oturumIpucuCerezigiristeYazilirYenilemedeSurerCikistaSilinir() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());

        MvcResult login = login(email, VALID_PASSWORD).andExpect(status().isOk()).andReturn();
        String hint = hintCookie(login);
        assertThat(hint).contains("=1").contains("Path=/").contains("Max-Age=").doesNotContain("HttpOnly")
                .doesNotContain("Max-Age=0");
        // Değer taşımaz: kimlik, token ya da hesap bilgisi yok.
        assertThat(hint.substring(0, hint.indexOf(';'))).endsWith("ltz_session=1");

        SessionCookiePair session = SessionCookiePair.from(login);
        MvcResult refreshed = refresh(session.refresh()).andExpect(status().isOk()).andReturn();
        assertThat(hintCookie(refreshed)).doesNotContain("Max-Age=0").contains("=1");

        SessionCookiePair rotated = SessionCookiePair.from(refreshed);
        MvcResult loggedOut = mockMvc.perform(post(AuthApiPaths.SESSION_LOGOUT).with(xsrf()).cookie(rotated.refresh()))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(hintCookie(loggedOut)).contains("Max-Age=0");
    }

    /** Yanıttaki oturum ipucu çerezi başlığını döner. */
    private static String hintCookie(MvcResult result) {
        return result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.contains("ltz_session="))
                .findFirst().orElseThrow(() -> new AssertionError("oturum ipucu çerezi yazılmadı"));
    }

    /** me ucu misafire ve geçersiz oturuma 401 döner. */
    @Test
    void meMisafireVeGecersizOturumaUnauthorizedDoner() throws Exception {
        mockMvc.perform(get(AuthApiPaths.ME)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);
        jdbc.update("update accounts set status = 'SUSPENDED' where email_normalized = lower(?)", email);

        mockMvc.perform(get(AuthApiPaths.ME).cookie(session.access())).andExpect(status().isUnauthorized());
    }

    /** Tüm cihazlardan çıkış bütün oturumları ve eski access token'ları geçersiz kılar. */
    @Test
    void tumCihazlardanCikisTumOturumlariVeEskiAccessTokenlariGecersizKilar() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair first = loginSession(email);
        SessionCookiePair second = loginSession(email);

        mockMvc.perform(post(AuthApiPaths.SESSION_LOGOUT_ALL).with(xsrf()).cookie(first.access()))
                .andExpect(status().isNoContent());

        refresh(first.refresh()).andExpect(status().isUnauthorized());
        refresh(second.refresh()).andExpect(status().isUnauthorized());
        mockMvc.perform(post(AuthApiPaths.TOTP_SETUP).with(xsrf()).cookie(second.access()))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select token_version from accounts where id = ?", Long.class,
                accountId(email))).isEqualTo(1L);
    }

    /** Hesap askıya alınınca refresh ve access token hemen reddedilir. */
    @Test
    void hesapAskiyaAlinincaRefreshVeAccessTokenAnindaReddedilir() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);
        jdbc.update("update accounts set status = 'SUSPENDED' where email_normalized = lower(?)", email);

        mockMvc.perform(post(AuthApiPaths.TOTP_SETUP).with(xsrf()).cookie(session.access()))
                .andExpect(status().isUnauthorized());
        refresh(session.refresh()).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select revoke_reason from auth_sessions where account_id = ?", String.class,
                accountId(email))).isEqualTo("ACCOUNT_INACTIVE");
    }

    /** Süresi dolmuş refresh token reddedilir. */
    @Test
    void suresiDolmusRefreshTokenReddedilir() throws Exception {
        String email = registerActiveAccount(uniqueEmail(), uniqueUsername());
        SessionCookiePair session = loginSession(email);
        jdbc.update("update refresh_tokens set created_at = created_at - interval '8 days', "
                + "expires_at = expires_at - interval '8 days' "
                + "where session_id in (select id from auth_sessions where account_id = ?)", accountId(email));

        refresh(session.refresh()).andExpect(status().isUnauthorized());
    }

    /** Yenileme CSRF token'ı ister; refresh çerezi yoksa veya sahteyse 401 döner. */
    @Test
    void refreshCsrfTokenIsterCookieYoksa401() throws Exception {
        SessionCookiePair session = loginSession(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        mockMvc.perform(post(AuthApiPaths.SESSION_REFRESH).cookie(session.refresh()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(AuthApiPaths.SESSION_REFRESH).with(xsrf()))
                .andExpect(status().isUnauthorized());
        refresh(new Cookie(REFRESH_COOKIE, "forged-" + uniqueSuffix())).andExpect(status().isUnauthorized());
    }

    /** Access çereziyle korumalı uç CSRF token'ı olmadan reddedilir. */
    @Test
    void korumaliUcAccessCookieIleCsrfOlmadanReddedilir() throws Exception {
        SessionCookiePair session = loginSession(registerActiveAccount(uniqueEmail(), uniqueUsername()));

        mockMvc.perform(post(AuthApiPaths.SESSION_LOGOUT_ALL).cookie(session.access()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
    }
}
