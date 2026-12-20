package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.ltz.auth.domain.enums.AccountStatus;
import com.ltz.auth.domain.enums.RoleCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Kullanıcı hesabı. Durum ve güvenlik alanları yalnız buradaki metotlarla değişir (setter yoktur). */
@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {

    /**
     * Hesabın nasıl açıldığı; sonradan değişmez (parola belirlemek veya sağlayıcı bağlamak yöntemi değiştirmez). İç tiptir:
     * Hardware'in kapalı derleme kümesi bu sınıfı tek başına derler, küme dışı yeni tip eklenemez
     * ({@code ConsumerSourceCompilationTest}).
     */
    public enum RegistrationMethod {
        PASSWORD,
        GOOGLE,
        STEAM;

        /** Doğrudan sağlayıcıyla (parolasız) açılan hesap mı. */
        public boolean isExternal() {
            return this != PASSWORD;
        }
    }

    public static final int EMAIL_MAX_LENGTH = 254;
    private static final String DELETED_EMAIL_PREFIX = "deleted-";
    private static final String DELETED_EMAIL_DOMAIN = "@deleted.invalid";
    private static final String DELETED_USERNAME_PREFIX = "d_";
    private static final int DELETED_USERNAME_ID_LENGTH = 12;
    public static final int USERNAME_MIN_LENGTH = 3;
    public static final int USERNAME_MAX_LENGTH = 20;
    /** Görünen biçim korunur; tekillik küçük harfe çevrilmiş biçim üzerinden sağlanır. */
    public static final String USERNAME_PATTERN =
            "^[A-Za-z0-9_]{" + USERNAME_MIN_LENGTH + "," + USERNAME_MAX_LENGTH + "}$";
    /** Uzunluk UTF-16 karakteri olarak ölçülür; parola içeriği dönüştürülmez veya normalize edilmez. */
    public static final int PASSWORD_MIN_LENGTH = 8;
    public static final int PASSWORD_MAX_LENGTH = 128;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Boş olabilir: yalnız SteamID ile açılan hesabın e-postası yoktur (sahte adres üretilmez). */
    @Column(length = EMAIL_MAX_LENGTH)
    private String email;

    @Column(name = "email_normalized", length = EMAIL_MAX_LENGTH)
    private String emailNormalized;

    @Column(nullable = false, length = USERNAME_MAX_LENGTH)
    private String username;

    @Column(name = "username_normalized", nullable = false, length = USERNAME_MAX_LENGTH)
    private String usernameNormalized;

    @Getter(AccessLevel.NONE)
    @Column(name = "password_hash")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AccountStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** Süreli askının bitişi; yalnız SUSPENDED hesapta dolu olabilir (veritabanı kısıtı da zorlar). Null: süresiz. */
    @Column(name = "suspended_until")
    private Instant suspendedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Durumun son değiştiği an (kayıttaki ilk durum dahil). {@code updatedAt}'ten farkı: yalnız durum geçişi ilerletir.
     * Null: kolondan önceki satır ya da eski sürüm örneğinin yazdığı satır.
     */
    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    /** Artırıldığında hesabın önceki tüm oturumları ve access token'ları geçersiz sayılır (JWT "ver"). */
    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    // İyimser kilit: aynı satıra eşzamanlı yazmada ikinci işlem hata alır.
    @Version
    private long version;

    /** Hesabın nasıl açıldığı; sonradan değişmez. Hesap türü (A/B/C) buradan ve 2FA/sağlayıcı durumundan hesaplanır. */
    @Enumerated(EnumType.STRING)
    @Column(name = "registration_method", nullable = false, updatable = false, length = 16)
    private RegistrationMethod registrationMethod = RegistrationMethod.PASSWORD;

    @Getter(AccessLevel.NONE)
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "account_roles",
            joinColumns = @JoinColumn(name = "account_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();

    /** E-posta doğrulaması bekleyen, parolalı yeni hesap. */
    public static Account registerPending(String email, String username, String passwordHash,
                                          Role initialRole, Instant now) {
        Account account = new Account();
        account.email = email.strip();
        account.emailNormalized = normalizeEmail(email);
        account.username = username;
        account.usernameNormalized = normalizeUsername(username);
        account.passwordHash = passwordHash;
        account.moveTo(AccountStatus.PENDING_VERIFICATION, now);
        account.createdAt = now;
        account.updatedAt = now;
        account.roles.add(initialRole);
        return account;
    }

    /** Sağlayıcının doğruladığı e-postayla (Google) açılan, parolasız ve doğrudan ACTIVE hesap. */
    public static Account registerVerifiedExternal(String email, String username, Role initialRole, Instant now) {
        Account account = registerPending(email, username, null, initialRole, now);
        account.registrationMethod = RegistrationMethod.GOOGLE;
        account.markEmailVerified(now);
        return account;
    }

    /**
     * Doğrulanmış SteamID64 ile açılan, e-postasız, parolasız ve doğrudan ACTIVE hesap. E-posta gerektiren işlemler
     * (parola sıfırlama, bildirim, silme onayı) bu hesapta yoktur; e-posta sonradan eklenip doğrulatılabilir.
     */
    public static Account registerSteam(String username, Role initialRole, Instant now) {
        Account account = new Account();
        account.registrationMethod = RegistrationMethod.STEAM;
        account.username = username;
        account.usernameNormalized = normalizeUsername(username);
        account.moveTo(AccountStatus.ACTIVE, now);
        account.createdAt = now;
        account.updatedAt = now;
        account.roles.add(initialRole);
        return account;
    }

    /** Hesabın e-postası var mı. */
    public boolean hasEmail() {
        return email != null;
    }

    /**
     * Fiili silme aşaması: kişisel alanlar geri döndürülemez biçimde anonimleştirilir. Hesap iskeleti (kimlik) diğer
     * servislerin REF bütünlüğü ve denetim kayıtları için kalır.
     */
    public void anonymize(Instant now) {
        anonymizeIdentity(now);
        moveTo(AccountStatus.DELETED, now);
    }

    /**
     * Bekleme süresi bitti: kişisel kimlik alanları hemen geri döndürülemez biçimde anonimleştirilir; durum
     * DELETION_REQUESTED kalır (servisler onaylayana kadar "silindi" denmez). Roller de düşer.
     */
    public void anonymizeIdentity(Instant now) {
        String compactId = id.toString().replace("-", "");
        email = DELETED_EMAIL_PREFIX + id + DELETED_EMAIL_DOMAIN;
        emailNormalized = email;
        username = DELETED_USERNAME_PREFIX + compactId.substring(0, DELETED_USERNAME_ID_LENGTH);
        usernameNormalized = username;
        passwordHash = null;
        emailVerifiedAt = null;
        roles.clear();
        invalidateAllTokens(now);
    }

    /** Kişisel kimlik alanları anonimleştirilmiş mi. */
    public boolean isIdentityAnonymized() {
        return email != null && email.endsWith(DELETED_EMAIL_DOMAIN);
    }

    /** Silme onaylandı: hesap kapanır, önceki tüm token'lar düşer; bekleme süresi bitince kimlik anonimleştirilir. */
    public void requestDeletion(Instant now) {
        moveTo(AccountStatus.DELETION_REQUESTED, now);
        invalidateAllTokens(now);
    }

    /** Bekleme süresi içinde vazgeçildi: hesap yeniden ACTIVE olur, önceki token'lar geçersiz kalır. */
    public void cancelDeletion(Instant now) {
        if (status != AccountStatus.DELETION_REQUESTED || isIdentityAnonymized()) {
            throw new IllegalStateException("Only a pending, not yet anonymized deletion can be cancelled");
        }
        moveTo(AccountStatus.ACTIVE, now);
        invalidateAllTokens(now);
    }

    /** E-postayı karşılaştırma biçimine getirir (kırpılmış, küçük harf). */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /** Kullanıcı adını karşılaştırma biçimine getirir (kırpılmış, küçük harf). */
    public static String normalizeUsername(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }

    /** Hesap e-posta doğrulaması bekliyor mu. */
    public boolean isPendingVerification() {
        return status == AccountStatus.PENDING_VERIFICATION;
    }

    /** Durum geçerliliği çağıranda (AccountStatus.canTransitionTo) denetlenir; ACTIVE'den çıkış eski token'ları düşürür. */
    public void changeStatus(AccountStatus target, Instant now) {
        changeStatus(target, now, null);
    }

    /**
     * Durum değiştirir. {@code suspendedUntil} yalnız SUSPENDED hedefinde anlamlıdır (null: süresiz askı); başka hedefte
     * önceki askı bitişi temizlenir.
     */
    public void changeStatus(AccountStatus target, Instant now, Instant suspendedUntil) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException("Status transition is not allowed");
        }
        if (suspendedUntil != null && target != AccountStatus.SUSPENDED) {
            throw new IllegalArgumentException("A suspension end is only valid for SUSPENDED");
        }
        this.suspendedUntil = target == AccountStatus.SUSPENDED ? suspendedUntil : null;
        moveTo(target, now);
        updatedAt = now;
        if (target != AccountStatus.ACTIVE) {
            tokenVersion++;
        }
    }

    /** Rol değişikliği eski rolleri taşıyan token'ları düşürür (token sürümü artar). */
    public void grantRole(Role role, Instant now) {
        roles.add(role);
        invalidateAllTokens(now);
    }

    /** Rolü hesaptan alır; eski token'lar geçersiz olur. */
    public void revokeRole(RoleCode code, Instant now) {
        roles.removeIf(role -> role.getCode() == code);
        invalidateAllTokens(now);
    }

    /** Hesap ACTIVE mi. */
    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    /** Harici kimlikle (Faz 3) açılan hesapta parola yoktur. */
    public Optional<String> passwordHash() {
        return Optional.ofNullable(passwordHash);
    }

    /** Hesabın rol kodları. */
    public Set<RoleCode> roleCodes() {
        return roles.stream().map(Role::getCode).collect(Collectors.toUnmodifiableSet());
    }

    /** Yeni adres doğrulandı: adres değişir, önceki token'lar düşer (e-posta kurtarma kanalıdır). */
    public void changeEmail(String newEmail, Instant now) {
        email = newEmail.strip();
        emailNormalized = normalizeEmail(newEmail);
        emailVerifiedAt = now;
        invalidateAllTokens(now);
    }

    /** Parola değişince önceki tüm access token'lar da geçersiz olur (token sürümü artar). */
    public void changePassword(String newPasswordHash, Instant now) {
        passwordHash = newPasswordHash;
        invalidateAllTokens(now);
    }

    /** Token sürümünü artırır; önceki oturum ve token'lar geçersiz olur. */
    public void invalidateAllTokens(Instant now) {
        tokenVersion++;
        updatedAt = now;
    }

    /** Bekleyen hesabı ACTIVE yapar ve e-posta doğrulama anını yazar. */
    public void markEmailVerified(Instant now) {
        if (!isPendingVerification()) {
            throw new IllegalStateException("Only pending accounts can be verified");
        }
        moveTo(AccountStatus.ACTIVE, now);
        emailVerifiedAt = now;
        updatedAt = now;
    }

    /** Durumu ve değişim anını birlikte yazar; durum yalnız buradan değişir. */
    private void moveTo(AccountStatus target, Instant now) {
        status = target;
        statusChangedAt = now;
    }
}
