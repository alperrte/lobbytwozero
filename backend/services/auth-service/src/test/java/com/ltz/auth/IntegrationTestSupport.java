package com.ltz.auth;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.ltz.auth.api.controller.AuthApiPaths;
import com.ltz.auth.application.service.SessionService;
import com.ltz.auth.domain.enums.AuthMethod;
import com.ltz.auth.infrastructure.security.SecretCipher;
import com.ltz.auth.infrastructure.security.TotpCodes;

import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;

/**
 * Gerçek PostgreSQL 17 (Compose ile aynı imaj) üzerinde, Flyway migration'ları uygulanmış tam uygulama
 * bağlamı. Container tüm test sınıflarında paylaşılır; testler benzersiz e-posta/kullanıcı adı kullanır.
 * HMAC anahtarı her çalıştırmada rastgele üretilir; repoda veya çıktıda gerçek sır yoktur.
 */
// Geliştiricinin kabuğundaki SPRING_PROFILES_ACTIVE (ör. .env.dev yüklenmişse dev) testlere sızmasın; test profili
// dev-smtp seçmez.
@ActiveProfiles("test")
@SpringBootTest
public abstract class IntegrationTestSupport {

    protected static final String VALID_PASSWORD = "Correct-Horse-Battery-9";

    protected static final String ACCESS_COOKIE = "__Host-ltz_access";
    protected static final String REFRESH_COOKIE = "__Secure-ltz_refresh";
    protected static final String CSRF_COOKIE = "__Host-XSRF-TOKEN";
    protected static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private static final boolean EXTERNAL_POSTGRES = TestDatabaseSettings.useExternal(System.getProperties());
    private static final PostgreSQLContainer POSTGRES = EXTERNAL_POSTGRES
            ? null : new PostgreSQLContainer("postgres:17-alpine");
    private static final String TEST_HMAC_KEY = randomKey();
    private static final String TEST_TOTP_KEY = randomKey();
    protected static final String ADMIN_CLIENT_SECRET = "test-admin-client-secret-0123456789-abcdef";
    protected static final String SOCIAL_CLIENT_SECRET = "test-social-client-secret-0123456789-abcde";
    protected static final String COMMUNITY_CLIENT_SECRET = "test-community-client-secret-0123456789-abc";
    protected static final String MESSAGING_CLIENT_SECRET = "test-messaging-client-secret-0123456789-ab";
    protected static final String LFP_CLIENT_SECRET = "test-lfp-client-secret-0123456789-abcdefgh";
    protected static final String LIBRARY_CLIENT_SECRET = "test-library-client-secret-0123456789-abcd";
    protected static final String HARDWARE_CLIENT_SECRET = "test-hardware-client-secret-0123456789-abc";
    protected static final String REVIEW_CLIENT_SECRET = "test-review-client-secret-0123456789-abcde";
    protected static final String GAME_CLIENT_SECRET = "test-game-client-secret-0123456789-abcdefgh";
    protected static final String MAIL_CLIENT_SECRET = "test-mail-client-secret-0123456789-abcdefgh";
    protected static final String RECOMMENDATION_CLIENT_SECRET = "test-recommendation-client-secret-012345678";
    protected static final String EVENT_CLIENT_SECRET = "test-event-client-secret-0123456789-abcdefgh";
    protected static final String CONTENT_CLIENT_SECRET = "test-content-client-secret-0123456789-abcdef";
    private static final int TEST_RSA_BITS = 3072;
    /** Her test çalıştırmasında üretilen imza anahtarı; repoda veya çıktıda gerçek anahtar yoktur. */
    protected static final KeyPair TEST_JWT_KEYS = rsaKeyPair();
    /** Silme hedeflerinin (user, mail) iç ucu; gerçek HTTP + servis token'ı yolu. Varsayılan yanıt 503 = onay yok. */
    protected static final ErasureTargetStub ERASURE_TARGETS = ErasureTargetStub.start();

    static {
        if (POSTGRES != null) {
            POSTGRES.start();
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private SecretCipher secretCipher;

    @Autowired
    private TotpCodes totpCodes;

    @Autowired
    private SessionService sessionService;

    protected MockMvc mockMvc;

    /**
     * Veritabanı bağlantısını, test anahtarlarını, servis istemcisi sırlarını ve elle tetiklenen işlerin ayarlarını
     * tanımlar.
     */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        }
        registry.add("AUTH_OTP_HMAC_KEY", () -> TEST_HMAC_KEY);
        // Silme worker'ı testlerde elle tetiklenir (deterministik); hedef servis listesi kısaltılır.
        registry.add("ltz.auth.deletion.worker-enabled", () -> "false");
        // Olay aktarıcısı da elle tetiklenir (deterministik); hedef listesi varsayılan boştur, olay testleri kendi hedefini açar.
        registry.add("ltz.auth.events.worker-enabled", () -> "false");
        // Bildirimin ilk denemesi commit sonrası yapılır; yeniden deneme işi yalnız kendi testinde açılır.
        registry.add("ltz.auth.notifications.worker-enabled", () -> "false");
        // Durum olayı onarımı da elle tetiklenir; arka plan işi testlerin olay satırlarını saymasını bozmamalı.
        registry.add("ltz.auth.events.reconcile.worker-enabled", () -> "false");
        // Temizlik de elle tetiklenir; arka plan çalıştırması testlerin verisini silmemeli.
        registry.add("ltz.auth.cleanup.enabled", () -> "false");
        // Süreli askı bitişi de elle tetiklenir; arka plan işi testlerde hesabı kendiliğinden açmamalı.
        registry.add("ltz.auth.suspension.worker-enabled", () -> "false");
        // Eşzamanlılık testleri kapasite değil tekillik doğrular; yüklü makinede Argon2 slot beklemesi 503 üretmesin.
        registry.add("ltz.auth.password-hashing.acquire-timeout", () -> "PT10S");
        registry.add("ltz.auth.deletion.targets", () -> "user,mail");
        registry.add("ltz.auth.deletion.service-urls.user", ERASURE_TARGETS::baseUrl);
        registry.add("ltz.auth.deletion.service-urls.mail", ERASURE_TARGETS::baseUrl);
        registry.add("ltz.auth.deletion.http-timeout", () -> "PT2S");
        // Üretim varsayılanı 14 gündür; mevcut silme testleri beklemesiz akışı sınar, bekleme davranışı ayrı testte zaman kaydırmayla.
        registry.add("ltz.auth.deletion.grace-period", () -> "PT0S");
        // Servis -> Auth iç uçları testleri: admin istemcisi etkin (test gizli anahtarı sabit, yalnız test).
        registry.add("ltz.auth.service-clients.clients.admin-service.secret", () -> ADMIN_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.mail-service.secret", () -> MAIL_CLIENT_SECRET);
        // Platform kapısı mekanizması: yalnız test istemcisine mail:notify hedefi (üretimde henüz hiçbir servise tanımlı değil).
        registry.add("ltz.auth.service-clients.clients.social-service.targets.mail-service", () -> "mail:notify");
        registry.add("ltz.auth.service-clients.clients.social-service.secret", () -> SOCIAL_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.community-service.secret", () -> COMMUNITY_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.messaging-service.secret", () -> MESSAGING_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.lfp-service.secret", () -> LFP_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.library-service.secret", () -> LIBRARY_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.hardware-service.secret", () -> HARDWARE_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.review-service.secret", () -> REVIEW_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.game-service.secret", () -> GAME_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.recommendation-service.secret", () -> RECOMMENDATION_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.event-service.secret", () -> EVENT_CLIENT_SECRET);
        registry.add("ltz.auth.service-clients.clients.content-service.secret", () -> CONTENT_CLIENT_SECRET);
        registry.add("AUTH_TOTP_ENCRYPTION_KEY", () -> TEST_TOTP_KEY);
        registry.add("AUTH_JWT_PRIVATE_KEY",
                () -> Base64.getEncoder().encodeToString(TEST_JWT_KEYS.getPrivate().getEncoded()));
    }

    /** Gerçek sunucudaki filtre sırası: istek kimliği, gövde sınırı, ardından Spring Security zinciri. */
    @BeforeEach
    void setUpMockMvc() {
        Filter requestId = context.getBean("requestIdFilter", FilterRegistrationBean.class).getFilter();
        Filter bodySizeLimit = context.getBean("requestBodySizeLimitFilter", FilterRegistrationBean.class).getFilter();
        Filter loginDevice = context.getBean("loginDeviceFilter", FilterRegistrationBean.class).getFilter();
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(requestId, bodySizeLimit, loginDevice)
                .apply(springSecurity())
                .build();
    }

    /** Kayıt API'si ile hesap açar ve e-posta doğrulanmış (ACTIVE) duruma getirir. */
    protected String registerActiveAccount(String email, String username) throws Exception {
        register(email, username, VALID_PASSWORD).andExpect(status().isAccepted());
        jdbc.update("update accounts set status = 'ACTIVE', email_verified_at = now() where email_normalized = lower(?)",
                email);
        return email;
    }

    /** Rol yoksa oluşturur ve hesaba atar. */
    protected void grantRole(UUID accountId, String roleCode) {
        jdbc.update("insert into roles (id, code) values (gen_random_uuid(), ?) on conflict (code) do nothing", roleCode);
        jdbc.update("insert into account_roles (account_id, role_id) select ?, id from roles where code = ?",
                accountId, roleCode);
    }

    /**
     * Uygulamanın gerçek CookieCsrfTokenRepository'si ile double-submit: aynı değer cookie ve başlıkta.
     * (spring-security-test'in csrf() yardımcısı depoyu tüm context için değiştirdiğinden kullanılmaz.)
     */
    protected static RequestPostProcessor xsrf() {
        String token = UUID.randomUUID().toString();
        return request -> {
            Cookie[] existing = request.getCookies() == null ? new Cookie[0] : request.getCookies();
            Cookie[] cookies = Arrays.copyOf(existing, existing.length + 1);
            cookies[existing.length] = new Cookie(CSRF_COOKIE, token);
            request.setCookies(cookies);
            request.addHeader(CSRF_HEADER, token);
            return request;
        };
    }

    /** Hesaba doğrudan ACTIVE bir TOTP kaydı ekler (2FA kurulum akışı bu testlerin konusu değildir). */
    protected void enableTotp(UUID accountId) {
        var secret = secretCipher.encrypt(totpCodes.newSecret(), accountId);
        jdbc.update("insert into totp_credentials (account_id, secret_ciphertext, secret_nonce, key_version, status, "
                + "created_at, activated_at) values (?, ?, ?, ?, 'ACTIVE', now(), now())", accountId,
                secret.ciphertext(), secret.nonce(), secret.keyVersion());
    }

    /** Hesabın etkin TOTP sırrından o anki geçerli kodu üretir. */
    protected String currentTotpCode(UUID accountId) {
        var row = jdbc.queryForMap(
                "select secret_ciphertext, secret_nonce, key_version from totp_credentials where account_id = ?", accountId);
        byte[] secret = secretCipher.decrypt(new SecretCipher.EncryptedSecret((byte[]) row.get("secret_ciphertext"),
                (byte[]) row.get("secret_nonce"), ((Number) row.get("key_version")).shortValue()), accountId);
        return totpCodes.codeAt(secret, totpCodes.stepAt(java.time.Instant.now()));
    }

    /** Gerçek token üreticisiyle verilmiş, belirtilen rolleri taşıyan geçerli oturumun Authorization başlığı. */
    protected String bearerFor(UUID accountId) {
        return "Bearer " + sessionService.start(accountId, List.of(AuthMethod.PWD)).accessToken();
    }

    /** CSRF ile giriş isteği gönderir. */
    protected ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post(AuthApiPaths.LOGIN).with(xsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifier":"%s","password":"%s"}
                        """.formatted(identifier, password)));
    }

    /** Başarılı girişin cookie'leri (access + refresh). */
    protected SessionCookiePair loginSession(String identifier) throws Exception {
        MvcResult result = login(identifier, VALID_PASSWORD).andExpect(status().isOk()).andReturn();
        return SessionCookiePair.from(result);
    }

    /** Refresh çereziyle oturum yenileme isteği gönderir. */
    protected ResultActions refresh(Cookie refreshCookie) throws Exception {
        return mockMvc.perform(post(AuthApiPaths.SESSION_REFRESH).cookie(refreshCookie).with(xsrf()));
    }

    /** Girişte dönen erişim ve yenileme çerezleri. */
    public record SessionCookiePair(Cookie access, Cookie refresh) {

        /** Yanıttaki iki oturum çerezini alır. */
        public static SessionCookiePair from(MvcResult result) {
            return new SessionCookiePair(result.getResponse().getCookie(ACCESS_COOKIE),
                    result.getResponse().getCookie(REFRESH_COOKIE));
        }
    }

    /** Testin JWT imza anahtar çiftini üretir. */
    private static KeyPair rsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(TEST_RSA_BITS);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Test verisini benzersiz yapan 12 karakterlik ek. */
    protected static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    /** Benzersiz test e-posta adresi. */
    protected static String uniqueEmail() {
        return "player." + uniqueSuffix() + "@example.test";
    }

    /** Benzersiz test kullanıcı adı. */
    protected static String uniqueUsername() {
        return "p_" + uniqueSuffix();
    }

    /** Verilen yola JSON gövdeli POST gönderir. */
    protected ResultActions postJson(String path, String json) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Kayıt isteği gönderir. */
    protected ResultActions register(String email, String username, String password) throws Exception {
        return postJson(AuthApiPaths.REGISTER, """
                {"email":"%s","username":"%s","password":"%s"}
                """.formatted(email, username, password));
    }

    /** Parola ile kayıt olan hesabın e-posta doğrulaması: kayıttaki parola kanıt olarak gönderilir. */
    protected ResultActions confirm(String email, String code) throws Exception {
        return confirmWithPassword(email, code, VALID_PASSWORD);
    }

    /** E-posta doğrulama kodunu verilen parolayla onaylar. */
    protected ResultActions confirmWithPassword(String email, String code, String password) throws Exception {
        return postJson(AuthApiPaths.EMAIL_VERIFICATION_CONFIRM, """
                {"email":"%s","code":"%s","password":"%s"}
                """.formatted(email, code, password));
    }

    /** E-posta doğrulama kodunu parola yerine doğrulama kanıtıyla onaylar. */
    protected ResultActions confirmWithProof(String email, String code, String proof) throws Exception {
        return postJson(AuthApiPaths.EMAIL_VERIFICATION_CONFIRM, """
                {"email":"%s","code":"%s","verificationProof":"%s"}
                """.formatted(email, code, proof));
    }

    /** Parola veya kanıt göndermeden onay dener. */
    protected ResultActions confirmWithoutProof(String email, String code) throws Exception {
        return postJson(AuthApiPaths.EMAIL_VERIFICATION_CONFIRM, """
                {"email":"%s","code":"%s"}
                """.formatted(email, code));
    }

    /** Doğrulama kodunun yeniden gönderilmesini ister. */
    protected ResultActions resend(String email) throws Exception {
        return postJson(AuthApiPaths.EMAIL_VERIFICATION_RESEND, """
                {"email":"%s"}
                """.formatted(email));
    }

    /** E-posta adresinden hesap kimliğini bulur. */
    protected UUID accountId(String email) {
        return jdbc.queryForObject("select id from accounts where email_normalized = lower(?)", UUID.class, email);
    }

    /** Bu e-posta ile kayıtlı hesap sayısı. */
    protected int accountCount(String email) {
        return jdbc.queryForObject("select count(*) from accounts where email_normalized = lower(?)",
                Integer.class, email);
    }

    /** Hesabın durumu. */
    protected String accountStatus(String email) {
        return jdbc.queryForObject("select status from accounts where email_normalized = lower(?)",
                String.class, email);
    }

    /** Hesap için belirtilen türde güvenlik olayı sayısı. */
    protected int securityEventCount(UUID accountId, String type) {
        return jdbc.queryForObject("select count(*) from security_events where account_id = ? and type = ?",
                Integer.class, accountId, type);
    }

    /** Bekleme/süre testleri için kod zamanlarını geriye kaydırır (uygulama saati gerçek kalır). */
    protected void shiftCodesBack(UUID accountId, String interval) {
        jdbc.update("update email_verification_codes set created_at = created_at - cast(? as interval), "
                + "expires_at = expires_at - cast(? as interval) where account_id = ?", interval, interval, accountId);
    }

    /** Rastgele 32 baytlık Base64 anahtar üretir. */
    private static String randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
