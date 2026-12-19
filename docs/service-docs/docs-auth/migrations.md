# Auth Service migration açıklamaları

Konum: `backend/services/auth-service/src/main/resources/db/migration/`. Numara aralığı: V61–V70; **aralık dolu**, boş numara
yok. Yeni bir migration gerekirse numara uydurulmaz, önce ekip kararı alınır (bkz. `docs/decisions/migrations.md`).

Açıklamalar SQL dosyalarına değil buraya yazılır: uygulanmış bir migration'da yorum değiştirmek bile Flyway checksum'ını bozar ve
servis açılmaz. SQL dosyalarında zaten bulunan yorumlar da aynı nedenle olduğu gibi bırakılır.

## Özet

| Sürüm | Dosya | Ne yapar |
| --- | --- | --- |
| V61 | `accounts_roles_and_audit` | Hesap, rol ve denetim kaydı tablolarını kurar; beş kanonik rolü ekler |
| V62 | `sessions_and_credentials` | Oturum, deneme sayacı, e-posta kodu, parola sıfırlama, iki adımlı doğrulama ve cihaz tabloları |
| V63 | `external_identities` | Steam ve Google kimlik bağı, giriş ve bağlama akışları |
| V64 | `account_deletion_and_event_outbox` | Hesap silme (token, talep, görev) ve diğer servislere olay kuyruğu |
| V65 | `account_tiers` | Kayıt yöntemi kolonu ve silme destek talepleri |
| V66 | `age_verification` | 18 yaş beyanının sonucu |
| V67 | `age_verification_admin_revocation` | Yaş doğrulamasının yönetici tarafından geri alınma kaydı |
| V68 | `known_devices` | Tanınan tarayıcılar ("yeni cihazdan giriş" bildirimi) |
| V69 | `account_status_changed_at` | Hesap durumunun son değiştiği an |
| V70 | `create_auth_notification_outbox` | Güvenlik bildirimi kuyruğu |

Token, kod ve gizli anahtarların kendisi saklanmaz, yalnız özetleri tutulur; geri okunması gereken TOTP sırrı ve bildirim
alıcısı AES-256-GCM ile şifrelidir. "Cascade" yazan tablolarda hesap satırı silinince kayıt da silinir.

## Güncel tablolar

### `accounts` — hesap (V61, V65, V69)

| Kolon | Anlamı |
| --- | --- |
| `id` | Hesap kimliği; diğer servisler `user_id` olarak bunu kullanır |
| `email`, `email_normalized` | Adres ve küçük harfli kopyası; ikisi birlikte dolu ya da boş (Steam hesabı e-postasız açılabilir) |
| `username`, `username_normalized` | Kullanıcı adı ve benzersiz küçük harfli kopyası |
| `password_hash` | Parola özeti; yalnız sağlayıcıyla açılan hesapta boş |
| `status` | `PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `BANNED`, `DISABLED`, `DELETION_REQUESTED`, `DELETED` |
| `email_verified_at` | Adresin doğrulandığı an |
| `token_version` | Artınca eski token'lar geçersiz kalır |
| `suspended_until` | Süreli askının bitişi; boşsa süresiz ya da askıda değil |
| `registration_method` | `PASSWORD`, `GOOGLE`, `STEAM`; sonradan değişmez, hesap türü buradan hesaplanır |
| `status_changed_at` | Durumun son değiştiği an; diğer servislere giden durum olayında kullanılır |
| `created_at`, `updated_at`, `version` | Kayıt zamanları ve iyimser kilit sürümü |

### Roller ve denetim (V61)

| Tablo | Anlamı |
| --- | --- |
| `roles` | Beş rol: `PLAYER`, `CONTENT_CREATOR`, `GAME_DEVELOPER`, `MODERATOR`, `ADMIN` |
| `account_roles` | Hesabın rolleri, veren ve verilme zamanı (cascade) |
| `security_events` | Güvenlik olayının türü, hesabı, istek kimliği ve zamanı; parola, kod, e-posta tutulmaz |
| `account_status_history` | Durum değişikliği: kim, neden, neyden neye (cascade) |
| `account_role_history` | Rol verme ve alma kaydı: kim, neden (cascade) |

### Oturum ve deneme sınırı (V62)

| Tablo | Anlamı |
| --- | --- |
| `auth_sessions` | Oturum (JWT `sid`): giriş yöntemleri, bitiş, iptal zamanı ve nedeni (cascade) |
| `refresh_tokens` | Oturumun yenileme token'ı özetleri; `rotated_at` dolu olanın tekrar kullanımı yakalanır |
| `attempt_throttles` | Kimlik bilgisinin HMAC özetine göre başarısız deneme sayacı ve kilit; hesap olmasa da tutulur |

### E-posta kodları ve parola sıfırlama (V62)

| Tablo | Anlamı |
| --- | --- |
| `email_verification_codes` | 6 haneli kod özeti; amaç `EMAIL_VERIFICATION`, `EMAIL_CHANGE`, `PASSWORD_SET`. Değişiklikte yeni adres burada bekler. Hesap ve amaç başına tek aktif kod (cascade) |
| `password_reset_tokens` | Tek kullanımlık sıfırlama bağlantısı özeti; hesap başına tek aktif (cascade) |

### İki adımlı doğrulama ve cihazlar (V62, V68)

| Tablo | Anlamı |
| --- | --- |
| `totp_credentials` | Şifreli TOTP sırrı, anahtar sürümü, `PENDING` ya da `ACTIVE`, son kullanılan zaman adımı (cascade) |
| `recovery_codes` | Kurtarma kodu özetleri ve kullanım zamanı (cascade) |
| `mfa_challenges` | İlk faktörü geçen girişin ikinci faktör (`LOGIN`) ya da zorunlu kurulum (`ENROLLMENT`) beklemesi (cascade) |
| `device_credentials` | Masaüstü cihaz kimliği: etiket, gizli anahtar özeti, durum, bitiş, iptal nedeni (cascade) |
| `known_devices` | Tanınan tarayıcı çerezinin özeti, ilk ve son görülme, bildirim zamanı; IP ve konum tutulmaz (cascade) |

### Harici giriş (V63)

| Tablo | Anlamı |
| --- | --- |
| `external_identities` | Hesaba bağlı SteamID64 ya da Google `sub`; e-posta eşleşmesiyle birleştirme yapılmaz (cascade) |
| `oauth_flows` | Tek kullanımlık giriş `state` özeti |
| `oauth_link_flows` | Oturumlu kullanıcının bağlama akışı; hedef hesap akışa yazılır (cascade) |
| `openid_nonces` | Steam yanıtının ikinci kez kullanılmasını engeller |
| `steam_registrations` | Doğrulanmış SteamID için kısa ömürlü token: kayıt ya da e-posta doğrulama kanıtı |
| `google_registrations` | Kullanıcı adı seçilene kadar bekleyen Google kimliği ve e-postası; hesap henüz açılmaz |

### Hesap silme (V64, V65)

| Tablo | Anlamı |
| --- | --- |
| `account_deletion_tokens` | E-postayla gönderilen silme onay token'ı özeti (cascade) |
| `account_deletion_requests` | Silme talebi; `scheduled_for` anına kadar geri alınabilir. Hesap satırı anonimleştirilip kaldığı için cascade değil |
| `account_deletion_tasks` | Her servis için silme görevi; servis onaylayınca `CONFIRMED` |
| `account_deletion_support_requests` | Kendi başına silemeyen hesabın yöneticiye açtığı talep ve kararı (cascade) |

### Yaş doğrulaması (V66, V67)

`account_age_verifications`: hesap başına tek satır; doğum tarihi saklanmaz (cascade). `revoked_at` boşsa doğrulanmıştır.
`revoked_by` `SELF` ya da `ADMIN` olur; yönetici geri almasında `revoked_by_account_id` ve `revoke_reason` zorunludur.

### Giden kuyruklar (V64, V70)

| Tablo | Anlamı |
| --- | --- |
| `auth_event_outbox` | Diğer servislere gidecek olay, hedef başına bir satır; iş değişikliğiyle aynı işlemde yazılır, kişisel veri taşımaz |
| `auth_notification_outbox` | Gönderilecek güvenlik bildirimi; alıcı adresi şifreli, teslim edilince satır silinir |
