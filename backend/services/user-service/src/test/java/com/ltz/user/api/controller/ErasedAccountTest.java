package com.ltz.user.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import com.ltz.user.TestImages;
import com.ltz.user.IntegrationTestSupport;
import com.ltz.user.infrastructure.persistence.repository.ErasedAccountRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Silinen hesap geri gelmez: süresi dolmamış access token ya da gecikmiş bir olay, silinmeden sonra hiçbir satır
 * oluşturamaz.
 */
class ErasedAccountTest extends IntegrationTestSupport {

    @Autowired
    private ErasedAccountRepository erasedAccounts;

    @Autowired
    private TransactionTemplate transactions;

    /** Silinen hesabın okuma istekleri profili yeniden açmaz. */
    @Test
    void silinenHesabinProfiliOkumaIleYenidenAcilmaz() throws Exception {
        UUID account = erasedUser();

        rejected(get(UserApiPaths.ME), account);
        rejected(get(UserApiPaths.ME_ONBOARDING), account);

        assertThat(profileCount(account)).isZero();
    }

    /** Silinen hesap hiçbir yazma ucuyla satır ya da dosya bırakamaz. */
    @Test
    void silinenHesapHicbirYazmaUcuylaVeriBirakamaz() throws Exception {
        UUID account = erasedUser();
        long filesBefore = mediaFileCount();

        rejected(json(patch(UserApiPaths.ME_PROFILE), "{\"version\":0,\"displayName\":\"Yeni\"}"), account);
        rejected(json(put(UserApiPaths.ME_PREFERENCES), """
                {"version":0,"locale":"tr","theme":"DARK","reducedMotion":false,"compactLayout":false}"""), account);
        rejected(json(put(UserApiPaths.ME_PRIVACY), """
                {"version":0,"friendsList":"PUBLIC","library":"PUBLIC","hardware":"PUBLIC","performance":"PUBLIC",\
                "guestProfileAccess":"DETAILED"}"""), account);
        rejected(json(put(UserApiPaths.ME_CONSENTS), "{\"version\":0,\"recommendation\":true}"), account);
        rejected(put(UserApiPaths.ME_AVATAR).contentType("image/png").content(TestImages.png(300, 300)), account);

        assertThat(rowsOf(account)).isZero();
        assertThat(mediaFileCount()).as("reddedilen yüklemenin dosyası kalmamalı").isEqualTo(filesBefore);
    }

    /** Gecikmiş olaylar işlendi sayılır ama silinen hesaba satır yazmaz. */
    @Test
    void gecikmisOlaylarKabulEdilirAmaSilinenHesabaSatirYazmaz() throws Exception {
        UUID account = erasedUser();
        UUID other = newUser();
        insertProfile(other);
        UUID low = account.compareTo(other) < 0 ? account : other;
        UUID high = low.equals(account) ? other : account;

        ingest("auth-service", "UserRegistered", account,
                "{\"accountId\":\"%s\",\"username\":\"geri_gelen\"}".formatted(account));
        ingest("auth-service", "AccountStatusChanged", account,
                "{\"accountId\":\"%s\",\"status\":\"SUSPENDED\"}".formatted(account));
        ingest("auth-service", "ExternalIdentityLinked", account,
                "{\"accountId\":\"%s\",\"provider\":\"STEAM\",\"providerSubject\":\"76561198000000042\"}"
                        .formatted(account));
        ingest("auth-service", "ExternalIdentityUnlinked", account,
                "{\"accountId\":\"%s\",\"provider\":\"STEAM\",\"providerSubject\":\"76561198000000042\"}"
                        .formatted(account));
        ingest("social-service", "FriendshipChanged", UUID.randomUUID(),
                "{\"userLowId\":\"%s\",\"userHighId\":\"%s\",\"change\":\"ADDED\"}".formatted(low, high));
        ingest("social-service", "UserBlocked", UUID.randomUUID(),
                "{\"blockerId\":\"%s\",\"blockedId\":\"%s\"}".formatted(other, account));
        ingest("library-service", "LibrarySummaryChanged", account,
                "{\"userId\":\"%s\",\"collectionCount\":1,\"completedCount\":1,\"favoriteCount\":1}"
                        .formatted(account));
        ingest("review-service", "ReviewSummaryChanged", account,
                "{\"userId\":\"%s\",\"reviewCount\":1}".formatted(account));

        assertThat(rowsOf(account)).isZero();
        assertThat(profileCount(other)).isOne();
    }

    /** Verisi olmayan hesabın silinmesi de iz bırakır; tekrarı sorunsuzdur. */
    @Test
    void hicProfiliOlmayanHesabinSilinmesiDeIzBirakir() throws Exception {
        UUID account = newUser();
        erase(account);
        erase(account);

        rejected(get(UserApiPaths.ME), account);
        assertThat(jdbc.queryForObject("select count(*) from erased_accounts where user_id = ?", Integer.class,
                account)).isOne();
    }

    /** Silme commit edilmeden gelen istek kilitte bekler; commit sonrası silme izini görür. */
    @Test
    void silmeSurerkenGelenIstekBekleyipReddedilir() throws Exception {
        UUID account = newUser();
        CompletableFuture<Integer> request = transactions.execute(state -> {
            erasedAccounts.lock(account);
            erasedAccounts.markErased(account, Instant.now());
            CompletableFuture<Integer> pending = CompletableFuture.supplyAsync(() -> statusOfMe(account));
            waitUntilBlocked();
            assertThat(pending).isNotDone();
            return pending;
        });

        assertThat(request.get(10, TimeUnit.SECONDS)).isEqualTo(404);
        assertThat(profileCount(account)).isZero();
    }

    // ------------------------------------------------------------ yardımcılar

    /** Kullanıcının {@code /me} isteğinin durum kodunu döner. */
    private int statusOfMe(UUID account) {
        try {
            return mockMvc.perform(get(UserApiPaths.ME).header(HttpHeaders.AUTHORIZATION, bearer(account)))
                    .andReturn().getResponse().getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Bir istek kilitte beklemeye başlayana kadar bekler. */
    private void waitUntilBlocked() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jdbc.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted",
                Integer.class) == 0) {
            assertThat(System.nanoTime()).as("istek kilitte beklemeli").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }

    /** Profili açılıp ardından silinmiş bir hesap üretir. */
    private UUID erasedUser() throws Exception {
        UUID account = newUser();
        insertProfile(account);
        erase(account);
        return account;
    }

    /** Hesabı iç silme ucuyla siler. */
    private void erase(UUID account) throws Exception {
        mockMvc.perform(delete(InternalApiPaths.ACCOUNT_ERASURE, account)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceToken(account, UnaryOperator.identity())))
                .andExpect(status().isNoContent());
    }

    /** İsteğin silinen hesap için {@code PROFILE_NOT_FOUND} ile reddedildiğini doğrular. */
    private void rejected(MockHttpServletRequestBuilder request, UUID account) throws Exception {
        mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(account)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROFILE_NOT_FOUND"));
    }

    /** İsteğe JSON gövdesi ekler. */
    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** Verilen üretici adına olay gönderir ve işlendiğini doğrular. */
    private void ingest(String producer, String type, UUID aggregate, String payload) throws Exception {
        String token = sign(SIGNING_KEY, SERVICE_TOKEN_TYPE, serviceClaims("svc:" + producer, EVENTS_SCOPE)
                .claim("account_id", aggregate.toString()).build());
        String body = """
                {"eventId":"%s","eventType":"%s","eventVersion":1,"occurredAt":"%s","producer":"%s",\
                "aggregateId":"%s","payload":%s}"""
                .formatted(UUID.randomUUID(), type, Instant.now(), producer, aggregate, payload);
        mockMvc.perform(post(InternalApiPaths.EVENTS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PROCESSED"));
    }

    /** Hesapla ilgili tüm tablolardaki satır toplamı. */
    private int rowsOf(UUID account) {
        return jdbc.queryForObject("""
                select (select count(*) from user_profiles where user_id = ?)
                     + (select count(*) from user_media where user_id = ?)
                     + (select count(*) from privacy_settings where user_id = ?)
                     + (select count(*) from user_preferences where user_id = ?)
                     + (select count(*) from user_consents where user_id = ?)
                     + (select count(*) from linked_accounts where user_id = ?)
                     + (select count(*) from profile_counters where user_id = ?)
                     + (select count(*) from social_friendships where user_low_id = ? or user_high_id = ?)
                     + (select count(*) from social_blocks where blocker_id = ? or blocked_id = ?)""",
                Integer.class, account, account, account, account, account, account, account, account, account,
                account, account);
    }

    /** Görsel klasöründeki dosya sayısı. */
    private static long mediaFileCount() throws IOException {
        try (Stream<Path> files = Files.walk(MEDIA_ROOT)) {
            return files.filter(Files::isRegularFile).count();
        }
    }
}
