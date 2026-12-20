package com.ltz.auth.infrastructure.config;

import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import com.ltz.auth.infrastructure.security.TokenClaims;

/**
 * Servis istemcilerini açılışta denetler: kimlik biçimi, en az 32 karakterlik gizli anahtar ve bilinen kapsamlar.
 * Zayıf veya tanımsız kapsamlı bir istemci servisi açtırmaz (sessizce gevşek çalışmaktansa durur). Hata mesajları
 * gizli anahtarı içermez.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ServiceClientProperties.class)
public class ServiceClientConfig {

    /** Recommendation, öneri rızası açık aday oyuncuları User'dan okur (REC-13); hesaba bağlı kapsamdır. */
    public static final String CANDIDATES_READ_SCOPE = "candidates:read";
    /** Auth'un iç uçlarının tanıdığı kapsamlar; istemciye bunların dışında kapsam verilemez. */
    public static final Set<String> ALLOWED_SCOPES = Set.of(
            TokenClaims.ACCOUNT_READ_SCOPE, TokenClaims.ACCOUNT_STATUS_WRITE_SCOPE, TokenClaims.ACCOUNT_ROLE_WRITE_SCOPE,
            TokenClaims.ACCOUNT_CONTACT_READ_SCOPE);
    /** Başka servislere ({@code aud=<servis>-service}) verilebilen kapsamlar; hedef servis token'ı kendi JWKS doğrulamasıyla kabul eder. */
    public static final Set<String> ALLOWED_TARGET_SCOPES = Set.of(CANDIDATES_READ_SCOPE, TokenClaims.USERS_STATUS_READ_SCOPE,
            TokenClaims.EVENTS_INGEST_SCOPE, TokenClaims.BLOCKS_CHECK_SCOPE, TokenClaims.PRIVACY_READ_SCOPE,
            TokenClaims.SIGNALS_READ_SCOPE, TokenClaims.RATING_SUMMARIES_READ_SCOPE, TokenClaims.DEVICES_VERIFY_SCOPE,
            TokenClaims.GAME_REFERENCES_READ_SCOPE, TokenClaims.PERFORMANCE_SUMMARY_READ_SCOPE,
            TokenClaims.PERFORMANCE_REFERENCE_READ_SCOPE,
            TokenClaims.GAME_IDENTITY_PREPARE_SCOPE, TokenClaims.GAME_IDENTITY_FINALIZE_SCOPE,
            TokenClaims.GAME_IDENTITY_READ_SCOPE, TokenClaims.GAME_IDENTITY_DECISION_READ_SCOPE,
            TokenClaims.MAIL_NOTIFY_SCOPE);
    /**
     * Tek hesabı ilgilendiren kapsamlar (kişisel veri okuma, cihaz doğrulama): token yalnız istekte verilen tek hesap için
     * ({@code account_id}) ve o hesap ACTIVE ise verilir. Bir hedefin kapsamları ya hep hesaba bağlıdır ya hiç
     * (token'ın anlamı karışmasın).
     */
    public static final Set<String> ACCOUNT_BOUND_TARGET_SCOPES = Set.of(CANDIDATES_READ_SCOPE,
            TokenClaims.SIGNALS_READ_SCOPE, TokenClaims.DEVICES_VERIFY_SCOPE,
            TokenClaims.PERFORMANCE_SUMMARY_READ_SCOPE, TokenClaims.PERFORMANCE_REFERENCE_READ_SCOPE);
    static final int MIN_SECRET_LENGTH = 32;
    private static final Pattern CLIENT_ID = Pattern.compile("^[a-z0-9-]{1,32}$");
    private static final Pattern TARGET_AUDIENCE = Pattern.compile("^[a-z0-9-]{1,24}" + TokenClaims.SERVICE_AUDIENCE_SUFFIX + "$");

    /** Tüm servis istemcisi tanımlarını açılışta denetler. */
    ServiceClientConfig(ServiceClientProperties properties) {
        properties.clients().forEach(ServiceClientConfig::validate);
    }

    /** Tek istemcinin kimliğini, gizli anahtarını ve kapsamlarını denetler. */
    private static void validate(String clientId, ServiceClientProperties.Client client) {
        String property = "ltz.auth.service-clients.clients." + clientId;
        if (!CLIENT_ID.matcher(clientId).matches()) {
            throw new IllegalStateException("Service client id must match " + CLIENT_ID.pattern());
        }
        if (client == null || !client.enabled()) {
            return;
        }
        if (client.secret().strip().length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(property + ".secret must be at least " + MIN_SECRET_LENGTH + " characters");
        }
        if (client.scopes().isEmpty() && client.targets().isEmpty()) {
            throw new IllegalStateException(property + " needs scopes or targets");
        }
        if (!ALLOWED_SCOPES.containsAll(client.scopes())) {
            throw new IllegalStateException(property + ".scopes must be a subset of " + ALLOWED_SCOPES);
        }
        client.targets().forEach((audience, granted) -> validateTarget(property, audience, granted));
    }

    /** Hedef adını ve hedefe verilen kapsamları denetler. */
    private static void validateTarget(String property, String audience, Set<String> granted) {
        if (!TARGET_AUDIENCE.matcher(audience).matches() || TokenClaims.AUTH_SERVICE_AUDIENCE.equals(audience)) {
            throw new IllegalStateException(property + ".targets key must be another service audience like community-service");
        }
        if (granted.isEmpty() || !ALLOWED_TARGET_SCOPES.containsAll(granted)) {
            throw new IllegalStateException(
                    property + ".targets." + audience + " must be a non-empty subset of " + ALLOWED_TARGET_SCOPES);
        }
        if (isAccountBound(granted) && !ACCOUNT_BOUND_TARGET_SCOPES.containsAll(granted)) {
            throw new IllegalStateException(
                    property + ".targets." + audience + " must not mix account-bound and unbound scopes");
        }
    }

    /** Kapsamlardan biri hesaba bağlıysa token tek hesaba bağlanır (açılış denetimi karışımı engeller). */
    public static boolean isAccountBound(Set<String> scopes) {
        return scopes.stream().anyMatch(ACCOUNT_BOUND_TARGET_SCOPES::contains);
    }
}
