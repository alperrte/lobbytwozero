# Auth Service — Akış Özeti

Kodu ilk kez okuyanlar için: servis ne yapar, istek nereden girer, hangi sınıflardan geçer.
Başka servisten Auth'a bağlanma ayrıntıları [AUTH_REHBERI.md](AUTH_REHBERI.md) içindedir.

## 1. Servis ne yapar?

Kimliğin tek kaynağıdır: hesap, parola, oturum, token, rol, iki aşamalı doğrulama (2FA), Google/Steam girişi ve hesap silme.
Profil (ad, avatar, gizlilik) User Service'tedir; e-postayı Mail Service gönderir.

Kod: `backend/services/auth-service/src/main/java/com/ltz/auth`

| Paket | İçerik |
| --- | --- |
| `api` | Uç noktalar (`controller`), istek/yanıt nesneleri; yollar `AuthApiPaths` içinde |
| `application` | İş kuralları (`service`), dış dünyaya açılan arayüzler (`port`) |
| `domain` | Varlıklar ve durum kuralları (`Account`, `AuthSession`, `RefreshToken`) |
| `infrastructure` | Güvenlik, ayarlar, veritabanı, dış servis istemcileri |

## 2. Giriş noktaları

| İş | Uç (`/api/v1/auth` altında) | Controller → servis |
| --- | --- | --- |
| Kayıt | `POST /register` | `RegistrationController` → `RegistrationService` |
| E-posta doğrulama | `/email-verification/confirm`, `/resend` | `EmailVerificationController` → `EmailVerificationService` |
| Giriş, 2FA adımı | `/login`, `/login/2fa` | `LoginController` → `LoginService`, `TwoFactorService` |
| Yenileme, çıkış | `/session/refresh`, `/logout`, `/logout-all` | `SessionController` → `SessionService` |
| Parola | `/password/change`, `/forgot`, `/reset` | `PasswordController` → `PasswordService` |
| Google / Steam | `/oauth/...` | `ExternalLoginController`, `ExternalIdentityLinkController` |
| Hesap silme | `/account/deletion/...` | `AccountDeletionController` → `AccountDeletionService` |
| Açık anahtar | `GET /.well-known/jwks.json` | `JwksController` |
| Servisler arası | `/internal/v1/...` | `ServiceTokenController`, `InternalAccountAdministrationController` |

## 3. Ana akışlar

### 3.1 Kayıt ve e-posta doğrulama

1. `RegistrationService.register`: kullanıcı adı küfür içeriyor mu (`Profanity`, `USERNAME_NOT_ALLOWED`), alınmış mı, parola kurala uyuyor mu (`PasswordPolicy`); parola Argon2id ile özetlenir. Steam ve Google ile kayıtta kullanıcı adı seçilirken aynı küfür denetimi yapılır; var olan hesapların adlarına dokunulmaz.
2. Tek veritabanı işleminde `PENDING` durumunda hesap ve doğrulama kodu oluşur; kod işlemden sonra postaya verilir.
3. E-posta zaten kayıtlıysa yanıt başarılı kayıtla aynıdır (e-postanın sistemde olup olmadığı sızmaz). Kullanıcı adı herkese açık olduğu için "alınmış" denir.
4. `EmailVerificationService.confirm`: kodun yanında parola (Steam ile kayıtta Steam kanıtı) da istenir; doğruysa hesap `ACTIVE` olur.

Kod 10 dakika geçerlidir, en fazla 5 deneme hakkı vardır.

### 3.2 Giriş

`LoginService.login` sırası:

1. `AttemptThrottleService`: deneme sayacı (15 dakikada 5 hata, 15 dakika kilit).
2. Kullanıcı e-posta ya da kullanıcı adıyla bulunur.
3. Parola karşılaştırılır. Hesap yoksa sahte bir özetle yine karşılaştırılır; yanıt süresi hesabın varlığını belli etmez.
4. Hesap durumu `ACTIVE` değilse reddedilir.
5. 2FA açıksa oturum açılmaz, "challenge" döner; kod `/login/2fa` ile `TwoFactorService.completeLogin`'e gider.
6. `SessionService.start` oturumu açar; `SessionCookies` token'ları `HttpOnly` çerez olarak yazar.

### 3.3 Token ve oturum

| Token | Ömür | Ne için |
| --- | --- | --- |
| Access token (JWT, RS256 imzalı) | 60 saniye | Her istekte kimlik |
| Refresh token (rastgele değer, DB'de yalnız özeti) | 7 gün; oturum en fazla 30 gün | Yeni access token almak |

- Diğer servisler imzayı JWKS'teki açık anahtarla kendileri doğrular; her istekte Auth'a sormaz.
- Refresh token tek kullanımlıktır: `SessionService.refresh` eskisini kapatıp yenisini verir.
- Eski token 10 saniye içinde tekrar gelirse (çift sekme) istek `REFRESH_CONFLICT` alır. Daha sonra gelirse çalınmış sayılır ve oturum tümüyle iptal edilir.
- Auth kendi uçlarında iptal edilmiş oturumu hemen reddeder (`SessionStateValidator`); diğer servislerde token en geç ömrü dolunca geçersizleşir.

### 3.4 Parola sıfırlama

1. `requestReset`: e-posta kayıtlı olsun olmasın aynı yanıt ve aynı asgari süre.
2. Kayıtlıysa 30 dakikalık, tek kullanımlık bağlantı gönderilir.
3. `resetPassword`: parola değişir, **tüm oturumlar ve cihaz anahtarları iptal edilir**, güvenlik bildirimi gider.

### 3.5 Hesap silme

1. Kullanıcı silme ister, e-postadaki bağlantı ve kullanıcı adıyla onaylar.
2. Hesap `DELETION_REQUESTED` olur; 14 gün içinde `cancelDeletion` ile vazgeçilebilir.
3. Süre dolunca `AccountDeletionWorker` → `AccountDeletionCoordinator`: Auth'taki kişisel veriler hemen anonimleştirilir, her servise silme çağrısı yapılır, hata alınan servis artan aralıklarla yeniden denenir.
4. Tüm servisler onaylayınca Auth'ta kalan kayıtlar temizlenir.

2FA açık ya da Google/Steam bağlı hesaplar doğrudan silemez; yöneticiye talep açar, silme onayla yürür.

### 3.6 Olaylar (outbox)

Hesap açılınca, durum veya e-posta değişince olay, **aynı veritabanı işleminde** `AuthEvent` tablosuna yazılır (`AuthEventPublisher`).
`AuthEventWorker` → `AuthEventRelay` sonradan alıcıya gönderir. Böylece alıcı kapalıyken olay kaybolmaz. Güvenlik bildirim e-postaları aynı yöntemle gider (`SecurityNotificationRelay`).

## 4. Güvenlik nerede?

| Konu | Sınıf |
| --- | --- |
| Hangi uç açık, hangisi korumalı (tanımsız her şey kapalı), CSRF | `SecurityConfig` |
| Parola özeti (Argon2id, eşzamanlılık sınırlı) | `BoundedPasswordEncoder` |
| Deneme sınırı | `AttemptThrottleService` |
| 2FA sırlarının şifrelenmesi (AES-256-GCM) | `SecretCipher` |
| Güvenlik olay kaydı | `SecurityEventRecorder` |
| Servisler arası token | `ServiceTokenIssuer`, `ServiceClientTokenService` |

## 5. Sorulabilecek sorular

**Neden access token 60 saniye?** İptal edilen oturum diğer servislerde en fazla o kadar geçerli kalsın diye; yenileme refresh token ile sessizce yapılır.

**Neden token `localStorage`'da değil?** Sayfaya sızan bir script okuyabilirdi; `HttpOnly` çerez JavaScript'e kapalıdır. Çerez otomatik gittiği için ayrıca CSRF koruması vardır.

**Neden RS256?** Özel anahtar yalnız Auth'tadır; diğer servisler açık anahtarla doğrular ama token üretemez.

**Neden Argon2id?** Bellek ve zaman maliyeti yüksek olduğu için sızan özetleri kaba kuvvetle çözmek pahalıdır.

**Kilitleme başkasının hesabını kilitlemek için kullanılamaz mı?** Kısmen evet; bu yüzden kilit kalıcı değil, 15 dakikalıktır.

## 6. Veritabanı ve testler

- Migration'lar: `src/main/resources/db/migration/V61`–`V70` (hesap ve rol, oturum, dış kimlik, silme ve outbox, hesap türü, yaş doğrulama, cihazlar, bildirim kuyruğu).
- Testler Testcontainers ile gerçek PostgreSQL kullanır, Docker açık olmalıdır:
  `mvn -B -f backend/pom.xml -pl services/auth-service clean verify`
