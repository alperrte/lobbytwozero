# LTZ — API Kataloğu

> Son güncelleme: 2026-11-05
> Bu dosya projedeki **tüm API'lerin tek kaydıdır**. Bir endpoint planlandığında, eklendiğinde, değiştiğinde veya kaldırıldığında, aynı değişiklikte buraya kendi servisinin başlığı altında yazılır.
> İlgili belgeler: [architecture.md](architecture.md) (gateway ve servisler arası iletişim), [SECURITY.md](SECURITY.md) (yetkilendirme, ProblemDetail), [web-rules.md](web-rules.md) (frontend tüketimi).

---

## 1. Kurallar

1. Her endpoint, sahibi olan servisin `## <SERVİS>` başlığı altında `### <SERVİS> — <Kısa ad>` alt başlığıyla yazılır. Şablon §2'dedir.
2. Herkes yalnız **kendi servisinin** bölümünü düzenler. Başka servisin API'sini tüketiyorsan o kaydı değiştirme. Sahibine bildir veya kaydın `Tüketici servisler` satırına eklenmesini iste.
3. Endpoint kodu yazılmadan önce kayıt `PLANNED` olarak açılabilir. Kod tamamlandığında aynı değişiklikte `Durum` ve `Test Durumu` güncellenir.
4. Path'ler gateway formatındadır: `/api/v1/<servis>/...`. Servis içi (gateway'den geçmeyen) endpoint'ler `/internal/...` ile yazılır ve `Yetkilendirme: Internal` olarak işaretlenir.
5. Örnek JSON'larda gerçek kişisel veri, token, parola veya gizli değer bulunmaz.
6. Hata gövdeleri `ProblemDetail` (RFC 9457) formatındadır. Yalnız durum kodu ve anlamı listelenir.
7. Sözleşmeyi bozan değişiklikte (alan silme, tip değiştirme, path değiştirme) tüketici servislerin sahipleri bilgilendirilir. Eski kayıt `DEPRECATED` olarak bırakılır.

**Durum değerleri:** `PLANNED` · `IN PROGRESS` · `IMPLEMENTED` · `DEPRECATED`
**Test Durumu değerleri:** `NOT IMPLEMENTED` · `UNIT` · `INTEGRATION` · `UNIT + INTEGRATION` · `E2E`
**Yetkilendirme değerleri:** `Public` · `Authenticated` · `Owner` (yalnız kaynağın sahibi) · `Admin` · `Internal` (yalnız servisler arası)

---

## 2. Şablon

Yeni kayıt açarken bu bloğu kopyala. Kullanılmayan isteğe bağlı bölümleri (Query Parameters, Request Body vb.) sil.

````markdown
### <SERVİS> — <Kısa ad>

Durum: PLANNED
Sorumlu: <İsim>
Tüketici servisler: <Frontend, X Service, ... veya ->

#### Endpoint
<METHOD> /api/v1/<servis>/<yol>

#### Yetkilendirme
<Public | Authenticated | Owner | Admin | Internal>

#### Path Parameters
- <ad>: <tip>, <zorunlu/opsiyonel>

#### Query Parameters
- <ad>: <tip>, <zorunlu/opsiyonel>, <varsayılan / sınır>

#### Request Body
```json
{
  "alan": "tip / açıklama"
}
```

#### Response — <durum kodu>
```json
{
  "alan": "tip / açıklama"
}
```

#### Hata Durumları
- 400: <neden>
- 401: <neden>
- 403: <neden>
- 404: <neden>
- 409: <neden>
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
<API Gateway üzerinden /api/v1/... veya ->

Diğer mikroservisler:
<RestClient ile doğrudan bağlantı / outbox event / ->

#### Test Durumu
NOT IMPLEMENTED
````

### Örnek kayıt

Bu bir biçim örneğidir, gerçek bir kayıt değildir. Gerçek kayıt §3'teki GAME başlığına yazılır.

```markdown
### GAME — Oyun Detayı

Durum: PLANNED
Sorumlu: Hamza
Tüketici servisler: Library, Review, Recommendation

#### Endpoint
GET /api/v1/game/{gameId}

#### Yetkilendirme
Public

#### Path Parameters
- gameId: UUID, zorunlu

#### Response — 200
{
  "id": "UUID",
  "title": "Oyun adı",
  "description": "Oyun açıklaması",
  "status": "ACTIVE"
}

#### Hata Durumları
- 400: Geçersiz gameId
- 404: Oyun bulunamadı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/game/{gameId}

Diğer mikroservisler:
Game Service'e RestClient üzerinden doğrudan bağlantı.

#### Test Durumu
NOT IMPLEMENTED
```

---

## 3. Servisler

Kayıtlar eklendikçe her başlığın altındaki "Kayıt yok" satırı silinir.

## AUTH

Sorumlu: Kerem · Gateway: `/api/v1/auth/**` · Görevler: AUTH-

Ortak kurallar (aşağıdaki üç uç için):
- Bu uçlar dışındaki her yol, fail-closed güvenlik zinciri nedeniyle kimliksiz istekte `401`, kimlikli istekte `403` döner (Faz 2'de korumalı uçlar açıkça tanımlanacak). Açık olan diğer tek uç `GET /actuator/health`.
- İstek gövdesi en fazla 8 KB'tır; aşan istek `413`, bilinmeyen alan (ör. `role`, `status`) içeren istek `400` alır.
- Hata gövdesi `ProblemDetail` + `code` alanıdır; doğrulama hatalarında `errors: [{field, code}]` döner, gönderilen değer geri yansıtılmaz.
- Yanıtlar e-postanın kayıtlı olup olmadığını ve e-postanın gerçekten gönderildiğini açıklamaz (hesap numaralandırma koruması).

### AUTH — Kayıt ol

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/register

#### Yetkilendirme
Public

#### Request Body
```json
{
  "email": "string, zorunlu, geçerli e-posta, en fazla 254 karakter (büyük/küçük harf duyarsız tekil)",
  "username": "string, zorunlu, ^[A-Za-z0-9_]{3,20}$ (büyük/küçük harf duyarsız tekil, görünen biçim korunur)",
  "password": "string, zorunlu, 8-128 karakter; en az bir büyük harf, küçük harf, rakam ve özel karakter (harf, rakam ve boşluk dışı); içeriği dönüştürülmez; yaygın/tahmin edilebilir parola reddedilir (WEAK_PASSWORD)"
}
```

#### Response — 202
```json
{
  "nextStep": "VERIFY_EMAIL"
}
```
E-posta zaten kayıtlıysa da aynı yanıt döner; yeni hesap açılmaz. Hesap `PENDING_VERIFICATION` durumunda ve yalnız `PLAYER` rolüyle oluşur.

#### Hata Durumları
- 400: Doğrulama hatası (`VALIDATION_FAILED`), zayıf parola (`WEAK_PASSWORD`: yaygın parola listesi, tekrar/ardışık desen, kullanıcı adı veya e-posta yerel kısmını içerme, servis adı), küfür içeren kullanıcı adı (`USERNAME_NOT_ALLOWED`, 2026-12-14: Türkçe/İngilizce kelime listesi, kelime bazlı; LFP ilan filtresiyle aynı liste; hesap açılmaz) veya okunamayan/bilinmeyen alan içeren gövde (`MALFORMED_REQUEST`)
- 409: Kullanıcı adı kullanımda (`USERNAME_TAKEN`)
- 413: İstek gövdesi çok büyük (`PAYLOAD_TOO_LARGE`)
- 503: Parola hash kapasitesi geçici olarak dolu (`SERVICE_BUSY`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/register

Diğer mikroservisler:
Doğrulama kodu `VerificationCodeMailPort` üzerinden iletilir (aşağıdaki "Giden sözleşme taslakları", MAIL-01).
- Development (`dev` profili): Mailpit'e SMTP ile iletilir (Compose profili `dev-mail`, arayüz `http://127.0.0.1:8025`). Mailpit dışarıya e-posta göndermez; production teslimi sayılmaz.
- Production: `ltz.auth.mail.adapter=mail-service` (`HttpMailServiceAdapter`, hesap silme ayarlarındaki `mail` adresi) — **IMPLEMENTED** (2026-10-31, Mailpit ile uçtan uca doğrulandı, 2026-10-31). `prod` profili bu adaptör olmadan açılışta bilerek başlamaz (fail-fast).
- Teslim başarısızsa kod `DELIVERY_FAILED` olarak geçersiz kılınır; yanıt hiçbir durumda gönderim iddia etmez.

#### Test Durumu
UNIT + INTEGRATION

### AUTH — E-posta doğrulama kodunu onayla

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/email-verification/confirm

#### Yetkilendirme
Public

#### Request Body
```json
{
  "email": "string, zorunlu, geçerli e-posta",
  "code": "string, zorunlu, ^[0-9]{6}$ (başında 0 olabilir)",
  "password": "string, parola ile kayıt olan hesaplar için ZORUNLU (kayıttaki parola; kayıt sahibi kanıtı)",
  "verificationProof": "string, Steam ile kayıt olan hesaplar için ZORUNLU (steam/complete yanıtı veya callback fragment'i)"
}
```

#### Response — 204
Gövde yok. Hesap `ACTIVE` olur, `email_verified_at` yazılır, kod tek kullanımlık olarak tüketilir. Bu uç token veya oturum üretmez.

#### Hesap ön-ele-geçirme koruması (SEC-01)
Kod tek başına yetmez: e-posta sahibi olmayan biri bir e-postayla kendi kimlik bilgisiyle kayıt açıp kurbana doğrulama kodu gönderilmesini sağlayabilir. Bu yüzden onay, **kaydı yapan tarafın kanıtını** da ister: parola (parola ile kayıt) veya tek kullanımlık, SteamID'ye bağlı `verificationProof` (Steam kaydı). Kanıt yanlış/eksikse kod denemesi tüketilmez ve yanıt diğer hatalarla aynıdır. Mevcut hesabın kimlik bilgisi hiçbir akışta üzerine yazılmaz.

#### Hata Durumları
- 400: Kod geçersiz, süresi dolmuş, kullanılmış, deneme hakkı bitmiş, kayıt sahibi kanıtı (parola/`verificationProof`) eksik veya yanlış ya da e-posta bilinmiyor/zaten doğrulanmış (`VERIFICATION_FAILED`, tüm nedenler için aynı yanıt); doğrulama hatası (`VALIDATION_FAILED`)
- 413: İstek gövdesi çok büyük
- 500: Beklenmeyen sunucu hatası

Kod 10 dakika geçerlidir; kod başına en fazla 5 deneme yapılır (deneme sonuçtan bağımsız sayılır).

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/email-verification/confirm

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Doğrulama kodunu yeniden gönder

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/email-verification/resend

#### Yetkilendirme
Public

#### Request Body
```json
{
  "email": "string, zorunlu, geçerli e-posta"
}
```

#### Response — 202
```json
{
  "nextStep": "VERIFY_EMAIL"
}
```
Bilinmeyen, zaten doğrulanmış veya sınıra takılmış hesap için de aynı yanıt döner. Bekleyen hesapta önceki aktif kod geçersiz kılınır ve **yeni** kod üretilir. Bekleme süresi 60 saniye, son 24 saatte en fazla 5 kod.

#### Hata Durumları
- 400: Doğrulama hatası (`VALIDATION_FAILED`)
- 413: İstek gövdesi çok büyük
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/email-verification/resend

Diğer mikroservisler:
Mail Service (MAIL-01) — production `mail-service` adaptörü **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31); development varsayılanı Mailpit (bkz. Kayıt ol → Bağlantı).

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Oturum ortak kuralları (Faz 2)

- Token'lar yalnız HttpOnly cookie'dedir, gövdede dönmez: `__Host-ltz_access` (Secure, SameSite=Lax, Path=/), `__Secure-ltz_refresh` (Secure, SameSite=Strict, Path=/api/v1/auth/session). Production'da Secure kapatılamaz.
- **CSRF:** Aşağıdaki POST uçları `X-XSRF-TOKEN` başlığı ister; değer `__Host-XSRF-TOKEN` cookie'sinden okunur (`GET /api/v1/auth/csrf` ile üretilir). `Authorization: Bearer` başlığı taşıyan istekler (tarayıcı dışı istemci) muaftır. Eksik/yanlış token: `403 CSRF_TOKEN_INVALID`.
- **Access token (JWT, RS256):** `iss`, `sub` (hesap UUID), `aud=ltz-api`, `iat`, `nbf`, `exp` (varsayılan 60 sn; `JWT_ACCESS_TTL_SECONDS`, 1–15 dk), `jti`, `sid` (oturum), `ver` (token sürümü), `roles`, `amr`; başlık `typ=at+jwt`, `kid`. Diğer servisler imzayı JWKS ile doğrular. Auth uçlarında oturum/hesap durumu her istekte denetlenir (anında iptal); diğer servislerde iptal gecikmesi D3 kararına bağlıdır.
- Kimliksiz istek `401 UNAUTHENTICATED` (+ `WWW-Authenticate: Bearer`), izinsiz `403 FORBIDDEN`. Parola/2FA denemeleri: 15 dakikada 5 hata → `429 TOO_MANY_ATTEMPTS` + `Retry-After`. **Giriş kilidi hesap bazlıdır:** e-posta, kullanıcı adı ve büyük/küçük harf farkı aynı hesap sayacını paylaşır (5 hata toplam); bilinmeyen kimlikte yalnız kimlik anahtarı sayılır ve aynı eşikte aynı `429` döner (hesap varlığı sızmaz). Başarılı giriş sayacı sıfırlar.
- **Oturum ipucu çerezi:** `__Host-ltz_session=1` (Secure, SameSite=Lax, Path=/, **HttpOnly değil**; yerel http'de öneksiz `ltz_session`). Değer taşımaz (kimlik/token yok), yenileme çerezi ömründe yaşar, her yenilemede yeniden yazılır, çıkışta silinir. Arayüz bu çerez yokken `/me` ve `/session/refresh` isteklerini hiç atmaz; yetki kararı yine yalnız sunucudadır.
- **Cihaz çerezi (yeni cihaz bildirimi, V68):** `__Host-ltz_device` (HttpOnly, Secure, SameSite=Lax, Path=/, 365 gün; yerel http'de öneksiz `ltz_device`). Yalnız giriş uçlarında (`/login/**`, `/oauth/**`) verilir ve her girişte yenilenir; değer 43 karakterlik rastgele bir belirteçtir (kimlik taşımaz). Sunucu yalnız SHA-256 özetini `known_devices` tablosunda hesap başına saklar (en çok 20, en eski budanır); IP, User-Agent ve konum SAKLANMAZ. Başarılı oturum açılışında çerez hesabın tanıdığı cihazlardan değilse hesabın e-postasına `SUSPICIOUS_LOGIN` bildirimi gider. Hesabın hiç tanıdığı cihaz yoksa (ilk giriş) ve son 24 saatte bu türden mail gittiyse gönderilmez. Çerez silinirse ya da başka tarayıcıdan girilirse yeni cihaz sayılır.

### AUTH — Giriş

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/login

#### Yetkilendirme
Public (CSRF gerekli)

#### Request Body
```json
{
  "identifier": "string, zorunlu, e-posta veya kullanıcı adı",
  "password": "string, zorunlu, en fazla 128 karakter"
}
```

#### Response — 200
```json
{ "status": "AUTHENTICATED", "accessTokenExpiresAt": "ISO-8601" }
```
Oturum cookie'leri yazılır. TOTP etkinse cookie yazılmaz ve şu döner:
```json
{ "status": "MFA_REQUIRED", "challengeId": "opaque string", "challengeExpiresAt": "ISO-8601" }
```

#### Hata Durumları
- 400: Doğrulama hatası
- 401: Kimlik veya parola hatalı (`INVALID_CREDENTIALS`, hesap var/yok ayrımı yapılmaz)
- 403: Parola doğru ama hesap kullanılamaz (`EMAIL_NOT_VERIFIED`, `ACCOUNT_SUSPENDED`, `ACCOUNT_BANNED`, `ACCOUNT_UNAVAILABLE`); 2FA zorunlu rolde TOTP yok (`TWO_FACTOR_ENROLLMENT_REQUIRED`); CSRF
- 429: Çok fazla deneme (`TOO_MANY_ATTEMPTS`, `Retry-After`)
- 503: Parola hash kapasitesi dolu (`SERVICE_BUSY`)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/login

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Giriş ikinci adımı (2FA)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/login/2fa

#### Yetkilendirme
Public (CSRF gerekli; geçerli `challengeId` şart)

#### Request Body
```json
{
  "challengeId": "string, zorunlu",
  "code": "string, ^[0-9]{6}$ (TOTP) — recoveryCode ile birlikte gönderilemez",
  "recoveryCode": "string, XXXXX-XXXXX (tek kullanımlık)"
}
```

#### Response — 200
```json
{ "status": "AUTHENTICATED", "accessTokenExpiresAt": "ISO-8601" }
```

#### Hata Durumları
- 400: Doğrulama hatası (iki faktör birden veya hiçbiri)
- 401: Kod/kurtarma kodu geçersiz, tekrar kullanılmış, challenge süresi dolmuş veya 5 deneme aşılmış (`MFA_FAILED`)
- 429: Hesap bazlı deneme sınırı

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/login/2fa

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Oturum uçları

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/session/refresh — refresh cookie ile yeni access + refresh (rotation)
- POST /api/v1/auth/session/logout — bu cihazdaki oturumu kapatır, cookie'leri siler (idempotent)
- POST /api/v1/auth/session/logout-all — tüm oturumları kapatır, eski access token'ları geçersiz kılar
- GET /api/v1/auth/csrf — CSRF cookie'sini üretir (`204`)
- GET /api/v1/auth/me — girişli kullanıcının kim olduğunu döner (SPA oturum yoklaması). Alanlar: `accountId, roles, authMethods, accessTokenExpiresAt` + hesap türü görünümü `passwordSet, providers[], totpEnabled, registrationMethod (PASSWORD|GOOGLE|STEAM), accountTier (A|B|C), trusted` + `adultVerified` (boolean; yaş doğrulamasının veritabanındaki güncel sonucu; doğum tarihi, yaş ya da doğrulama zamanı dönmez). Tür saklanmaz, her seferinde hesaplanır: **C** = doğrudan Google/Steam ile kayıt; **B** = normal kayıt + (TOTP açık veya Google/Steam bağlı); **A** = normal kayıt, ikisi de yok. `trusted = tier != A`. Access token da aynı bilgiyi `tier` ve `trusted` claim'leriyle taşır (tür yenilemede ≤60 sn gecikmeyle güncellenir). Kaynak servisler kısıtlı işlemde `trusted=false` ise `403 STEP_UP_REQUIRED` dönebilir.

#### Yetkilendirme
refresh/logout: Public (refresh cookie + CSRF) · logout-all: Authenticated (+ CSRF) · csrf: Public · me: Authenticated (access cookie veya Bearer; GET olduğu için CSRF istemez)

#### Response
- refresh — 200: `{ "status": "AUTHENTICATED", "accessTokenExpiresAt": "ISO-8601" }`
- logout, logout-all — 204
- me — 200: `{ "accountId": "UUID", "roles": ["PLAYER", ...], "authMethods": ["pwd", ...], "accessTokenExpiresAt": "ISO-8601" }`. `Cache-Control: no-store`. E-posta, kullanıcı adı, hesap durumu, `sid` ve `ver` **dönmez** (profil User Service'tedir). `roles` yalnız arayüzü (menü vb.) şekillendirmek içindir; yetki kararı her serviste token'dan yeniden verilir.

#### Hata Durumları
- 401 (`me`): Token yok (misafir), süresi dolmuş, oturum iptal edilmiş ya da hesap aktif değil. İstemci `POST /session/refresh` dener; o da 401 verirse kullanıcı misafirdir.
- 401: Refresh token yok, geçersiz, süresi dolmuş, oturum iptal edilmiş veya hesap aktif değil (`SESSION_INVALID`; cookie'ler silinir). Daha önce döndürülmüş token 10 sn'den sonra yeniden gelirse oturum ailesi tümüyle iptal edilir.
- 403: CSRF
- 409: Aynı refresh token ile eşzamanlı yenileme (`REFRESH_CONFLICT`); oturum korunur, istemci tek refresh isteği yürütüp isteği tekrarlar.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/session/**, /api/v1/auth/csrf ve /api/v1/auth/me

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### AUTH — JWKS

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Tüm backend servisleri (access token doğrulama)

#### Endpoint
GET /api/v1/auth/.well-known/jwks.json

#### Yetkilendirme
Public

#### Response — 200
```json
{ "keys": [ { "kty": "RSA", "use": "sig", "alg": "RS256", "kid": "string", "n": "string", "e": "AQAB" } ] }
```
Yalnız açık anahtar alanları döner.

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
`${AUTH_SERVICE_URL}/api/v1/auth/.well-known/jwks.json` (RestClient / resource server jwk-set-uri). Doğrulamada `iss`, `aud=ltz-api`, `exp`, `typ=at+jwt` ve yalnız RS256 zorunludur.

#### Test Durumu
INTEGRATION

### AUTH — Zorunlu 2FA kurulumu (Steam hesapları)

Durum: IMPLEMENTED (2026-11-05, karar: Kerem). Üretimde açık; yerel dev'de kapalı (`ltz.auth.two-factor.require-for-steam-accounts`, `application.properties` / `application-dev.properties`; yeni ENV yok).
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Kural
**KALDIRILDI (2026-11-10):** Steam hesabı için zorunlu TOTP kurulumu artık yoktur; Steam girişi doğrudan oturum açar. Aşağıdaki akış yalnız ADMIN/MODERATOR gibi 2FA zorunlu roller için geçerlidir. (Eski metin:) Steam kimliği bağlı bir hesap, TOTP etkin değilken **oturum alamaz**. Parola veya Steam girişi parolayı/kimliği doğruladıktan sonra token yerine kısa ömürlü (`AUTH_MFA_CHALLENGE_TTL`, varsayılan 5 dk), tek kullanımlık bir **kurulum challenge'ı** döner. Kurulum bitince oturum açılır. TOTP etkinse olağan ikinci faktör akışı (`/login/2fa`) çalışır. TOTP kapatma yalnız zorunlu rolü olan hesapta engellidir (`403 TWO_FACTOR_REQUIRED_FOR_ROLE`).

#### Giriş yanıtları

> **Güncel davranış (2026-12-20):** Parola girişi şu anda `MFA_ENROLLMENT_REQUIRED` döndürmüyor; 2FA zorunlu rolde TOTP yoksa `403 TWO_FACTOR_ENROLLMENT_REQUIRED` döner. Rol, hesapta TOTP açılmadan verilemez (`409`). `enrollment` uçları durur ama kurulum challenge'ı üreten bir akış yoktur; kaldırma ya da yeniden bağlama kararı açık.
- Parola girişi (`POST /login`): `200 { "status": "MFA_ENROLLMENT_REQUIRED", "challengeId", "challengeExpiresAt" }`, çerez yazılmaz.
- Harici giriş dönüşü: `#status=mfa_enrollment_required&challenge=<id>`, çerez yazılmaz.

#### Endpoint
- POST /api/v1/auth/login/2fa/enrollment/start `{ "challengeId" }` → `200 { "secret", "otpauthUri" }` (TOTP gizli anahtarı yalnız bu yanıtta; yeniden çağrılırsa bekleyen anahtar yenilenir)
- POST /api/v1/auth/login/2fa/enrollment/complete `{ "challengeId", "code" }` → `200 { "status": "AUTHENTICATED", "accessTokenExpiresAt", "recoveryCodes": [...] }`; oturum HttpOnly çerezlerle açılır, gövdede token yoktur; kurtarma kodları yalnız bu yanıtta görünür

#### Yetkilendirme
Public (oturum yok); yetki kaynağı kurulum challenge'ıdır. `/login/2fa` ile aynı CSRF kuralı. Kurulum challenge'ı `/login/2fa` adımında, giriş challenge'ı kurulum uçlarında **geçersizdir** (amaç sütunu ayırır).

#### Hata Durumları
- 400: `INVALID_TWO_FACTOR_CODE` (yanlış kod; deneme challenge ve hesap bazında sınırlı, `AUTH_2FA_MAX_ATTEMPTS`)
- 401: `MFA_FAILED` (challenge bilinmiyor, süresi dolmuş, tüketilmiş veya deneme hakkı bitmiş)
- 409: `TWO_FACTOR_ALREADY_ENABLED` (`start`, aynı anda başka yoldan kurulmuşsa)

#### Test Durumu
INTEGRATION (`SteamTwoFactorEnrollmentTest`, 8 test)

### AUTH — TOTP yönetimi

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/2fa/totp/setup — yeni (PENDING) secret; yanıt: `{ "secret": "Base32", "otpauthUri": "otpauth://totp/..." }` (yalnız bir kez gösterilir)
- POST /api/v1/auth/2fa/totp/activate — `{ "code": "123456" }`; yanıt: `{ "recoveryCodes": ["XXXXX-XXXXX", ...10] }` (yalnız bir kez)
- POST /api/v1/auth/2fa/totp/disable — `{ "password": "...", "code": "123456" }` veya `recoveryCode`; yanıt 204

#### Yetkilendirme
Authenticated (+ CSRF). Hesap kimliği yalnız token'dan alınır.

#### Hata Durumları
- 400: Kod geçersiz (`INVALID_TWO_FACTOR_CODE`) veya doğrulama hatası
- 401: Kimliksiz; disable'da parola hatalı (`INVALID_CREDENTIALS`)
- 403: `ADMIN`/`MODERATOR` rolünde kapatma (`TWO_FACTOR_REQUIRED_FOR_ROLE`); CSRF
- 409: Zaten etkin (`TWO_FACTOR_ALREADY_ENABLED`), bekleyen kurulum yok (`TWO_FACTOR_NOT_PENDING`), etkin değil (`TWO_FACTOR_NOT_ENABLED`)
- 429: Deneme sınırı

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/2fa/totp/**

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Harici giriş (Steam ve Google)

Durum: IMPLEMENTED (gerçek sağlayıcıyla uçtan uca doğrulanmadı — Google client bilgileri `.env`'de yok)
Sorumlu: Kerem
Tüketici servisler: Frontend (tarayıcı gezinmesi)

#### Endpoint
- GET /api/v1/auth/oauth/google/start — Google'a yönlendirir (`302`): Authorization Code + PKCE S256, `state`, `nonce`
- GET /api/v1/auth/oauth/google/callback?code&state — Google dönüşü
- GET /api/v1/auth/oauth/steam/start — Steam OpenID 2.0'a yönlendirir (`302`)
- GET /api/v1/auth/oauth/steam/callback?state&openid.* — Steam dönüşü
- POST /api/v1/auth/oauth/google/complete — ilk Google girişinde kullanıcı adı seçerek hesabı tamamlar: `{ "registrationToken", "username" }` → `200` giriş yanıtı (`{ "status": "AUTHENTICATED" }` + oturum cookie'leri, ya da `MFA_REQUIRED` / `MFA_ENROLLMENT_REQUIRED` + `challengeId`). E-posta ve `sub` istemciden alınmaz; sunucudaki Google kaydından gelir. Bilinmeyen alan `400`.
- POST /api/v1/auth/oauth/steam/complete — ilk Steam girişinde kullanıcı adı seçerek hesabı tamamlar: `{ "registrationToken", "username" }` → aynı giriş yanıtı. Hesap **e-postasız** ve `ACTIVE` açılır (Steam e-posta vermez, sahte adres üretilmez). MFA kuralları (Steam hesabı için zorunlu TOTP kurulumu dahil) parola girişiyle aynıdır.

#### Yetkilendirme
Public. Callback'ler, start'ın yazdığı HttpOnly `__Host-ltz_oauth` state cookie'si ile eşleşen, tek kullanımlık `state` ister (login CSRF koruması). `google/complete` ve `steam/complete` tek kullanımlık kayıt token'ına dayanır ama oturum açıp cookie yazdığı için **CSRF korumalıdır** (`X-XSRF-TOKEN`, double-submit).

#### Sonuç iletimi
Start ve callback `302` döner. Callback sonucu yapılandırmadaki SABİT frontend adresine (`FRONTEND_PUBLIC_URL/auth/callback`) URL **fragment**'i ile iletilir; istemciden yönlendirme adresi alınmaz.
- `#status=authenticated` — oturum cookie'leri yazıldı
- `#status=mfa_required&challenge=<id>` — TOTP etkin; `POST /login/2fa` ile tamamlanır, cookie yazılmaz
- `#status=registration_required&provider=google|steam&token=<t>` — sağlayıcıda doğrulanmış ama LTZ'de kaydı olmayan kimlik; hesap AÇILMAMIŞTIR. Kullanıcı adı seçilip ilgili `…/complete` çağrılır. Token 15 dk geçerli, tek kullanımlıktır (yalnız özet saklanır).
- `#status=email_verification_required&proof=<t>` — yalnız Steam, SteamID e-postası henüz doğrulanmamış hesaba bağlı; `proof` ile `email-verification/confirm` çağrılır (cookie yazılmaz)
- `#error=<KOD>` — `EXTERNAL_AUTH_FAILED` (state/imza/nonce/aud/iss/replay/sağlayıcı hatası; ayrıntı verilmez), `EXTERNAL_EMAIL_UNVERIFIED`, `ACCOUNT_LINK_REQUIRED`, `EMAIL_NOT_VERIFIED`, `ACCOUNT_SUSPENDED`, `ACCOUNT_BANNED`, `ACCOUNT_UNAVAILABLE`, `TWO_FACTOR_ENROLLMENT_REQUIRED`, `PROVIDER_NOT_CONFIGURED`

#### Güvenlik kuralları
- **Eşleştirme:** yalnız sağlayıcının değişmez kimliğiyle (Steam: doğrulanmış SteamID64, Google: `sub`). E-posta eşleşmesiyle hesaplar **birleştirilmez**; kayıtlı e-postayla gelen yeni Google kimliği `ACCOUNT_LINK_REQUIRED` alır; bağlama yalnız oturum açıkken `…/google/link/start` ile yapılır (aşağıda).
- **Google:** `id_token` Google JWKS ile RS256 doğrulanır; `iss`, `aud=client_id`, `exp/iat`, `nonce`, `sub` zorunlu. Yeni hesap yalnız `email_verified=true` ve e-posta kayıtsızsa, kullanıcı adı seçilince açılır (ACTIVE, parolasız, `PLAYER`; e-posta Google'dan, doğrulanmış). Seçim yapılana kadar hesap yoktur. Eski otomatik adlı (`g_…`) hesaplar etkilenmez. PKCE verifier ve nonce state'ten sunucu anahtarıyla türetilir.
- **Steam:** `ns`, `mode=id_res`, `op_endpoint`, `return_to` (state dahil birebir), `claimed_id` (steamcommunity.com + 17 haneli ID) = `identity`, `openid.signed` kapsamı, `response_nonce` zaman penceresi (5 dk) ve tek kullanım, ardından Steam'e `check_authentication`. Çoğaltılmış `openid.*` alanları reddedilir. Yeni Steam hesabı kullanıcı adı seçilince, e-postasız ve `ACTIVE` açılır; e-posta alınmaz ve doğrulama beklenmez. E-posta gerektiren işlemler e-postasız hesapta `409 ACCOUNT_EMAIL_REQUIRED` döner (hesap silme onayı, parola belirleme kodu); bildirim gönderilmez. Kullanıcı sonradan e-posta ekleyebilir: `POST /email/change` parolasız hesapta yalnız TOTP/kurtarma koduyla yeniden doğrular, yeni adres koduyla doğrulanır. Eski (e-postayla açılmış, doğrulanmamış) Steam hesapları `email_verification_required` akışıyla çalışmaya devam eder.
- Harici giriş 2FA'yı atlatmaz: TOTP etkinse challenge, `ADMIN`/`MODERATOR` için TOTP yoksa oturum verilmez. Oturumun `amr` değeri `fed` içerir.
- `GOOGLE_CLIENT_ID/SECRET` boşsa Google girişi kapalıdır (`503 PROVIDER_NOT_CONFIGURED`). Production'da tüm adresler `https` olmalıdır (aksi halde servis başlamaz).

#### Hata Durumları
- 400: `…/complete` doğrulama hatası (geçersiz kullanıcı adı, bilinmeyen alan), küfür içeren kullanıcı adı (`USERNAME_NOT_ALLOWED`, 2026-12-14; token tüketilmez, başka adla devam edilir) veya `REGISTRATION_TOKEN_INVALID`
- 403: `…/complete` CSRF başlığı yok
- 409: `…/complete` kullanıcı adı çakışması (`USERNAME_TAKEN`; token tüketilmez, başka adla devam edilir) veya e-posta bu arada kayıtlı hale geldi (`ACCOUNT_LINK_REQUIRED`)
- 503: Google yapılandırılmamış (`start`)

#### Bağlantı
Frontend:
Tarayıcı bağlantısı ile API Gateway üzerinden /api/v1/auth/oauth/** (Google'da kayıtlı redirect URI: `<AUTH_PUBLIC_BASE_URL>/api/v1/auth/oauth/google/callback`)

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (sağlayıcılar yerel sahte sunucularla; gerçek Google/Steam ile denenmedi)

### AUTH — Steam ve Google bağlama (oturumdaki hesap)

Durum: IMPLEMENTED (gerçek Steam ile uçtan uca doğrulanmadı; yerel sahte sağlayıcı ve duman testi)
Sorumlu: Kerem
Tüketici servisler: Frontend (tarayıcı gezinmesi), User Service (olay)

#### Endpoint
- POST /api/v1/auth/oauth/steam/link/start — yeniden doğrulayıp bağlama akışını başlatır → `200 { "redirectUrl": "<Steam OpenID adresi>" }`, `Cache-Control: no-store`; tek kullanımlık `state` HttpOnly `__Host-ltz_oauth` çerezine yazılır. Tarayıcı `redirectUrl`'e gönderilir.
- GET /api/v1/auth/oauth/steam/link/callback?state&openid.* — Steam dönüşü (tarayıcı gezinmesi)
- POST /api/v1/auth/oauth/google/link/start — yeniden doğrulayıp Google bağlama akışını başlatır (Authorization Code + PKCE S256, `nonce`) → `200 { "redirectUrl": "<Google yetkilendirme adresi>" }`, `Cache-Control: no-store`; tek kullanımlık `state` HttpOnly `__Host-ltz_oauth` çerezine yazılır. `redirect_uri` `…/api/v1/auth/oauth/google/link/callback` olur ve Google istemcisinin yetkili yönlendirme adreslerine **ayrıca eklenmelidir**.
- GET /api/v1/auth/oauth/google/link/callback?code&state — Google dönüşü (tarayıcı gezinmesi)
- **Kaldırma ucu yoktur** (2026-11-05 kararı): bağlanan Steam/Google kimliği kullanıcı tarafından kaldırılamaz; kaldırma yalnız yönetici (ticket) yoluyla yapılır (planlı, B7'ye bağlı). Eski `POST …/steam/unlink` kaldırıldı.

#### Yetkilendirme
`start` uçları: oturum (çerez + CSRF veya Bearer) **ve yeniden doğrulama**: `{ "password", "code"?, "recoveryCode"? }`. Mevcut parola zorunlu; TOTP etkinse `code` veya `recoveryCode` (yalnız biri). Cihaz bağlama ve e-posta değiştirmeyle aynı kural; denemeler hesap başına sınırlıdır. `callback` public: hesap oturumdan değil, `start`'ın yazdığı hesaba bağlı akıştan gelir; `state` çerezle eşleşmeli ve tek kullanımlık olmalıdır (başkasının başlattığı akış kurbanın tarayıcısında tamamlanamaz). Bir giriş akışının `state`'i bağlamada, bağlama `state`'i girişte geçmez.

#### Sonuç iletimi (callback)
Yapılandırmadaki SABİT frontend adresine URL **fragment**'i ile (`302`):
- `#status=steam_linked` — Steam kimliği hesaba bağlandı (aynı kimlik zaten bu hesaptaysa da bu sonuç, olay üretilmez)
- `#status=google_linked` — Google kimliği hesaba bağlandı (e-posta eşleşmesi aranmaz; eşleşme yalnız Google `sub` iledir)
- `#error=<KOD>` — `EXTERNAL_AUTH_FAILED` (state/imza/nonce/replay/Steam hatası; ayrıntı verilmez), `EXTERNAL_IDENTITY_TAKEN` (bu Steam kimliği başka hesapta), `EXTERNAL_IDENTITY_ALREADY_LINKED` (hesapta zaten başka bir Steam kimliği var), `SESSION_INVALID` (hesap aktif değil)

#### Kurallar
- **Tekillik:** bir SteamID64 / Google `sub` tek hesaba, bir hesap sağlayıcı başına tek kimliğe bağlanır (veritabanı kısıtlarıyla da zorlanır).
- **Kalıcılık:** bağlanan kimlik çıkarılamadığı için hesap, ilk bağlı harici yöntemini kaybetmez (`LAST_LOGIN_METHOD` artık kullanıcı yolunda üretilmez).
- **Parolasız hesap** bağlamada `409 PASSWORD_REQUIRED` alır (cihaz bağlama ve e-posta değiştirmeyle aynı davranış); önce parola belirlemelidir (B11, planlı).
- Bağlama güvenlik olayı olarak kaydedilir (`EXTERNAL_IDENTITY_LINKED`, `EXTERNAL_LINK_CONFLICT`, `EXTERNAL_IDENTITY_LINK_REJECTED`).
- **Olaylar** (outbox, `AUTH_EVENT_TARGETS`, hedef User): `ExternalIdentityLinked { accountId, provider: "STEAM" | "GOOGLE", providerSubject: "<17 haneli SteamID64> | <Google sub>" }` ve `ExternalIdentityUnlinked { accountId, provider: "STEAM" }`, `eventVersion=1`. SteamID64 herkese açık bir kimliktir; olaylara konabilen tek kimlik bilgisi odur (e-posta ve parola konmaz). Zarf ve teslim kuralları `docs-auth/servis-sozlesmeleri.md` 3.5.
- **Mevcut Steam hesapları** için geriye dönük `ExternalIdentityLinked` yayını yoktur (DEV'de hesaplar yeniden kaydolur; gerçek hesap varsa ayrıca konuşulur).

#### Hata Durumları
- 400: yeniden doğrulama hatası (`CURRENT_PASSWORD_INVALID`, `INVALID_TWO_FACTOR_CODE`), doğrulama hatası
- 401/403: oturum yok / CSRF yok
- 409: `PASSWORD_REQUIRED`, `EXTERNAL_IDENTITY_ALREADY_LINKED` (`start`)
- 429: yeniden doğrulama denemesi sınırı

#### Bağlantı
Frontend:
Tarayıcı bağlantısı ile API Gateway üzerinden /api/v1/auth/oauth/** ; `start` bir `fetch` ile çağrılır, dönen `redirectUrl`'e `window.location` ile gidilir.

Diğer mikroservisler:
User Service: `POST /internal/events` ile `ExternalIdentityLinked/Unlinked` alır (`aud=user-service`, `scope=events:ingest`, `sub=svc:auth-service`).

#### Test Durumu
UNIT + INTEGRATION (`SteamLinkTest`, `AuthEventOutboxTest`; sahte sağlayıcı) + duman testi (start, yanlış parola, bağsız kaldırma); gerçek Steam ile denenmedi

### AUTH — Parola belirle (parolasız Google/Steam hesabı)

Durum: IMPLEMENTED (2026-11-05, karar: Kerem, B11)
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/password/set/request `{ "code"?, "recoveryCode"? }` → `202 { "nextStep": "VERIFY_EMAIL" }`; hesabın **doğrulanmış** adresine tek kullanımlık 6 haneli kod gider (Mail Service `verification-codes` ucu)
- POST /api/v1/auth/password/set `{ "emailCode", "newPassword", "newPasswordConfirmation" }` → `204`; başarıda hesabın tüm oturumları ve cihaz kimlikleri iptal edilir, çerezler silinir, yeni parolayla yeniden giriş gerekir; `PASSWORD_CHANGED` güvenlik bildirimi gider

#### Yetkilendirme
Oturum (çerez + CSRF veya Bearer). `request`: TOTP etkinse `code` veya `recoveryCode` (yalnız biri, tek kullanımlık); etkin değilse boş gövde (`{}`). Steam için zorunlu 2FA ayarı (`require-for-steam-accounts`) kaldırıldı.

#### Kurallar
- Yalnız parolası olmayan hesap kullanır; parolalı hesap `409 PASSWORD_ALREADY_SET` (parola değiştirme ayrı uçtur). "Unuttum" akışı parolasız hesaba token vermeye devam etmez.
- Kod tek kullanımlıktır, süreli (`AUTH_OTP_TTL`) ve deneme sınırlıdır; yeniden gönderme bekleme süresi ve günlük sınır e-posta değiştirmeyle aynıdır. Yanlış/süresi dolmuş/tükenmiş kod tek hata döner: `400 PASSWORD_SET_INVALID`.
- Parola politikası geçerlidir (en az 8 karakter, büyük/küçük harf + rakam + özel karakter, kara liste, kullanıcı bilgisi içermez): `400 WEAK_PASSWORD`; zayıf parola kodu yakmaz.
- Güvenlik olayları: `PASSWORD_SET_REQUESTED`, `PASSWORD_SET_REJECTED`, `PASSWORD_SET_FAILED`, `PASSWORD_SET`.
- Parola belirlendikten sonra cihaz bağlama, e-posta değiştirme ve harici kimlik bağlama (`PASSWORD_REQUIRED` hatası veren yollar) kullanılabilir; silme iptali (B17) de parolayla yapılabilir.

#### Hata Durumları
- 400: `INVALID_TWO_FACTOR_CODE`, `PASSWORD_SET_INVALID`, `WEAK_PASSWORD`, doğrulama hatası (tekrar eşleşmiyor vb.)
- 401/403: oturum yok / CSRF yok; `TWO_FACTOR_ENROLLMENT_REQUIRED` (Steam hesabında TOTP kurulu değil)
- 409: `PASSWORD_ALREADY_SET`
- 429: yeniden doğrulama/istek sınırı

#### Test Durumu
INTEGRATION (`PasswordSetTest`, 6 test; `SteamTwoFactorEnrollmentTest` içinde Steam/TOTP kuralı)

### AUTH — Parola değiştir

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/auth/password/change

#### Yetkilendirme
Authenticated (+ CSRF). Hesap kimliği yalnız token'dan alınır.

#### Request Body
```json
{
  "currentPassword": "string, zorunlu",
  "newPassword": "string, zorunlu, 8-128 karakter; en az bir büyük harf, küçük harf, rakam ve özel karakter; içeriği dönüştürülmez/kırpılmaz; yaygın/tahmin edilebilir parola reddedilir (WEAK_PASSWORD)",
  "newPasswordConfirmation": "string, zorunlu, newPassword ile birebir aynı"
}
```

#### Response — 204
Gövde yok. Hesabın **tüm** oturumları (bu cihaz dahil) iptal edilir, token sürümü artar (eski access token'lar düşer), bekleyen sıfırlama token'ları geçersiz olur, cookie'ler silinir; yeniden giriş gerekir. 2FA etkilenmez.

#### Hata Durumları
- 400: Doğrulama hatası (`VALIDATION_FAILED`; tekrar uyuşmazlığı alanı `newPasswordConfirmed`), mevcut parola yanlış (`CURRENT_PASSWORD_INVALID`; parolasız harici hesap dahil), yeni parola mevcutla aynı (`NEW_PASSWORD_SAME_AS_CURRENT`), zayıf yeni parola (`WEAK_PASSWORD`)
- 401: Kimliksiz veya oturum geçersiz
- 403: CSRF
- 429: Mevcut parola denemesi hesap bazında 15 dakikada 5 hatayla sınırlı (`TOO_MANY_ATTEMPTS`, `Retry-After`)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/password/change

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### AUTH — E-posta değiştir

Durum: IMPLEMENTED (development'ta Mailpit; production e-posta teslimi PENDING)
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/email/change — yeniden doğrulama + yeni adres; yanıt `202 { "nextStep": "VERIFY_EMAIL" }`
- POST /api/v1/auth/email/change/confirm — yeni adrese gelen kod; yanıt `204`

#### Yetkilendirme
Authenticated (+ CSRF). Hesap kimliği yalnız token'dan alınır.

#### Request Body (`change`)
```json
{
  "newEmail": "string, zorunlu, geçerli e-posta, en fazla 254 karakter",
  "password": "string, zorunlu (mevcut parola)",
  "code": "string ^[0-9]{6}$; TOTP etkinse code veya recoveryCode zorunlu (yalnız biri)",
  "recoveryCode": "string"
}
```

#### Request Body (`confirm`)
```json
{ "code": "string, zorunlu, ^[0-9]{6}$ (yeni adrese gelen kod)" }
```

#### Davranış
- `change`: parola (+ TOTP) doğrulanırsa **yeni** adrese 6 haneli, tek kullanımlık kod gider (kayıttaki doğrulama koduyla aynı TTL, deneme sınırı ve bekleme/günlük limit kuralları). Hesap adresi bu aşamada değişmez; yeni istek eski kodu geçersiz kılar. Yeni adres başka hesapta varsa (veya mevcut adresle aynıysa) yanıt aynıdır, kod gönderilmez (e-posta numaralandırması sızmaz).
- `confirm`: kod doğruysa adres değişir ve doğrulanmış sayılır; hesabın **tüm** oturumları iptal edilir, token sürümü artar, eski adrese gitmiş bekleyen parola sıfırlama bağlantıları geçersiz olur, cookie'ler silinir; yeni adresle yeniden giriş gerekir. Kod tek kullanımlıktır.
- Parolasız (yalnız Google/Steam) hesap bu uçtan adres değiştiremez (`PASSWORD_REQUIRED`).
- Yeni adres yalnız bekleyen kod satırında tutulur; süresi dolan kod (ve adres) temizlik işiyle, hesap silinirken silme akışıyla silinir.
- Onaydan sonra **eski** adrese `EMAIL_CHANGED` güvenlik bildirimi gönderilir. Bildirim değişiklikle aynı işlemde kalıcı kuyruğa yazılır (aşağıdaki "güvenlik bildirimi teslimi" kaydı).

#### Hata Durumları
- 400: Doğrulama; yanlış parola (`CURRENT_PASSWORD_INVALID`); yanlış/eksik ikinci faktör (`INVALID_TWO_FACTOR_CODE`); kod yanlış/süresi dolmuş/deneme hakkı bitmiş veya adres bu arada başkasına geçmiş (`EMAIL_CHANGE_INVALID`, tek yanıt)
- 401: Kimliksiz / oturum geçersiz
- 403: CSRF
- 409: Hesapta parola yok (`PASSWORD_REQUIRED`)
- 429: Yeniden doğrulama denemesi hesap bazında sınırlı (`TOO_MANY_ATTEMPTS`)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/email/**

Diğer mikroservisler:
Mail Service (`VerificationCodeMailPort`, alıcı = yeni adres; amaç alanı port sözleşmesinde yok) — production `mail-service` adaptörü **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31), development'ta Mailpit. **Olay:** `AccountEmailChanged` outbox ile `ltz.auth.events.targets` hedeflerine yayımlanır (yeni adresi taşımaz).

#### Test Durumu
INTEGRATION

### AUTH — Şifremi unuttum

Durum: IMPLEMENTED (development'ta Mailpit; production e-posta teslimi PENDING)
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/password/forgot — `{ "email": "…" }` → `202 { "nextStep": "CHECK_EMAIL" }`
- POST /api/v1/auth/password/reset — `{ "token", "newPassword", "newPasswordConfirmation" }` → `204`

#### Yetkilendirme
Public (cookie okumaz; CSRF gerekmez). `reset` yetkisini gövdedeki tek kullanımlık token'dan alır.

#### Davranış
- `forgot` hesap varlığını sızdırmaz: bilinen/bilinmeyen/uygun olmayan (doğrulanmamış, askıda, parolasız) hesapta yanıt aynıdır; e-posta yalnız ACTIVE ve parolalı hesaba gider ve istek iş parçacığı dışında teslim edildiği için yanıt süresi teslimden bağımsızdır. Ayrıca yanıt en az 500 ms sonra döner (`ltz.auth.password-reset.min-response-time`), böylece bilinen hesaptaki ek veritabanı yazımı süreden anlaşılmaz. Aynı e-posta için 15 dakikada 5 istek, hesap varlığından bağımsız sınırlıdır (`429`). Aynı hesap için 60 sn bekleme içindeki istek sessizce e-posta üretmez; yeni istek eski token'ı geçersiz kılar.
- Token: 256 bit rastgele, 30 dk geçerli, tek kullanımlık, yalnız SHA-256 özeti saklanır. Bağlantı: `{FRONTEND_PUBLIC_URL}/auth/reset-password#token=<token>` (fragment sunucuya/Referer'a gitmez; frontend token'ı `reset` gövdesinde gönderir).
- `reset` başarılıysa parola değişir, tüm oturumlar ve eski access token'lar iptal edilir. **Otomatik giriş yapılmaz, 2FA kapatılmaz** (giriş sonrası TOTP yine istenir).
- Teslim edilemeyen token `DELIVERY_FAILED` ile geçersiz kılınır; yanıt gönderim iddia etmez.

#### Hata Durumları
- 400: Doğrulama hatası; `PASSWORD_RESET_TOKEN_INVALID` (geçersiz, süresi dolmuş, kullanılmış, hesap aktif değil — tek yanıt); `WEAK_PASSWORD` (token tüketilmez, aynı bağlantıyla güçlü parola denenebilir)
- 429: `forgot` istek sınırı (`Retry-After`)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/password/**

Diğer mikroservisler:
Mail Service (MAIL-02) — production `mail-service` adaptörü **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31); development'ta Mailpit (`PasswordResetMailPort`).

#### Test Durumu
INTEGRATION

### AUTH — Yönetici: hesap durumu ve rol yönetimi

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend (yönetim paneli), admin-service (servis kimliği D4 gelene kadar kullanıcı token'ıyla; ayrı `/internal` ucu yok)

#### Endpoint
- GET /api/v1/auth/admin/roles — kanonik rol kodları (`PLAYER`, `CONTENT_CREATOR`, `GAME_DEVELOPER`, `MODERATOR`, `ADMIN`)
- GET /api/v1/auth/admin/accounts/{accountId} — `{ id, username, status, roles, twoFactorEnabled, createdAt, suspendedUntil? }` (e-posta/parola yok) `suspendedUntil` yalnız süreli askıdaki hesapta gelir.
- POST /api/v1/auth/admin/accounts/{accountId}/status — `{ "status": "SUSPENDED|BANNED|DISABLED|ACTIVE", "reason": "1-500 karakter", "suspendedUntil": "ISO-8601, yalnız SUSPENDED" }` → `204`
- POST /api/v1/auth/admin/accounts/{accountId}/roles/grant — `{ "role", "reason" }` → `204`
- POST /api/v1/auth/admin/accounts/{accountId}/roles/revoke — `{ "role", "reason" }` → `204`
- POST /api/v1/auth/admin/accounts/{accountId}/age-verification/revoke — `{ "reason": "1-500 karakter" }` → `204`. Hesabın yaş doğrulamasını geri alır; kim ve neden `account_age_verifications`te saklanır (`revoked_by=ADMIN`, `revoked_by_account_id`, `revoke_reason`). Kullanıcı yönetici engeli kalkana kadar yeniden beyan edemez (`403 AGE_VERIFICATION_BLOCKED`). Doğrulama yoksa ya da zaten geri alınmışsa `204` (idempotent). Hatalar: `400` (gerekçe boş/uzun), `401`, `403` (ADMIN değil; `SELF_MODIFICATION_FORBIDDEN`: kendi hesabı), `404 ACCOUNT_NOT_FOUND`. Olay: `AGE_VERIFICATION_REVOKED`. Etki ≤60 sn içinde token'a yansır (`ver` artmaz).
- POST /api/v1/auth/admin/accounts/{accountId}/age-verification/lift-block — gövdesiz → `204`. Yönetici engelini kaldırır (satır silinir; kullanıcı yeniden beyan edebilir, deneme hakkı ayrıca işler). Engel yoksa `204` (kullanıcının kendi geri almasına dokunmaz). Aynı hata kodları. Olay: `AGE_VERIFICATION_BLOCK_LIFTED`. Test Durumu: INTEGRATION (`AccountAgeVerificationTest`).
- GET /api/v1/auth/admin/account-deletions/pending?limit=50 — tamamlanmamış hesap silme görevleri (`limit` 1–200 aralığına sınırlanır): `[{ requestId, accountId, service, attempts, lastError, nextAttemptAt, createdAt, stuck }]`. `stuck`, `ltz.auth.deletion.stuck-attempts` (varsayılan 10) denemeye ulaşıldığını gösterir. E-posta/kullanıcı adı içermez. Takılı görev otomatik onaylanmaz; ulaşılamayan servis başarı sayılmaz.

#### Yetkilendirme
Admin: geçerli access token + `ROLE_ADMIN`, servis sınırında SecurityConfig ile zorunlu (Gateway'e/arayüze bırakılmaz); kimliksiz `401`, ADMIN olmayan `403`. Cookie ile çağrıda CSRF gerekir; `Authorization: Bearer` ile gerekmez. Yönetici kimliği yalnız token'dan alınır.

#### Kurallar
- **Durum geçişleri:** `ACTIVE → SUSPENDED|BANNED|DISABLED`, `SUSPENDED → ACTIVE|BANNED`, `DISABLED → ACTIVE`, `BANNED → ACTIVE` (yasak yönetici kararıyla kaldırılabilir; gerekçe ve denetim kaydı zorunlu). `PENDING_VERIFICATION` (AUTH-02) ve `DELETION_REQUESTED/DELETED` (AUTH-16) bu uçtan yönetilmez. Süreli askı henüz yok.
- **Süreli askı (B8):** `SUSPENDED` isteğe bağlı `suspendedUntil` ile verilebilir; değer `[şimdi + ltz.auth.suspension.min-duration (1 dk), şimdi + max-duration (365 gün)]` aralığında olmalıdır, aksi `400 INVALID_SUSPENSION_END`. Başka hedefte (`BANNED`, `DISABLED`, `ACTIVE`) verilirse `400`. Bitiş gelince arka plan işi (dakikada bir, `ltz.auth.suspension.poll-interval`) hesabı `ACTIVE` yapar: denetim kaydına sistem kimliği (`00000000-0000-0000-0000-000000000000`) ve gerekçe "Süreli askı süresi doldu" yazılır, `AccountStatusChanged(ACTIVE)` olayı yayımlanır, kullanıcıya "hesap yeniden etkinleştirildi" e-postası gider. `suspendedUntil` verilmezse askı **süresizdir** (yalnız elle açılır). `BANNED` ve `DISABLED` süresizdir ve otomatik açılmaz. Elle açma veya yasaklama bitişi temizler. Askı bitişini uzatmak için `SUSPENDED → SUSPENDED` geçişi yoktur: önce `ACTIVE`, sonra yeniden `SUSPENDED` verilir.
- **ACTIVE dışına çıkış:** hesabın tüm oturumları iptal edilir ve token sürümü artar; eski access/refresh token'lar auth uçlarında anında düşer, giriş `403` olur.
- **Rol değişikliği:** hesabın oturumları iptal edilir (yeni rol için yeniden giriş). `PLAYER` alınamaz. `ADMIN`/`MODERATOR` yalnız **ACTIVE ve TOTP'si etkin** hesaba verilir (2FA zorunluluğu atlatılamaz).
- **Yetki yükseltme yok:** yönetici kendi durumunu/rolünü değiştiremez (`SELF_MODIFICATION_FORBIDDEN`).
- Her işlem gerekçe + yönetici kimliğiyle `account_status_history` / `account_role_history` tablolarına ve güvenlik olaylarına yazılır.

#### Hata Durumları
- 400: Doğrulama (gerekçe boş/501+ karakter, bilinmeyen durum/rol)
- 401 / 403: kimliksiz / ADMIN değil / kendi hesabı / CSRF
- 404: Hesap yok (`ACCOUNT_NOT_FOUND`)
- 409: `INVALID_STATUS_TRANSITION`, `TARGET_NOT_ACTIVE`, `ROLE_ALREADY_ASSIGNED`, `ROLE_NOT_ASSIGNED`, `BASE_ROLE_REQUIRED`, `ROLE_REQUIRES_TWO_FACTOR`

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/admin/**

Diğer mikroservisler:
admin-service servis JWT'si (D4) hazır olduğunda `/internal` ucu üzerinden bağlanacak — PENDING.

#### Test Durumu
INTEGRATION

### AUTH — Hesap silme

Durum: IMPLEMENTED (Auth tarafı); diğer servislerle koordinasyon **PENDING** (hedef servislerde silme ucu ve servis kimliği yok)
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
- POST /api/v1/auth/account/deletion/request — yeniden doğrulama; yanıt `202 { "nextStep": "CONFIRM_BY_EMAIL" }`
- POST /api/v1/auth/account/deletion/confirm — `{ "token": "…", "username": "…" }`; yanıt `202 { "nextStep": "DELETION_IN_PROGRESS" }`
- POST /api/v1/auth/account/deletion/cancel — bekleme süresi içinde vazgeçme (aşağıda); yanıt `200 { "nextStep": "DELETION_CANCELLED" }`. Başarıda hesabın e-postasına `ACCOUNT_DELETION_CANCELLED` bildirimi gider (Mail V88; kalıcı kuyruktan teslim edilir)
- **B ve C türü hesap** `request`/`confirm` ile kendi başına silemez: `403 DELETION_REQUIRES_SUPPORT`. Bunun yerine yöneticiye talep açar:
  - POST /api/v1/auth/account/deletion/support-request — `{ "message"?: "…" (≤500), "password"?, "code"? | "recoveryCode"? }`; `202` talep (`id, status, createdAt, decidedAt`). **Yeniden doğrulama ister** (silme isteğiyle aynı): parolalı hesapta `password`; parolasızda yakın zamanlı giriş (`recent-login-window`); TOTP açıksa `code` veya `recoveryCode`. **Parolasız hesap TOTP'siz talep açamaz** (`403 DELETION_REQUIRES_SECOND_FACTOR`): onaydan sonra vazgeçmenin tek yolu TOTP kodudur. Hesap başına tek bekleyen talep, ikinci istek aynısını döner. Reddedilen talepten sonra 24 saat yeni talep açılamaz (`429 DELETION_SUPPORT_COOLDOWN`). A türü `409 DELETION_SELF_SERVICE_AVAILABLE`, ADMIN `409 ADMIN_DELETION_FORBIDDEN`. Gövde isteğe bağlıdır.
  - GET /api/v1/auth/account/deletion/support-request — en son talep (`200`) ya da `204`.
  - Yönetici (ROLE_ADMIN): `GET /api/v1/auth/admin/account-deletion-requests?limit=` (bekleyenler, en eski önce), `POST …/{requestId}/approve` ve `…/reject` (`{ "message"?: "…" }`). Onay standart silme sürecini başlatır (bekleme süresi, servis görevleri, oturumlar kapanır; kullanıcı e-posta onayı aranmaz). Onay anında hesap A türüne düşmüşse (2FA kapandı, sağlayıcı yok) onaylanmaz: `409 DELETION_SELF_SERVICE_AVAILABLE`, talep bekler, yönetici reddedebilir. Ret hesabı değiştirmez. Karar gövdesi isteğe bağlıdır. Hatalar: `404 DELETION_SUPPORT_REQUEST_NOT_FOUND`, `409 DELETION_SUPPORT_ALREADY_DECIDED`, `409 TARGET_NOT_ACTIVE`.
  - Google ile **kayıt olan** hesap e-posta değiştiremez: `403 EMAIL_LOCKED_BY_PROVIDER`. Steam ile kayıt olan (e-postasız) hesap ilk adresini ekleyebilir.
  - TOTP kapatma: parolası olan hesapta parola + TOTP/kurtarma kodu; parolasızda yalnız kod. Güvencesi kalmayan normal hesap A türüne düşer. ADMIN/MODERATOR kapatamaz.

#### Yaş doğrulaması (18+)
- POST /api/v1/auth/account/age-verification — `{ "birthDate": "YYYY-MM-DD" }`; `204`. Yalnız oturumlu kullanıcı, kendi hesabı için (hesap kimliği token'dan; gövdedeki bilinmeyen alan `400`). Yetkilendirme: kimlik + CSRF. **Beyan esaslıdır** (`method=SELF_DECLARED`): doğum tarihi **saklanmaz ve loglanmaz**, yalnız sonuç (tarih damgası, yöntem) yazılır. Yalnız `trusted` (B/C) hesap doğrulayabilir. Zaten doğrulanmışsa idempotent `204` (deneme hakkı harcanmaz).
  - Hatalar: `400 INVALID_BIRTH_DATE` (gelecek tarih ya da 120 yıldan eski; bir deneme sayılır, yani 3 geçersiz tarihten sonra `429`), `400` biçim/eksik alan, `401`, `403 STEP_UP_REQUIRED` (trusted değil), `403 AGE_VERIFICATION_BLOCKED` (yönetici geri aldı, engel kalkana kadar), `403 AGE_NOT_ELIGIBLE` (18 yaş altı; 18. doğum günü 18 sayılır, 29 Şubat doğumlular 1 Mart'ta), `429 TOO_MANY_ATTEMPTS` (hesap başına 24 saatte 3 deneme; başarı sayacı sıfırlar).
- DELETE /api/v1/auth/account/age-verification — doğrulamayı geri alır; `204`, idempotent. Kayıt silinmez, `revoked_at` dolar; yeniden beyan edilebilir.
- **Token iddiası:** kullanıcı access token'ında (`at+jwt`) `adult_verified: true`. **Yalnız `true` iken yazılır**; yokluğu "doğrulanmadı" demektir (fail-closed), servis token'ında (`svc+jwt`) yazılmaz. Değişiklik bir sonraki yenilemede gelir (≤60 sn; `ver` artmaz). Okuyucular (Game) yalnız boolean `true`'ya yetki verir.
- Bağlantı: Game `adult_verified` iddiasını okur; Review yalnız `includeAdult` iletir. Test Durumu: INTEGRATION (`AccountAgeVerificationTest`, `FlywayMigrationTest`) + UNIT (`AdultVerificationServiceAgeTest`). Durum: IMPLEMENTED. Canlı (Docker) doğrulama: NOT VERIFIED.

#### Yetkilendirme
`request` ve `confirm`: Authenticated (+ CSRF). Hesap ve oturum yalnız token'dan alınır; e-posta token'ı yalnız isteği yapan hesap için geçerlidir.
`cancel`: Public (cookie okumaz, CSRF gerekmez, oturum açmaz); kimlik gövdedeki parolayla doğrulanır.

#### Request Body (`cancel`)
```json
{
  "identifier": "string, zorunlu, e-posta veya kullanıcı adı",
  "password": "string, zorunlu",
  "code": "string ^[0-9]{6}$; TOTP etkinse code veya recoveryCode zorunlu (yalnız biri)",
  "recoveryCode": "string"
}
```
Parolasız (yalnız Google/Steam) hesap bu uçla iptal edemez (yönetici müdahalesi gerekir). Başarıda oturum açılmaz; kullanıcı normal girişle devam eder.

#### Request Body (`request`)
```json
{
  "password": "string; parolalı hesapta zorunlu",
  "code": "string ^[0-9]{6}$; TOTP etkinse code veya recoveryCode zorunlu (yalnız biri)",
  "recoveryCode": "string"
}
```
Parolasız (yalnız Google/Steam) hesapta parola gönderilmez; son 10 dakika içinde açılmış bir oturum aranır, aksi halde `403 REAUTHENTICATION_REQUIRED` (sağlayıcıyla yeniden giriş yapılır).

#### Davranış
1. **İstek:** yeniden doğrulama + TOTP başarılıysa e-postaya 256 bit, tek kullanımlık, 30 dk geçerli token gider (bağlantı: `{FRONTEND_PUBLIC_URL}/account/delete#token=…`; yalnız SHA-256 özeti saklanır). Hesap bu aşamada silinmez. Aynı hesap için 60 sn içindeki ikinci istek yeni e-posta üretmez; yeni istek eski token'ı geçersiz kılar.
2. **Onay:** token + kullanıcı adının yazılması (açık onay). Hesap `DELETION_REQUESTED` olur, tüm oturumlar iptal edilir, cookie'ler silinir, hesap başına **tek** silme talebi ve her veri sahibi servis için bir silme görevi açılır (idempotent). Talep **14 günlük geri alma (bekleme) süresiyle** zamanlanır (`ltz.auth.deletion.grace-period`, `scheduled_for`); görevler bu süre bitene kadar çalışmaz. Bu sürede giriş `403 ACCOUNT_DELETION_PENDING` döner (parola doğruysa; hesap kapalı).
2a. **İptal:** süre dolmadan `cancel` doğru parolayla (+ TOTP) çağrılırsa hesap `ACTIVE` olur, görevler silinir, talep `CANCELLED` olur; tüm eski token'lar geçersiz kalır. Süre dolduktan sonra `409 DELETION_CANCEL_WINDOW_CLOSED`. İptal sonrası yeniden silme isteği aynı talebi yeni bekleme süresiyle yeniden açar.
2b. **Bekleme bitince:** vadesi gelen ilk görevle birlikte Auth PII'si (e-posta, kullanıcı adı, parola özeti, harici kimlikler, TOTP, kurtarma kodları, oturumlar) **hemen** silinir/anonimleştirilir; servislerin onayı gecikse bile Auth'ta kişisel veri kalmaz. Hesap kimliği ve durum (`DELETION_REQUESTED`) kalır; "silindi" yalnız tüm servisler onaylayınca denir.
3. **Koordinasyon (arka plan):** Auth her servise `DELETE <SERVICE>_SERVICE_URL/internal/v1/accounts/{accountId}` çağrısı yapar (idempotent; her çağrıda yeni D4 servis token'ı; yalnız `200`/`204` = silindi, `202`/`3xx`/`404`/`401`/`403`/`5xx`/zaman aşımı onay değildir). Başarısız görev üstel geri çekilmeyle (1 dk → en fazla 6 sa) yeniden denenir; onaylanan görev tekrarlanmaz. **Tüm** servisler onaylayınca Auth'a ait kişisel veri silinir ve hesap anonimleştirilip `DELETED` olur.
4. **Saklananlar (KVKK/denetim):** güvenlik olayları (1 yıl), durum ve rol geçmişi, silme talebi/görev kayıtları, anonimleştirilmiş hesap iskeleti (kimlik). **Silinenler:** e-posta, kullanıcı adı, parola özeti, harici kimlikler, TOTP sırrı, kurtarma kodları, oturumlar, tüm token'lar.

#### Hata Durumları
- 400: Doğrulama; yanlış parola (`CURRENT_PASSWORD_INVALID`); yanlış/eksik ikinci faktör (`INVALID_TWO_FACTOR_CODE`); geçersiz/süresi dolmuş token veya yanlış kullanıcı adı (`DELETION_CONFIRMATION_INVALID`)
- 401: Kimliksiz / oturum geçersiz (onaydan sonra eski oturum dahil)
- 403: `REAUTHENTICATION_REQUIRED`; CSRF
- 409: Yönetici hesabı silinemez (`ADMIN_DELETION_FORBIDDEN`; önce ADMIN rolü kaldırılmalı); `cancel`: iptal edilecek silme yok (`DELETION_NOT_PENDING`) veya bekleme süresi bitti (`DELETION_CANCEL_WINDOW_CLOSED`)
- 401: `cancel` için yanlış/bilinmeyen kimlik tek yanıt (`INVALID_CREDENTIALS`)
- 429: Yeniden doğrulama / iptal denemesi hesap bazında sınırlı (`TOO_MANY_ATTEMPTS`)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/auth/account/deletion/**

Diğer mikroservisler:
Mail Service (`AccountDeletionMailPort`) — production `mail-service` adaptörü **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31), development'ta Mailpit. Veri sahibi 16 servis (`DELETE /internal/v1/accounts/{accountId}`, bkz. aşağıdaki sözleşme ve `docs-auth/servis-sozlesmeleri.md` §3–§3.2) — Auth tarafı (D4 servis token'ı + HTTP adaptörü) **IMPLEMENTED**; hedef uçlar servis sahiplerinde **PENDING**.

#### Test Durumu
INTEGRATION

### AUTH — Token iptali ve hesap durumu yayılımı (politika)

Durum: IMPLEMENTED (politika; yeni uç yoktur)
Sorumlu: Kerem
Tüketici servisler: kullanıcı token'ı doğrulayan tüm servisler (hardware-service dahil)

#### Endpoint
Yeni uç yoktur. Bilinçli karar: tüketicilere iptal sorgusu (introspection) ya da iptal listesi (revocation list) sunulmaz; iptal, kısa token ömrüyle yayılır.

#### Politika
- Access token ömrü **60 sn** (`JWT_ACCESS_TTL_SECONDS`, prod'da da 60; değişirse tüketicilere önceden haber verilir). Servis token'ı JWKS ile yerel doğrular, Auth'a çağrı yapmaz.
- Alıcı servis saat sapması için en çok **30 sn** tolerans uygular. Dolayısıyla iptal edilen bir hesabın eski access token'ı diğer servislerde **en çok 90 sn** (60 sn + 30 sn) geçerli görünür. Yeni token alınamaz, çünkü oturum iptal edilmiştir.
- Şu olaylar hesabın tüm oturumlarını iptal eder ve token sürümünü artırır: çıkış, parola değişimi ve sıfırlama, e-posta değişimi, rol verme ve alma, hesabın askıya alınması, yasaklanması ya da devre dışı bırakılması, silme onayı. **Auth'un kendi uçları** eski token'ı anında reddeder (`401`).
- Anlık iptal iddiası yoktur. 90 sn kritik bir işlem için yetmiyorsa ayrı bir sözleşme (sorgu ya da iptal listesi) gerekir; şu an böyle bir ihtiyaç kaydı yoktur.
- Auth'a ulaşılamazsa: servis önbellekteki JWKS ile doğrulamaya devam eder, bilinmeyen `kid` reddedilir (fail-closed). Hesap durumunu öğrenmek için Auth'a çağrı yapılmaz, yeni bir polling ya da önbellek kurulmaz.
- **İsteğe bağlı olay:** `AccountStatusChanged` yönetici durum değişikliğinde (askıya alma, yasaklama, devre dışı bırakma, yeniden açma) ve hesap silme akışında (silme onayı: `DELETION_REQUESTED`; **başarılı** vazgeçme: `ACTIVE`) transactional outbox ile hedef servise iletilir. Başarısız ya da reddedilen vazgeçme olay üretmez. Çıkış, parola ve rol değişikliği olay üretmez. Hedef listesi (`ltz.auth.events.targets`) varsayılan boştur; alıcı uç yazan servis eklenmesini ister. Zarf alanları ve alıcı doğrulama kuralları: `docs-auth/servis-sozlesmeleri.md` bölüm 3.5. Olay gecikmeyi kısaltabilir ama zorunlu değildir; olay yoksa 90 sn kuralı geçerlidir.

#### Hata Durumları
Yeni uç olmadığı için yeni hata kodu yoktur. İptal edilmiş token Auth'un uçlarında `401 UNAUTHENTICATED` alır.

#### Bağlantı
Frontend: oturum yenileme `401` sonrası `session/refresh` ile yapılır (bkz. "Oturum uçları").

Diğer mikroservisler: token doğrulama kuralları `docs/AUTH_SERVICE_ENTEGRASYON_REHBERI.md` ve `docs-auth/entegrasyon/<servis>.md` içindedir. İstek geçmişi: `docs-auth/verilen-cevaplar/hardware-service/talep-01-token-iptali-ve-hesap-durumu.md`.

#### Test Durumu
INTEGRATION (Auth tarafı: oturum iptali, token sürümü ve eski token'ın Auth uçlarında reddi). Diğer servislerdeki yayılım süresi tüketicinin kendi testleriyle kanıtlanır.

### AUTH — Masaüstü cihaz kimliği (hardware-service)

Durum: IMPLEMENTED (Auth tarafı); tüketici hardware-service ve masaüstü uygulaması **PENDING**
Sorumlu: Kerem
Tüketici servisler: hardware-service (cihaz token'ını doğrular), masaüstü uygulaması (bağlama/token)

#### Endpoint
- POST /api/v1/auth/devices — cihazı hesaba bağlar (kullanıcı oturumu + CSRF)
- GET /api/v1/auth/devices — hesabın etkin cihazları
- DELETE /api/v1/auth/devices/{deviceId} — cihazı iptal eder (204)
- POST /api/v1/auth/devices/token — cihaz anahtarıyla kısa ömürlü cihaz token'ı alır

#### Yetkilendirme
Bağlama, listeleme, iptal: kullanıcı oturumu (cookie + CSRF veya Bearer). `devices/token`: Public, çerezsiz; kimlik yalnız gövdedeki `deviceId` + `deviceSecret`.

#### Request Body (`bind`)
```json
{ "label": "1-64 karakter; harf, rakam, boşluk ve . _ ( ) -", "password": "zorunlu (yeniden doğrulama)", "code": "TOTP etkinse ^[0-9]{6}$", "recoveryCode": "code yerine, yalnız biri" }
```
Response — 201, `Cache-Control: no-store`: `{ "deviceId", "deviceSecret", "label", "createdAt", "expiresAt" }`. `deviceSecret` (256 bit) **yalnız bu yanıtta bir kez** görünür; Auth yalnız SHA-256 özetini saklar, sonradan alınamaz.

#### Request / Response (`token`)
```json
{ "deviceId": "UUID", "deviceSecret": "string", "target": "isteğe bağlı: hardware (varsayılan) | performance" }
```
200, `no-store`: `{ "accessToken", "tokenType": "Bearer", "expiresIn": 60, "scope": "<hedefin kapsamı>" }`. Token: `typ=dev+jwt`, RS256 (JWKS aynı), `iss=ltz-auth`, `sub=<deviceId>`, `account_id`, `jti`, ömür 60 sn; **tek `aud` ve o hedefin tek kapsamı**:

| `target` | `aud` | `scope` |
| --- | --- | --- |
| `hardware` (yoksa bu) | `hardware-service` | `hardware:sync:write` |
| `performance` | `performance-service` | `performance:sync:write` |

Bir hedef için alınan token başka hedefte geçmez; istemci her servis için ayrı token alır. Tanımsız `target` `400`. Kimlik doğrulama ve iptal kuralları hedeften bağımsızdır (iptal edilmiş cihaz hiçbir hedef için token alamaz; hata yanıtı hedefi sızdırmaz). Kullanıcı rolü/oturumu taşımaz; Auth'un uçlarında ve başka servislerde geçmez.

#### Davranış
- Hesap başına en fazla 5 etkin cihaz, günde en fazla 10 bağlama; cihaz anahtarı 365 gün geçerlidir.
- Cihaz şu durumlarda otomatik iptal edilir: parola değişimi/sıfırlama, hesabın ACTIVE dışına geçmesi, silme onayı, e-posta değişimi.
- `token` uçta kimlik hatalarının hepsi tek yanıt verir (`INVALID_DEVICE_CREDENTIALS`; yanlış anahtar, bilinmeyen/iptal/süresi dolmuş cihaz, pasif hesap); zamanlama farkı yoktur. Hesap kilidi yoktur (iç servis kilitlenmesin); IP sınırı Gateway'dedir.
- Cihaz yeniden bağlanmaz, iptal edilip yeni cihaz bağlanır.

#### Hata Durumları
- 400: Doğrulama (geçersiz ad, birden fazla ikinci faktör); `CURRENT_PASSWORD_INVALID`; `INVALID_TWO_FACTOR_CODE`
- 401: Kimliksiz; `token` için `INVALID_DEVICE_CREDENTIALS`
- 403: CSRF
- 404: `DEVICE_NOT_FOUND` (başkasının cihazı da 404)
- 409: `DEVICE_LIMIT_REACHED`; `PASSWORD_REQUIRED` (parolasız hesap, yani yalnız Google/Steam, cihaz bağlayamaz)
- 429: Günlük bağlama sınırı (`TOO_MANY_ATTEMPTS`)

#### Bağlantı
Frontend: Gateway üzerinden `/api/v1/auth/devices/**` (cihaz yönetim ekranı).
Diğer mikroservisler: hardware-service tokenı JWKS ile doğrular (`typ=dev+jwt`, `aud=hardware-service`, `scope`). Ayrıntı: `docs-auth/entegrasyon/hardware-service.md`.

#### Test Durumu
UNIT + INTEGRATION

### AUTH — Servis kimlikli iç uçlar (Admin → Auth, B4)

Durum: IMPLEMENTED (Auth tarafı, altyapı); **tüketici admin-service henüz yok** → uçtan uca PENDING
Sorumlu: Kerem
Tüketici servisler: admin-service (yönetim uçları); hardware-service, recommendation-service ve aşağıda kayıtlı diğer istemciler (`service-tokens`)

#### Endpoint
- POST /internal/v1/service-tokens — servis kimlik bilgisiyle (client credentials) Auth'tan kısa ömürlü `svc+jwt` alır
- GET /internal/v1/accounts/{accountId} — hesap özeti (kapsam `account:read`)
- GET /internal/v1/accounts/{accountId}/contact — Mail Service adres çözümü (kapsam `account:contact:read`, **yalnız `mail-service` istemcisi**; 2026-11-09, MAIL-AUTH-REQ-01). Yanıt: `{ "accountId", "status", "email" (adresi olmayan/anonimleşmiş hesapta `null`), "emailVerified" }`; olmayan hesap `404`; başka kapsam/istemci `403`; parola, token, rol dönmez; adres ve yanıt gövdesi loglanmaz. Mail bunu gönderim anında (arka plan işçisi) çağırır. `AUTH_MAIL_SERVICE_CLIENT_SECRET` (≥32 karakter) boşsa `mail-service` istemcisi devre dışıdır.
- POST /internal/v1/accounts/{accountId}/status — durum değişikliği (kapsam `account:status:write`)
- POST /internal/v1/accounts/{accountId}/roles/grant — rol ver (kapsam `account:role:write`)
- POST /internal/v1/accounts/{accountId}/roles/revoke — rol al (kapsam `account:role:write`)

Bu uçlar **Gateway'e açılmaz** (Gateway yalnız `/api/v1/<servis>/**` yönlendirir); yalnız iç ağdan, `AUTH_SERVICE_URL` ile çağrılır.

#### Yetkilendirme
- `service-tokens`: Public (cookie okunmaz, CSRF gerekmez); kimlik gövdedeki `clientId` + `clientSecret`.
- Diğer uçlar: `Authorization: Bearer <svc+jwt>`.
- **GAME-26 kimlik düzeltme kapsamları (Game ↔ altı katılımcı; uygulandı):** `game-identity:prepare`, `game-identity:finalize`, `game-identity:read` (Game → altı katılımcı: library, review, community, content, event, lfp; her token yalnız çağrılan servisin `aud` değeriyle); `game-identity:decision:read` (katılımcı → `game-service`, yalnız kurtarma sorgusu). Hesaba bağlı değildir; kullanıcı token'ı ve `ADMIN` rolü bu uçlara yetki vermez. İstemciler: `game-service` (hedefler: altı katılımcı), `library/review/community/content/event/lfp-service` (hedef `game-service`, yalnız `decision:read`); `content-service` ve `event-service` yeni kayıtlardır (gizli anahtar `AUTH_*_SERVICE_CLIENT_SECRET` boşsa devre dışı). **Performance iptal edildi:** `performance-service` istemcisi ve `game-service → performance-service` hedefi kaldırıldı; `performance-service` GAME-26 katılımcısı değildir. Kullanıcı token'ı (`at+jwt`), cookie ve Auth'un başka servislere yolladığı token'lar kabul edilmez.

#### Request Body (`service-tokens`)
```json
{ "clientId": "admin-service", "clientSecret": "string, en az 32 karakter (AUTH_ADMIN_SERVICE_CLIENT_SECRET)", "audience": "isteğe bağlı; boşsa auth-service", "accountId": "UUID; signals:read, devices:verify, summary:read ve reference:read kapsamlarında zorunlu; bağsız kapsamda verilemez" }
```

İstemci kimliği servis adıdır: `admin-service` (Auth'a `account:*`, community'ye `events:ingest`; content-service'e `events:ingest`, 2026-12-20: yalnız haber ve haber yorumu moderasyon kararı), `social-service` (community'ye `events:ingest`; user-service'e `privacy:read events:ingest users:status:read`), `community-service` (admin ve notification'a `events:ingest`), `content-service` (game-service'e `game-identity:decision:read`; notification-service'e `events:ingest`, 2026-12-19: yalnız haber oy/yorum bildirimi için, hesaba bağlı değil; admin-service'e `events:ingest`, 2026-12-20: yalnız haber ve haber yorumu raporu), `messaging-service` (social-service'e `blocks:check`; user-service'e `users:status:read`) ve `lfp-service` (social-service'e `blocks:check`), `library-service` (user-service'e `privacy:read events:ingest`), `hardware-service` (user-service'e `privacy:read`; performance-service'e `devices:verify summary:read`, hesaba bağlı: token `account_id` taşır, hesap `ACTIVE` olmalı), `review-service` (user-service'e `events:ingest`), `game-service` (review-service'e `rating-summaries:read game-references:read`; library-service'e `game-references:read`, ikisi de kullanıcıya bağlı değil), `recommendation-service` (library-service'e `signals:read`; performance-service'e `reference:read`; iki hedef de hesaba bağlı: token `account_id` taşır, hesap `ACTIVE` olmalı). Her istemci **yalnız kendisine tanımlı (hedef, kapsam) çiftleri** için token alır; kimseye varsayılan imtiyaz yoktur. `audience` başka servis ise token o servisin JWKS doğrulamasında geçer (`aud=<servis>-service`, hedefin yapılandırılmış kapsamları, `sub=svc:<istemci>`, 60 sn) ve Auth'un iç uçlarında **geçmez**.

**REQ-04-A (2026-11-06):** Mevcut token ucu seçilen hedefin bütün tanımlı kapsamlarını aynı token'a yazar; istek gövdesine `scope` alanı eklenmedi. Hardware → Performance token'ı `devices:verify summary:read`, Recommendation → Performance token'ı yalnız `reference:read` taşır. Recommendation cihaz doğrulayamaz/özet okuyamaz; Hardware FPS referansını okuyamaz. İkisinde de tek `aud=performance-service` ve tek hedef `account_id` korunur. Yeni ENV/migration yoktur; mevcut `AUTH_HARDWARE_SERVICE_CLIENT_SECRET` ve `AUTH_RECOMMENDATION_SERVICE_CLIENT_SECRET` kullanılır (boşsa istemci kapalıdır).

#### Response — 200 (`service-tokens`, `Cache-Control: no-store`)
```json
{ "accessToken": "…", "tokenType": "Bearer", "expiresIn": 60, "scope": "account:read account:role:write account:status:write" }
```
Token: `typ=svc+jwt`, RS256 (JWKS aynı), `iss=ltz-auth`, **`aud=auth-service`** (yalnız Auth'ta geçer), `sub=svc:<istemci>`, `scope`, `jti`, `iat`/`nbf`/`exp` (60 sn).
`roles`, `sid`, `ver`, `amr` taşınmaz. Token'ı 60 sn dolmadan önce yenileyin; önbelleğe uzun süre almayın.

#### Request Body (`status`)
```json
{ "actorId": "UUID, işlemi yapan yönetici hesabı", "status": "SUSPENDED|BANNED|DISABLED|ACTIVE", "reason": "1-500 karakter", "suspendedUntil": "ISO-8601, yalnız SUSPENDED" }
```

#### Request Body (`roles/grant`, `roles/revoke`)
```json
{ "actorId": "UUID", "role": "PLAYER|CONTENT_CREATOR|GAME_DEVELOPER|MODERATOR|ADMIN", "reason": "1-500 karakter" }
```

#### Davranış
- Servis token'ı kullanıcı yetkisi taşımaz: `actorId` Auth'ta yeniden doğrulanır (hesap var, `ACTIVE` ve `ADMIN` rolünde). Değilse `403 ACTING_ADMIN_INVALID`.
- Kurallar kullanıcı uçlarıyla (`/api/v1/auth/admin/**`) **aynıdır** ve gevşetilmez: kendini değiştirme yasağı, durum geçişleri (`BANNED → ACTIVE` dahil), ADMIN/MODERATOR için TOTP şartı, oturum iptali ve token sürümü artışı, gerekçe + `actorId` ile denetim kaydı.
- Doğrulama kuralları (hepsi zorunlu): imza + `kid`, `typ=svc+jwt`, `iss`, `aud` **yalnız** `auth-service`, `sub=svc:<kayıtlı ve etkin istemci>`, `jti`, `iat`, `nbf`, ömür ≤ 60 sn (bitiş şimdiden ≤ 60 sn ileride), `scope` istemcinin kayıtlı kapsamları içinde.
- Gizli anahtarı boş istemci **devre dışıdır**; `AUTH_ADMIN_SERVICE_CLIENT_SECRET` boşsa token alınamaz (fail-closed). Zayıf (32 karakterden kısa) anahtar veya bilinmeyen kapsam Auth'u açtırmaz.
- Yanlış / bilinmeyen / devre dışı istemci tek yanıt verir (`401 INVALID_CLIENT`), hesap kilidi yoktur (iç ağdaki biri gerçek servisi kilitleyemesin); başarısız denemeler günlüğe anahtarsız yazılır.

#### Hata Durumları
- 400: Doğrulama (bilinmeyen alan, eksik `actorId`/`reason`, geçersiz `clientId`, UUID olmayan `accountId`); `service-tokens` için `SERVICE_ACCOUNT_BINDING_INVALID` (hesaba bağlı kapsamda `accountId` yok ya da bağsız kapsamda verilmiş)
- 401: Kimliksiz, geçersiz/süresi dolmuş/yanlış `aud`·`typ`·`sub`·kapsam dışı servis token'ı (`UNAUTHENTICATED`); `service-tokens` için `INVALID_CLIENT`
- 403: Kapsam yetersiz; `ACTING_ADMIN_INVALID`; `SELF_MODIFICATION_FORBIDDEN`; `service-tokens` için `SERVICE_AUDIENCE_FORBIDDEN` (kimlik doğrulandı ama istemcinin bu hedefe izni yok) ve `SERVICE_TARGET_ACCOUNT_UNAVAILABLE` (hedef hesap yok ya da `ACTIVE` değil)
- 404: Hesap yok (`ACCOUNT_NOT_FOUND`)
- 409: `INVALID_STATUS_TRANSITION`, `TARGET_NOT_ACTIVE`, `ROLE_ALREADY_ASSIGNED`, `ROLE_NOT_ASSIGNED`, `BASE_ROLE_REQUIRED`, `ROLE_REQUIRES_TWO_FACTOR`

#### Bağlantı
Frontend:
Yok (yalnız servisler arası).

Diğer mikroservisler:
social-service, community-service: kendi ortamlarına `AUTH_SOCIAL_SERVICE_CLIENT_SECRET` / `AUTH_COMMUNITY_SERVICE_CLIENT_SECRET` ile aynı değer verilir; olay göndermeden önce `audience` ile hedef servis için token alırlar.
library-service, hardware-service, review-service, recommendation-service: `AUTH_LIBRARY_SERVICE_CLIENT_SECRET` / `AUTH_HARDWARE_SERVICE_CLIENT_SECRET` / `AUTH_REVIEW_SERVICE_CLIENT_SECRET` / `AUTH_RECOMMENDATION_SERVICE_CLIENT_SECRET`. User Service'in alıcı uçları (`POST /internal/v1/privacy/decisions`, `POST /internal/events`) hazır; gerçek Auth token'ıyla uçtan uca doğrulama NOT VERIFIED. Library sinyal ucu henüz yok → PENDING. `user-service` bir istemci değildir: kimseyi çağırmaz, dış veri olayla gelir.
content-service: `AUTH_CONTENT_SERVICE_CLIENT_SECRET` (mevcut değişken; yeni ENV yok). Haber olaylarını (`NewsUpvoted`, `NewsCommented`) göndermeden önce `audience: "notification-service"`, raporları (`ContentReported`, 2026-12-20) göndermeden önce `audience: "admin-service"` ile token alır; ikisinde de yalnız `events:ingest` verilir. Admin, haber moderasyon kararını `clientId: "admin-service"`, `audience: "content-service"` (`events:ingest`) ile gönderir; tanımsız hedef istemi `403 SERVICE_AUDIENCE_FORBIDDEN`.
admin-service: kendi ortamına `AUTH_ADMIN_SERVICE_CLIENT_SECRET` ile aynı değer verilir; `POST /internal/v1/service-tokens` ile token alıp iç uçları çağırır. Admin servisinin kullanıcı kimliği/rolü doğrulaması (yönetici oturumu) Admin'in kendi sorumluluğudur; Auth yalnız `actorId`'yi yeniden doğrular.

#### Test Durumu
UNIT + INTEGRATION (Auth tarafı; Admin tüketici testi yok). REQ-04-A hedef/hesap/kapsam testleri `ServiceAudienceTokenTest` ve `ServiceClientConfigTest` içindedir. Gerçek Performance token kabulü ve güncel kalite sonucu: [auth-integration-06.md](../docs-performance/integration/auth/auth-integration-06.md). `content-service → notification-service` (2026-12-19): `ServiceAudienceTokenTest#contentNotificationIcinYalnizOlayGirisiTokeniAlir` (token `aud=notification-service`, `scope=events:ingest`, `sub=svc:content-service`, rol/hesap claim'i yok; community/admin/auth hedefleri `403`, yanlış anahtar `401`) ve `ServiceClientPropertiesFileTest` PASS; modül `verify` 716 test, kapsam politikası PASS (2026-12-19). 2026-12-20: `content-service → admin-service` ve `admin-service → content-service` (`events:ingest`) çiftleri eklendi; `ServiceAudienceTokenTest` ve `ServiceClientPropertiesFileTest` beklentileri güncellendi, henüz çalıştırılmadı. DEV (2026-12-20): Auth yeniden derlendi; content'in notification ve admin token'ları gerçek teslimlerde kullanıldı (olaylar `SENT`). `admin-service → content-service` token'ı DEV'de NOT VERIFIED (karar verilemedi: yönetici oturumu kullanılamadı).

### AUTH — Giden sözleşmeler

- **Auth → her veri sahibi servis, hesap verisi silme (AUTH-16/17) — Auth tarafı IMPLEMENTED (2026-10-23):** `DELETE /internal/v1/accounts/{accountId}`, Yetkilendirme: Internal. Servis JWT'si (D4, `ServiceTokenIssuer`): başlık `typ=svc+jwt`, RS256 (JWKS); `iss=ltz-auth`, tek `aud=<servis>-service` (ör. `social-service`), `sub=svc:auth-service`, `scope=account:erase`, `account_id=<silinecek hesap>`, ömür 30 sn, `jti`. Hedef servis tümünü bağımsız doğrular; `sub` tam eşleşme ve `account_id` = yoldaki `{accountId}` zorunludur (aksi halde `403`); kullanıcı cookie'sine dayanmaz. İdempotent: `200`/`204` = veri silindi/anonimleştirildi (zaten yoksa da `204`); `202` dahil başka her yanıt başarısızlık sayılır ve tekrarlanır; yönlendirme izlenmez. Hedefler (16): `user, mail, game, library, review, social, messaging, lfp, community, content, event, hardware, recommendation, performance, admin, notification`. Auth'ta onay alan bir iç uç **yoktur**. Test Durumu: UNIT + INTEGRATION (gerçek HTTP).

- **Auth → Mail, `WELCOME` bildirimi — IMPLEMENTED (2026-11-09, MAIL-AUTH-REQ-01):** mevcut `POST /internal/v1/mail/security-notifications` (`scope=mail:send`) ucuna `type=WELCOME`; `locale` User'dan okunabilirse eklenir (aşağıdaki MAIL-AUTH-REQ-02 kaydı), yoksa iki dilli. Tetik: e-posta doğrulaması başarıyla tamamlanınca (`EmailVerificationService`, Steam+e-posta dahil) ve Google ile yeni hesap ilk kez doğrulanmış e-postayla açılınca; **kalıcı kuyruktan teslim** (aşağıdaki kayıt) (Mail hata verse doğrulama/kayıt başarılı kalır). Doğrulanmamış adrese gönderilmez. Tek seferlik: `idempotencyKey = UUID.nameUUIDFromBytes("WELCOME:" + accountId)`; tekrar doğrulama/bağlama ikinci mail üretmez. Mevcut hesaba Google/Steam bağlama `WELCOME` üretmez (hesap yeni değil; bağlamada `EXTERNAL_IDENTITY_LINKED` gider).
- **Auth → Mail, güvenlik bildirimi teslimi (B12) — IMPLEMENTED (2026-12-12, V70):** tüm `security-notifications` türleri, değişikliği yapan işlemin içinde `auth_notification_outbox` tablosuna yazılır (alıcı adresi şifreli). İlk deneme commit sonrası hemen yapılır; `202` dışındaki sonuç ya da erişilememe halinde artan beklemeyle (10 sn → en çok 1 sa) yeniden denenir, teslim edilen satır silinir, 7 günde teslim edilemeyen satır silinir. Teslim en az bir kezdir; `idempotencyKey` yeniden denemelerde aynı kalır, Mail yinelenenleri bununla eler. Mail sözleşmesi değişmedi. **Test Durumu:** `SecurityNotificationRetryTest`, `SecurityNotificationTest`, `SecurityNotificationDeliveryFailureTest`.
- **Auth → User, dil tercihi okuma + Mail'e `locale` — IMPLEMENTED (2026-11-10, MAIL-AUTH-REQ-02; Auth tarafı):** Auth, mail göndermeden hemen önce `GET /internal/v1/users/{userId}/locale` çağırır (`HttpUserLocaleClient`; adres `ltz.auth.deletion.service-urls.user`). Yetkilendirme: Internal; servis JWT'si `typ=svc+jwt`, `aud=user-service`, `sub=svc:auth-service`, `scope=preferences:locale:read`, `account_id=<userId>`, ömür 30 sn. Beklenen yanıt `{"locale":"tr"|"en"}`; başka her şey (404, 4xx/5xx, zaman aşımı, `de` gibi değer, ek alan) "dil bilinmiyor" sayılır ve `locale` Mail'e **hiç gönderilmez** (iki dilli mail). **En iyi çaba:** zaman aşımı en çok 2 sn, mail zaten commit sonrası ayrı iş parçacığında gittiği için kayıt/giriş akışı bloklanmaz. Yalnız başarılı değer hesap başına 60 sn önbelleğe alınır (hata/404 alınmaz; profil sonradan oluşabilir). Dil, adres ve yanıt gövdesi loglanmaz. `HttpMailServiceAdapter` dört Mail ucunun (`verification-codes`, `password-resets`, `account-deletions`, `security-notifications`) gövdesine `locale` ekler. **Yedek dil (arayüz dili, 2026-11-23):** kayıtlı tercih yoksa (kayıt anındaki doğrulama kodu, onboarding öncesi ilk giriş) Auth, isteğin `Accept-Language` başlığındaki ilk dil etiketini kullanır; frontend bu başlığa sitenin dilini (`<html lang>`: `tr`/`en`) yazar. Sıra: (1) User'daki kayıtlı tercih, (2) istek dili, (3) bilinmiyor → iki dilli mail. Başlık güvenilmez girdidir: en çok 128 karakter, ilk etiketin birincil alt etiketi tam eşleşmeyle `tr`/`en` doğrulanır, başka her değer sessizce yok sayılır; ham değer loglanmaz, hiçbir yere kalıcı yazılmaz ve User dil önbelleğine girmez. `Accept-Language` CORS'ta güvenli listededir (Gateway değişikliği gerekmez). Dil, mail kaydına istek iş parçacığında yakalanır (`RequestLocaleFilter`, dört dağıtıcı), teslim ayrı iş parçacığında olduğundan sonradan okunmaz. Yalnız profili olmayan hesap ve başlığı olmayan istek (iç çağrı, bazı tarayıcı yönlendirmeleri) iki dilli kalır. **User tarafı (`GET /internal/v1/users/{userId}/locale`) main'de mevcuttur (`InternalLocaleController`, 2026-11-16 doğrulandı);** uçtan uca DEV'de doğrulandı (2026-11-16, yalnız `AUTH_MAIL_ADAPTER=mail-service` ile): kayıtlı `en` tercihi ile parola sıfırlama maili yalnız İngilizce geldi, WELCOME Mail Service şablonundan gitti; `dev-smtp` adaptöründe bu zincir devre dışıdır. Test Durumu: UNIT (sahte User sunucusu) + DEV uçtan uca.
- **Platform kapısı mekanizması — IMPLEMENTED (2026-11-09):** servis istemcisine `ltz.auth.service-clients.clients.<servis>.targets.mail-service=mail:notify` satırı eklenince `audience=mail-service` token'ı alır (`aud=mail-service`, `sub=svc:<servis>`, `account_id` yok); tanımsız istemci `403 SERVICE_AUDIENCE_FORBIDDEN`. Şu an üretimde hiçbir servise satır tanımlı değildir; `mail:send` Auth'a özel kalır.

Aşağıdakiler Auth'un çağıracağı/yayımlayacağı **PLANNED** sözleşmelerdir; karşı servisin kaydı o servis uygulanırken kendi başlığı altında açılır.

- **Auth → Mail, doğrulama kodu teslimi (MAIL-01) — IMPLEMENTED (2026-10-31, `HttpMailServiceAdapter`; ayrıntılı sözleşme `## MAIL` altında; aynı adaptör `password-resets`, `account-deletions`, `security-notifications` uçlarını da çağırır, `scope=mail:send`, yalnız `202` kabul; `locale` yalnız User'dan okunabilirse gönderilir, aksi halde iki dilli):** `POST /internal/v1/mail/verification-codes`, Yetkilendirme: Internal (Auth'un imzaladığı, `aud=mail-service` sınırlı servis JWT'si — D4, Faz 2). Gövde: `idempotencyKey` (UUID, kod kaydı kimliği), `accountId`, `recipientEmail`, `code`, `validitySeconds`, `locale` (`tr`/`en`, açık konu). Mail Service yalnız teslim eder; kodu düz metin olarak kalıcı tutmaz (`payload_encrypted`, gönderim sonrası temizleme) ve loglamaz. `202` = teslim kuyruğa alındı; diğer her yanıt Auth'ta teslim başarısızlığı sayılır. Kimlik doğrulaması olmadan bu uç açılmaz.
- **Auth → User, `UserRegistered` olayı:** Hesap `ACTIVE` olduktan **sonra** (kayıt anında değil) outbox ile yayımlanır. Alanlar: `eventId`, `accountId`, `username`, `occurredAt`. User Service profili `accountId` ile idempotent oluşturur; parola, e-posta doğrulama durumu ve rol User'a taşınmaz. Teslim yalnız `ltz.auth.events.targets` (`AUTH_EVENT_TARGETS`) içinde `user` varsa yapılır.

## USER

Sorumlu: Kerem · Gateway: `/api/v1/user/**` · Görevler: USER-

> Açık uçlar (2026-10-30, LTZ-KER-USER-02): `GET /api/v1/user/profiles/**` ve `GET /api/v1/user/media/*` misafire açıktır (token varsa doğrulanır); diğer tüm `/api/v1/user/**` uçları kimlik ister. Görünürlük kuralı tektir: "Gizlilik ayarlarım" kaydındaki tablo.
>
> Kimlik doğrulama (2026-10-30, LTZ-KER-USER-01 faz 1a): Kullanıcı uçları Auth'un RS256 imzasını JWKS ile, `typ=at+jwt`, `iss`, `aud` ⊇ `ltz-api`, UUID `sub` ve zorunlu `exp`/`nbf`/`iat` alanlarını doğrular; `iat` eksikse token reddedilir. İç uçlar (`/internal/**`) yalnız `typ=svc+jwt`, `aud=user-service` servis token'ı kabul eder; kullanıcı token'ı iç uçta, servis token'ı kullanıcı uçlarında geçmez. Mevcut `AUTH_SERVICE_URL`, `JWT_ISSUER`, `JWT_AUDIENCE` kullanılır, yeni ENV yoktur. Tanımsız her yol `denyAll`. Gerçek Auth token'ıyla uçtan uca doğrulama **NOT VERIFIED**.

> Silinmiş hesap (V77): Hesap silme ucu çağrıldıktan sonra o hesap için profil **yeniden oluşturulmaz**. Token'ın kalan ömründe profil açan ya da yazan istekler (`GET`/`PATCH` profil, görsel yükleme, gizlilik, tercih ve rıza güncelleme, onboarding) `404 PROFILE_NOT_FOUND` alır.

### USER — Kendi profilimi getir (USER-01)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/me

#### Yetkilendirme
Authenticated (Owner). `userId` yalnız token'ın `sub` değerinden alınır; istekte kimlik alanı yoktur.

#### Response — 200
Profil yoksa varsayılan değerlerle **oluşturulur** (Auth'un `UserRegistered` olayı gecikmiş ya da henüz hedef açılmamış olsa da kullanıcı 404 görmez; eşzamanlı ilk isteklerde tek satır oluşur). `Cache-Control: no-store`.
```json
{
  "userId": "UUID",
  "username": "string | null (Auth'tan UserRegistered olayıyla gelen kopya; olay gelene kadar null)",
  "displayName": "string 2-32 | null (yeni adlar en çok 15; 2026-12-14 öncesi kaydedilenler 32'ye kadar olabilir)",
  "bio": "string ≤500 | null",
  "playerTypes": ["CASUAL | COMPETITIVE | STORY | SOCIAL | COLLECTOR | EXPLORER | COMPLETIONIST | STRATEGIST | TEAM_PLAYER | CREATIVE | SPEEDRUNNER | HARDCORE (en çok 5)"],
  "favoriteGenres": ["katalog kodu (en çok 10)"],
  "favoritePlatforms": ["katalog kodu (en çok 10)"],
  "country": "ISO 3166-1 alpha-2 | null",
  "avatar": { "small": "/api/v1/user/media/<anahtar>-s.jpg", "large": "/api/v1/user/media/<anahtar>.jpg", "animated": false },
  "cover": { "small": "...", "large": "...", "animated": false },
  "memberSince": "ISO-8601 (üyelik tarihi: Auth'un UserRegistered olayındaki occurredAt, yani hesabın ACTIVE olduğu an; olay gelene kadar profilin açıldığı an)",
  "onboardingCompletedAt": "ISO-8601 | null",
  "updatedAt": "ISO-8601",
  "version": 0
}
```
`avatar`/`cover` görsel yoksa `null`. `memberSince` her zaman doludur; `UserRegistered` olayı sonradan gelirse daha erken bir zamanla düzeltilir, ileri alınmaz (gelecekteki zaman şimdiyle sınırlanır). Adresler **değişmezdir** (her yükleme yeni adres alır) ve herkese açıktır; ayrıntı: "Profil görseli yükle" kaydı. GIF'te `small` ve `large` aynı dosyadır.

Yanıt e-posta, hesap durumu veya kimlik bilgisi içermez.

#### Hata Durumları
- 401: Token yok/geçersiz (imza, `iss`, `aud`, `typ`, süre, `iat`, UUID olmayan `sub`); servis token'ı
- 404: `PROFILE_NOT_FOUND`: hesabın verisi silinmiş (profil yeniden oluşturulmaz)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `MeControllerTest`, eşzamanlı ilk istek ve token saldırı matrisi dahil). Gerçek Auth token'ıyla uçtan uca: NOT VERIFIED.

### USER — Profil güncelle (USER-02)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
PATCH /api/v1/user/me/profile

#### Yetkilendirme
Authenticated (Owner). Başka kullanıcının profilini değiştiren bir yol yoktur.

#### Request Body
Gönderilmeyen ya da `null` alan **değişmez**; metin alanında `""`, liste alanında `[]` alanı **temizler**. Tanımsız alan (ör. `userId`, `accountStatus`) `400` döner (`fail-on-unknown-properties`). Gövde en fazla 16 KB.
```json
{
  "version": "long ≥ 0, zorunlu: istemcinin son gördüğü sürüm",
  "displayName": "string 2-15 Unicode kod noktası (kayıtlı ad değiştirilmeden gönderilirse 32'ye kadar kabul edilir)",
  "bio": "string ≤500 kod noktası (düz metin; satır sonu \\n serbest)",
  "country": "ISO 3166-1 alpha-2 (küçük harf kabul, büyük harfe çevrilir)",
  "playerTypes": ["CASUAL | COMPETITIVE | STORY | SOCIAL | COLLECTOR | EXPLORER | COMPLETIONIST | STRATEGIST | TEAM_PLAYER | CREATIVE | SPEEDRUNNER | HARDCORE (en çok 5)"],
  "favoriteGenres": ["^[a-z0-9][a-z0-9_-]{0,47}$, en çok 10"],
  "favoritePlatforms": ["^[a-z0-9][a-z0-9_-]{0,47}$, en çok 10"]
}
```
Metinler Unicode NFC'ye çevrilir ve kırpılır; denetim, biçim (bidi/sıfır genişlik), özel kullanım karakterleri ve `nbsp` reddedilir. **Görünen ad (2026-12-14):** yeni ya da değişen ad en çok 15 kod noktasıdır ve küfür içeremez (Türkçe/İngilizce kelime listesi, kelime bazlı; LFP ilan filtresiyle aynı liste). Kayıtlı ad aynen geri gönderilirse bu iki kural uygulanmaz; böylece eski 32 karakterlik adlar diğer alanların kaydını engellemez. Oyuncu türü sınırı 2'den 5'e çıktı (V78). Biyografi HTML'e çevrilmeden **düz metin** saklanır: istemci onu yalnız metin olarak göstermelidir. Listeler küçük/büyük harf normalize edilir, yinelenenler birleştirilir.

#### Response — 200
`GET /me` ile aynı gövde (güncel `version` dahil). Değişiklik yoksa `version` artmaz.

#### Hata Durumları
- 400: Doğrulama (`VALIDATION_FAILED`, `INVALID_DISPLAY_NAME`, `DISPLAY_NAME_NOT_ALLOWED`, `INVALID_BIO`, `BIO_NOT_ALLOWED` (2026-12-17: yeni ya da değişen biyografi küfür içeremez; kelime bazlı, görünen adla aynı liste; kayıtlı biyografi değişmeden gönderilirse denetlenmez), `INVALID_COUNTRY`, `INVALID_PLAYER_TYPES`, `INVALID_FAVORITE_GENRES`, `INVALID_FAVORITE_PLATFORMS`), bozuk JSON, tanımsız alan
- 401: Token yok/geçersiz
- 409: `CONCURRENT_MODIFICATION`: `version` güncel değil ya da eşzamanlı güncelleme
- 413: Gövde 16 KB'ı aşıyor (`PAYLOAD_TOO_LARGE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/profile

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `MeControllerTest`, `ProfileTextTest`; eşzamanlı güncellemede yalnız biri başarılı).

### USER — Profil görseli yükle: avatar ve kapak (USER-03, USER-04)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/user/me/avatar
PUT /api/v1/user/me/cover

#### Yetkilendirme
Authenticated (Owner). Kimlik yalnız token'dan gelir; çerez/başlık/gövdedeki kimlik okunmaz.

#### Request Body
**Ham gövde**: gövde görselin kendisidir (multipart değil). `Content-Type` yalnız `image/jpeg`, `image/png` veya `image/gif` olabilir; başka tür `415`. Bildirilen tür gerçek içerikle (ilk baytlar / magic byte) **uyuşmak zorundadır**; SVG, HTML ve tanınmayan her içerik `400`. Gövde boyutu akış sırasında sınırlanır:

| Tür | En büyük yükleme | Kenar / piksel sınırı | Çıktı |
| --- | --- | --- | --- |
| Avatar JPEG/PNG | 2 MB | ≤ 8000 px kenar, ≤ 40 MP | Ortadan kare kırpılır; büyük 512 px, küçük 128 px; **büyütülmez** |
| Kapak JPEG/PNG | 4 MB | ≤ 8000 px kenar, ≤ 40 MP | En-boy oranı korunur, 1600×1600 içine sığdırılır (büyük) ve 800×800 içine (küçük); **büyütülmez** |
| Avatar GIF | 2 MB | ekran ≤ 512×512, ≤ 100 kare | Yeniden kodlanmaz, tek dosya |
| Kapak GIF | 4 MB | ekran ≤ 1600×1600, ≤ 100 kare | Yeniden kodlanmaz, tek dosya |

JPEG/PNG sunucuda yeniden kodlanır: EXIF/konum bilgisi ve gizli (polyglot) içerik temizlenir, JPEG'in EXIF yönlendirmesi uygulanır (telefon fotoğrafı yan dönük görünmez). Saydamlığı olmayan görsel progressive JPEG (kalite 0,85), saydam piksel içeren PNG olarak kalır. GIF'te yalnız kare verisi, süre/saydamlık bloğu ve döngü bloğu korunur; yorum ve diğer uygulama blokları atılır.

#### Response — 200
Güncel profil (`GET /me` ile aynı gövde; `avatar` ya da `cover` dolu). `Cache-Control: no-store`. Yükleme eski görseli değiştirir; eski dosyalar commit sonrası silinir.

#### Hata Durumları
- 400: `INVALID_IMAGE` (SVG/HTML/tanınmayan içerik, bildirilen tür içerikle uyuşmuyor, bozuk/kesik/CMYK görsel, bozuk GIF yapısı), `INVALID_IMAGE_DIMENSIONS` (kenar/piksel/kare sayısı ya da GIF ekranı sınırı aşıldı), `MALFORMED_REQUEST` (boş gövde)
- 401: Token yok/geçersiz; servis token'ı; çerezle kimlik
- 409: `CONCURRENT_MODIFICATION`: aynı kullanıcı aynı türü eşzamanlı yükledi
- 413: Gövde tür sınırını aşıyor (`PAYLOAD_TOO_LARGE`)
- 415: `Content-Type` jpeg/png/gif değil
- 429: `MEDIA_RATE_LIMITED`: kullanıcı başına saatte en çok 10 yükleme (değiştirilenler dahil)
- 503: `MEDIA_BUSY` (aynı anda en çok 2 görsel işlenir; sıra 3 sn içinde boşalmadı), `MEDIA_STORAGE_UNAVAILABLE` (depo yazılamadı; hiçbir kalıntı bırakılmaz)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/avatar ve /api/v1/user/me/cover (`fetch` ile `body: file`, `Content-Type: file.type`).

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ve geçici disk; `MediaControllerTest` 23, `ImageIoInspectorTest`, `GifSanitizerTest`, `ExifOrientationTest`, `LocalFileMediaStorageTest`, `MediaCleanupServiceTest`).

### USER — Profil görseli kaldır (USER-03, USER-04)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/user/me/avatar
DELETE /api/v1/user/me/cover

#### Yetkilendirme
Authenticated (Owner).

#### Response — 204
Gövde yok. Görsel profilden kalkar ve dosyaları silinir; görsel yoksa da `204` (idempotent). Dosya silme geçici olarak başarısız olursa görsel yine profilden kalkar, dosya zamanlanmış temizleyici (5 dk) tarafından silinir.

#### Hata Durumları
- 401: Token yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/avatar ve /api/v1/user/me/cover

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`MediaControllerTest`, `MediaCleanupServiceTest`, `MediaCleanupWorkerTest`).

### USER — Profil görselini oku (herkese açık)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend, diğer servislerin istemcileri (adres bir yıl önbelleğe alınabilir)

#### Endpoint
GET /api/v1/user/media/{fileName}

#### Yetkilendirme
Public (kimlik gerekmez; misafir kartında da görünür). Adres, 128 bitlik rastgele anahtardır ve profil yanıtlarındaki `avatar`/`cover` alanlarından alınır; liste uç noktası yoktur.

#### Path Parameters
- fileName: `^[0-9a-f]{32}(-s)?\.(jpg|png|gif)$`, zorunlu. `-s` küçük sürümdür (GIF'te yok).

#### Response — 200
Görselin baytları. Başlıklar: `Content-Type: image/jpeg|png|gif`, `Cache-Control: max-age=31536000, public, immutable`, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`, `Content-Disposition: inline`. **Veritabanına gitmez**: okuma yalnız diskten yapılır. Adres değişmezdir; görsel değiştirilince ya da kaldırılınca eski adres `404` olur (daha önce önbelleğe alan istemci süre dolana kadar görebilir).

#### Hata Durumları
- 404: `MEDIA_NOT_FOUND`: geçersiz ad deseni, büyük harf, tanımsız uzantı ya da dosya yok (hepsi aynı yanıt; yol atlatma denemeleri dahil)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/media/{fileName}

Diğer mikroservisler:
Diğer servisler görsel baytlarını kopyalamaz; yalnız bu adresi taşır.

#### Test Durumu
UNIT + INTEGRATION (`MediaControllerTest`, `LocalFileMediaStorageTest`: yol atlatma).

### USER — Hesap verisi silme (Internal, Auth → User)

Durum: IMPLEMENTED (alıcı taraf)
Sorumlu: Kerem
Tüketici servisler: auth-service (hesap silme koordinasyonu, `ltz.auth.deletion.targets` içinde `user` var)

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. Gateway'e açık **değildir** (`/internal/**` route edilmez). Yalnız Auth'un imzaladığı **servis token'ı** (`docs-auth/servis-sozlesmeleri.md` §3.1): `typ=svc+jwt`, RS256/JWKS, `iss=ltz-auth`, `aud` ⊇ `user-service`, `jti` zorunlu, `scope` ⊇ `account:erase` (yoksa `403`), `sub` **tam olarak** `svc:auth-service` (`403`), `account_id` yoldaki `{accountId}` ile **aynı** (eksik/farklı `403`), `exp - iat ≤ 60 sn` ve `iat` zorunlu. Kullanıcı token'ı bu uçta kabul edilmez.

#### Path Parameters
- accountId: UUID, zorunlu — silinecek hesap

#### Response — 204
Gövde yok. Önce hesabın **tüm** profil görseli dosyaları (güncel olanlar ve silinmeyi bekleyenler dahil) diskten silinir; sonra tek transaction'da profil satırı silinir (görsel üst veri satırları FK `ON DELETE CASCADE` ile gider). **İdempotenttir:** veri yoksa, ikinci çağrıda ya da bilinmeyen hesapta da `204`. Başka hesapların verisine dokunulmaz. `inbox_events` hesap kimliği taşımadığı için silinecek veri içermez. Aynı transaction'da `erased_accounts` tablosuna yalnız hesap kimliği ve silinme zamanı yazılır; böylece kalan token ömründeki istekler ve gecikmiş olaylar profili geri getiremez.

Dosyalar silinemezse (depo erişilemez) **hiçbir veri satırı silinmez** ve `503 ACCOUNT_ERASURE_PENDING` döner; Auth yeniden dener. Bu yüzden `204` her zaman "kişisel veri kalmadı" demektir.

#### Hata Durumları
- 400: Geçersiz `accountId` (`MALFORMED_REQUEST`)
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `iss`/`aud`/`typ`; süresi dolmuş, 60 sn'den uzun ömürlü ya da `iat`/`jti` eksik; `sub` `svc:` ile başlamıyor; bozuk/yanlış anahtarlı imza; `alg=none`/HS256; bilinmeyen `kid`
- 403: `account:erase` kapsamı yok; `sub` `svc:auth-service` değil; `account_id` yok ya da yoldaki hesapla aynı değil (hiçbir şey silinmez); bu yolda başka yöntem ya da başka iç yol
- 500: Beklenmeyen sunucu hatası
- 503: `ACCOUNT_ERASURE_PENDING`: görsel dosyaları silinemedi, hiçbir veri silinmedi; Auth yeniden dener

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth, silme onaylandığında bu ucu `${USER_SERVICE_URL}/internal/v1/accounts/{accountId}` adresine çağırır. Gerçek Auth token'ıyla canlı silme **NOT VERIFIED**.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `AccountErasureTest` 18 test: rehberdeki 17 senaryo + büyük/küçük harf UUID, Auth `ServiceTokenIssuer` biçimi uyumluluğu dahil; `AccountErasureStorageFailureTest` depo hatasında 503 ve satırların korunması; `MediaControllerTest` görsel dosyalarının silindiğini doğrular).

### USER — Servisler arası olay girişi (Internal)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler (üretici olarak): auth-service; social-service (T6, henüz göndermiyor); library-service ve review-service (önerilen sözleşme T7, henüz göndermiyor).

#### Endpoint
POST /internal/events

#### Yetkilendirme
Internal. Gateway'de **route edilmez**. `typ=svc+jwt`, `aud=user-service`, `scope` ⊇ `events:ingest` (yoksa `403`); token'ın `sub` değeri zarftaki `producer` ile tam olarak `svc:<producer>` olmalı (bir servis başkası adına olay yayınlayamaz, `403`). Auth olaylarında token ayrıca olayın hesabına bağlıdır: `account_id` claim'i `aggregateId` ile aynı olmalı (`403`). Kullanıcı token'ı `401`.

#### Request Body (olay zarfı, docs/architecture.md §6.2)
Zarfta tanımsız alan reddedilir. Gövde en fazla 16 KB.
```json
{
  "eventId": "UUID (tekilleştirme anahtarı)",
  "eventType": "UserRegistered | AccountStatusChanged | AccountEmailChanged | ExternalIdentityLinked | ExternalIdentityUnlinked",
  "eventVersion": 1,
  "occurredAt": "ISO-8601 UTC",
  "producer": "auth-service",
  "aggregateId": "UUID (hesap)",
  "payload": { }
}
```
**Kabul edilen olaylar** (hepsi yalnız `producer=auth-service`; farklı üretici `400 EVENT_PRODUCER_MISMATCH`):
- `UserRegistered`: `{ "accountId": "UUID = aggregateId", "username": "^[A-Za-z0-9_]{3,20}$" }`. Profili açar ya da var olan profile kullanıcı adı kopyasını yazar; **hesap durumunu değiştirmez**. Zarftaki `occurredAt` üyelik tarihi (`memberSince`) olarak saklanır: yalnız boşsa ya da daha erken bir zaman gelirse yazılır, gelecekteki zaman şimdiyle sınırlanır.
- `AccountStatusChanged`: `{ "accountId": "UUID = aggregateId", "status": "ACTIVE | SUSPENDED | BANNED | DISABLED | ..." }`. Profil varsa durumu günceller; **eski olay yeni durumu ezemez** (`occurredAt` karşılaştırılır). Profil yoksa yalnız kısıtlayıcı durumlar (`SUSPENDED`, `BANNED`, `DISABLED`) kaydedilir (askıdaki hesap sonradan görünür hale gelmesin); `ACTIVE` için profil ilk kullanımda zaten `ACTIVE` açılır. Tanınmayan durum adı profili değiştirmez. `DELETION_REQUESTED` (Auth, silme onayında) profili görünmez yapar ve aramadan düşürür; başarılı vazgeçmede gelen `ACTIVE` geri açar. Profil yokken `DELETION_REQUESTED` kaydedilmez.
- `AccountEmailChanged`: `{ "accountId": "UUID = aggregateId" }`. Yük doğrulanır, etkisi yoktur (User e-posta tutmaz; yeni adres olayda gelmez).
- `FriendshipChanged` (yalnız `social-service`): `{ "userLowId": "UUID", "userHighId": "UUID", "change": "ADDED | REMOVED" }`. social-service'in mevcut olay kaydıyla aynıdır. Arkadaşlık yansımasını günceller.
- `UserBlocked` / `UserUnblocked` (yalnız `social-service`): `{ "blockerId": "UUID", "blockedId": "UUID" }` (farklı olmalı). Engel yansımasını günceller; engel iki yönde uygulanır.
- `LibrarySummaryChanged` (yalnız `library-service`, **önerilen sözleşme**): `{ "userId": "UUID = aggregateId", "collectionCount": int ≥ 0, "completedCount": int ≥ 0, "favoriteCount": int ≥ 0 }`. **Mutlak** sayılar (fark değil).
- `ReviewSummaryChanged` (yalnız `review-service`, **önerilen sözleşme**): `{ "userId": "UUID = aggregateId", "reviewCount": int ≥ 0 }`. Mutlak sayı.
- Yansıma ve sayaç yazmaları son-durum upsert'üdür: aynı ilişki/kullanıcı için `occurredAt`'i daha eski olay yeni durumu **ezmez** (sıra bozuk teslime dayanıklı). Kaldırılan arkadaşlık/engel satırı `active=false` olarak kalır ki gecikmiş eski bir "eklendi" olayı onu geri getiremesin. Sayılar ondalık/metin/negatif ise `400`.
- Bilinmeyen `eventType` başarıyla yok sayılır (`IGNORED`), kaydedilmez, üretici yeniden denemez. `eventVersion` ≠ 1 `400`.

#### Response — 200
```json
{
  "eventId": "UUID",
  "outcome": "PROCESSED | DUPLICATE | IGNORED"
}
```
Olay `inbox_events` tablosunda `eventId` ile tekilleştirilir ve etkisiyle **aynı transaction'da** uygulanır: aynı `eventId` ikinci kez gelirse (eşzamanlı teslim dahil) `DUPLICATE` döner ve hiçbir şey değişmez. Geçersiz yük işlenmiş diye kaydedilmez, aynı olay düzeltilmiş yükle sonra işlenebilir. Olay yükü ve hesap kimliği tabloya yazılmaz.

Verisi silinmiş hesaba ait olay `PROCESSED` döner (üretici yeniden denemez) ama hiçbir veri yazmaz. İşlenmiş `inbox_events` satırları 30 gün sonra temizlenir.

#### Hata Durumları
- 400: Zarf doğrulama hatası (`VALIDATION_FAILED`), üretici-olay uyuşmazlığı (`EVENT_PRODUCER_MISMATCH`), geçersiz yük ya da `accountId` ≠ `aggregateId` (`INVALID_EVENT`), desteklenmeyen sürüm, tanımsız zarf alanı
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `aud`
- 403: `events:ingest` kapsamı yok; `sub` ≠ `svc:<producer>`; Auth olayında `account_id` ≠ `aggregateId` ya da yok; GET gibi başka yöntem
- 413: Gövde 16 KB'ı aşıyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth, `ltz.auth.events.targets` (ortam değişkeni `AUTH_EVENT_TARGETS`) listesine `user` eklenince olayları bu uca iletir (`docs-user/integration/auth/auth-service-talepleri/auth-requests-01.md`). Hedef eklenene kadar Auth hiçbir olay yazmaz. Gerçek Auth token'ıyla uçtan uca: **NOT VERIFIED**.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `InternalEventTest` 27 test: tekilleştirme, eşzamanlı teslim, sıra bozukluğu, üretici/hesap bağı, geri alma, doğrulama; `ProjectionEventTest` 8 test: arkadaşlık/engel ve özet olayları, sıra bozukluğu, üretici kuralları). Gerçek social/library/review üreticileriyle uçtan uca: NOT VERIFIED.

### USER — Gizlilik ayarlarım (USER-06)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/me/privacy
PUT /api/v1/user/me/privacy

#### Yetkilendirme
Authenticated (Owner). Kimlik yalnız token'dan.

#### Request Body (PUT)
Ayarların **tamamı** zorunludur; tanımsız alan ve değer `400`.
```json
{
  "version": "long ≥ 0, zorunlu: son görülen sürüm; hiç kaydedilmemişse 0",
  "friendsList": "PUBLIC | FRIENDS | PRIVATE",
  "library": "PUBLIC | FRIENDS | PRIVATE",
  "hardware": "PUBLIC | FRIENDS | PRIVATE",
  "performance": "PUBLIC | FRIENDS | PRIVATE",
  "guestProfileAccess": "BASIC | DETAILED"
}
```

#### Response — 200
Aynı alanlar ve güncel `version`. Ayar hiç kaydedilmemişse `GET` varsayılanları döner (okuma satır oluşturmaz): `friendsList=FRIENDS`, `library=PUBLIC`, `hardware=FRIENDS`, `performance=PRIVATE`, `guestProfileAccess=BASIC`, `version=0`. İlk `PUT` sürüm 0 ile yazar; sonraki her değişiklik sürümü artırır, değişiklik yoksa artırmaz. `Cache-Control: no-store`.

**Görünürlük kuralı** (tüm uçlarda tek kural, `PrivacyRules`):

| İzleyici | PUBLIC | FRIENDS | PRIVATE |
| --- | --- | --- | --- |
| Sahip | evet | evet | evet |
| Arkadaş | evet | evet | hayır |
| Giriş yapmış üye | evet | hayır | hayır |
| Misafir | yalnız `DETAILED` | hayır | hayır |

Aralarında herhangi bir yönde engel olan izleyici profili hiç göremez. Profil bütünüyle gizlenemez: temel kart (ad, avatar, kapak) her zaman görünür.

#### Hata Durumları
- 400: `VALIDATION_FAILED`, tanımsız alan/değer, negatif sürüm
- 401: Token yok/geçersiz; servis token'ı
- 409: `CONCURRENT_MODIFICATION`: sürüm güncel değil ya da eşzamanlı ilk kayıt
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/privacy. Hesap ayarları sayfası: `/profile/settings` (`/tr/profil/ayarlar`, `/en/profile/settings`), `features/user/components/account-settings.tsx`

Diğer mikroservisler:
Ayarlar diğer servislere "Gizlilik kararı" iç ucuyla verilir.

#### Test Durumu
UNIT + INTEGRATION (`PrivacyControllerTest`, `PrivacyRulesTest` tam matris).

### USER — Açık profil (USER-05, USER-12)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/profiles/{userId}
GET /api/v1/user/profiles/by-username/{username}

#### Yetkilendirme
Public + isteğe bağlı kimlik. Token yoksa izleyici **misafirdir**; token varsa doğrulanır ve **geçersiz token misafir sayılmaz, `401`** olur. Servis token'ı `401`.

#### Path Parameters
- userId: UUID
- username: `^[A-Za-z0-9_]{3,20}$` (büyük/küçük harfe duyarsız); desene uymayan değer `404`

#### Response — 200
```json
{
  "userId": "UUID",
  "username": "string | null",
  "displayName": "string | null",
  "avatar": { "small": "...", "large": "...", "animated": false },
  "cover": null,
  "details": {
    "bio": "string | null", "playerTypes": [], "favoriteGenres": [], "favoritePlatforms": [], "country": "TR | null",
    "steam": { "steamId": "76561198000000000", "profileUrl": "https://steamcommunity.com/profiles/..." }
  },
  "visible": { "friendsList": false, "library": true, "hardware": false, "performance": false },
  "summary": {
    "friends": { "status": "AVAILABLE | HIDDEN | UNAVAILABLE", "count": 12 },
    "library": { "status": "AVAILABLE | HIDDEN | UNAVAILABLE", "collection": 40, "completed": 12, "favorite": 5 },
    "reviews": { "status": "AVAILABLE | HIDDEN | UNAVAILABLE", "count": 7 }
  }
}
```
- Temel kart (`userId`, `username`, `displayName`, `avatar`, `cover`) her zaman doludur.
- `details`: üye/arkadaş/sahip için dolu; misafir için yalnız sahip `guestProfileAccess=DETAILED` yaptıysa, aksi halde `null`. `details.steam` yalnız sahibi Steam bağlantısını profilde göstermeyi seçtiyse doludur, aksi halde `null`.
- `visible`: izleyicinin görebileceği bölümler; istemci diğer servislere (Social, Library, Hardware, Performance) yalnız bunlar için gider. O servisler de kararı kendi tarafında yeniden uygular.
- `summary` (USER-12): sayı yalnız `AVAILABLE` iken doludur. `HIDDEN` = izleyici göremez, `UNAVAILABLE` = kaynak servisten henüz veri yok (sayı **uydurulmaz**). Arkadaş sayısı Social yansıması güvenilir ilan edilene kadar (`ltz.user.social.projection-enabled`) `UNAVAILABLE`; incelemeler herkese açık UGC olduğundan `PUBLIC` bölüm kuralıyla gösterilir.
- E-posta, hesap durumu, kimlik bilgisi yoktur. `Cache-Control: no-store, private` (yanıt izleyiciye göre değişir).

#### Hata Durumları
- 400: Geçersiz `userId`
- 401: Geçersiz/süresi dolmuş token; servis token'ı
- 404: `PROFILE_NOT_FOUND`: profil yok, hesap yasaklı/devre dışı/silinmekte/doğrulanmamış **ya da** izleyiciyle arasında herhangi bir yönde engel var (hepsi aynı yanıt). Askıdaki (`SUSPENDED`) hesap görünür.
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/profiles/{userId} ve /api/v1/user/profiles/by-username/{username}

Diğer mikroservisler:
Arkadaşlık/engel ve özet sayıları olaylardan gelen yansımadır; bu uç hiçbir servisi senkron çağırmaz.

#### Test Durumu
UNIT + INTEGRATION (`PublicProfileControllerTest` 12, `SocialProjectionTrustedTest`).

### USER — Toplu profil kartı

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend (arkadaş listesi, mesaj listesi gibi kimlik listelerine ad/avatar eklemek için); Review frontend'i (inceleme kartında yazar adı/avatarı; Review yanıtındaki `authorUserId` buradan çözülür); Content frontend'i (haber listesinde yazar adı, misafir dahil)

#### Endpoint
POST /api/v1/user/profiles/batch

#### Yetkilendirme
Public (misafire açık). Token gönderilirse doğrulanır; geçersiz token `401`. Misafirde engel ilişkisi uygulanmaz; kart yalnız temel profil bilgisidir (ad, kullanıcı adı, avatar), misafirin tekli açık profilde zaten gördüğünden fazlası dönmez.

#### Request Body
```json
{ "userIds": ["UUID (1-50 adet; yinelenenler tek sayılır)"] }
```

#### Response — 200
```json
{ "items": [ { "userId": "UUID", "username": "string | null", "displayName": "string | null", "avatar": { "small": "...", "large": "...", "animated": false } } ] }
```
İstek sırası korunur. Olmayan, yasaklı/devre dışı hesaplar ve (giriş yapmış izleyicide) izleyiciyle engel ilişkisi olanlar **sessizce atlanır** (hangisi olduğu sızdırılmaz). Askıdaki hesap listelenir. Tüm kart verisi en çok üç sorguyla okunur (N+1 yok). `Cache-Control: no-store, private`.

**Gizlilik:** kart yalnız hesap durumuna ve çift yönlü engele bakar; profil gizlilik ayarına (gizli/arkadaşlara açık profil) **bakmaz**. Profili gizli olan kullanıcının adı ve avatarı bu uçta yine görünür (içerik herkese açık olduğu için `REVIEW_AUTHOR` kuralıyla aynı). Gizlilik ayarına tabi alanlar (biyografi, kitaplık vb.) bu uçta dönmez. Yanıtta görünmeyen kimlik için kayıt yoktur ("visible:false" gibi bir işaret döndürülmez).

**İstemci notları (kod okumasıyla doğrulandı, canlı Gateway testi NOT VERIFIED):** Gateway çerezli, GET dışı isteklerde çerez/`X-XSRF-TOKEN` eşleşmesi arar; bu `POST` okuma anlamı taşısa da muaf değildir (`403 CSRF_TOKEN_INVALID`). Gateway `PublicRateLimitFilter` herkese açık `/api/v1/user/profiles/` yollarını (bu uç dahil) IP başına sınırlar; User Service'te ayrıca kota yoktur. `avatar.small`/`avatar.large` Gateway'e göreli yoldur (`/api/v1/user/media/<anahtar>`), oturum gerektirmez; `small` yoksa `large` dosyası döner.

#### Hata Durumları
- 400: `VALIDATION_FAILED` (boş liste, 50'den fazla kimlik, geçersiz UUID)
- 401: Geçersiz token (token yoksa misafir olarak yanıtlanır)
- 413: Gövde 16 KB'ı aşıyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/profiles/batch

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`PlayerSearchTest`: misafir erişimi dahil). Gateway üzerinden canlı misafir çağrısı NOT VERIFIED.

### USER — Oyuncu arama (USER-11)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/search?q={metin}

#### Yetkilendirme
Authenticated. **Misafir arama yapamaz** (`401`; kullanıcı listesinin toplu çekilmesine karşı).

#### Query Parameters
- q: string, zorunlu; kırpıldıktan sonra 2-32 karakter, denetim/biçim karakteri yok

#### Response — 200
Toplu kart ile aynı gövde (`items`), **en çok 20** sonuç; sayfalama yok (sorguyu daraltın). Kullanıcı adı **ya da** görünen ad **önekiyle** eşleşir; büyük/küçük harfe duyarsızdır ve Türkçe `ı/I/İ/i` aynı sayılır. `%`, `_`, `\` joker değil düz karakterdir. Yalnız `ACTIVE` hesaplar döner: askıdaki, yasaklı ve izleyiciyle herhangi bir yönde engeli olan hesaplar çıkmaz. Sıra: kullanıcı adı (yoksa sonda), görünen ad. Kısmi `text_pattern_ops` indeksleri kullanılır; ayrı arama servisi yoktur.

**Hız sınırı:** kullanıcı başına (doğrulanmış token'ın `sub` değeri) dakikada en çok 30 arama (`ltz.user.search-limit.per-minute`). Sayaç User Service örneğinin belleğindedir: yeniden başlatmada sıfırlanır, çok örnekli kurulumda örnek başına uygulanır. Geçersiz sorgu (`400`) da sayılır. Aşımda `429` `SEARCH_RATE_LIMITED` ve `Retry-After` (saniye) döner. Toplu kart ucu (`POST /profiles/batch`) bu sınıra dahil değildir.

#### Hata Durumları
- 400: `INVALID_SEARCH_QUERY` (kısa/uzun/yasak karakter), `q` yok
- 401: Token yok/geçersiz
- 429: `SEARCH_RATE_LIMITED` (+ `Retry-After`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/search

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`PlayerSearchTest` 10 test: önek, Türkçe katlama, durum/engel süzgeci, sınır, joker kaçırma, hız sınırı 429 + `Retry-After`; `SearchRateLimiterTest` 3 test: pencere, kullanıcı başına sayaç, sıfırlanma).

### USER — Yönetim paneli profil arama (ADMIN)

Durum: IMPLEMENTED (User tarafı; panel arayüzü ayrı iş)
Sorumlu: Kerem
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
GET /api/v1/user/admin/profiles/search?q={metin}

#### Yetkilendirme
Authenticated + `ROLE_ADMIN` (`SecurityConfig`). `PLAYER`, `MODERATOR` ve diğer roller `403`; token yoksa `401`. Panel, dönen `userId`'yi Auth'taki hesap kimliği olarak kullanır (`GET /api/v1/auth/admin/accounts/{accountId}`); yönetici UUID bilmek zorunda kalmaz.

#### Query Parameters
- q: string, zorunlu; baştaki tek `@` atılır (`@ada` = `ada`), kırpıldıktan sonra 2-32 karakter, denetim/biçim karakteri yok

#### Response — 200
```json
{ "items": [ { "userId": "UUID", "username": "string | null", "displayName": "string | null", "accountStatus": "ACTIVE | SUSPENDED | BANNED | DISABLED | DELETION_REQUESTED | PENDING_VERIFICATION", "memberSince": "ISO-8601 | null" } ] }
```
**En çok 20** sonuç; sayfalama yok. Eşleşme, herkese açık aramayla aynıdır (kullanıcı adı ya da görünen ad önek, büyük/küçük harf duyarsız, Türkçe `ı/I/İ/i` katlaması, `%` `_` `\` joker değil). Fark: hesap durumuna ve engel ilişkisine bakılmaz; askıdaki, yasaklı ve silinme sürecindeki hesaplar da döner. Yalnız ad, durum ve üyelik tarihi verilir (biyografi, gizlilik, tercih, avatar yok). `Cache-Control: no-store, private`. Arama metni günlüğe yazılmaz; yalnız yönetici kimliği ve sonuç sayısı kaydedilir. `accountStatus` Auth'taki durumun User'daki kopyasıdır; doğruluk kaynağı Auth'tur.

#### Hata Durumları
- 400: `INVALID_SEARCH_QUERY` (kısa/uzun/yasak karakter, yalnız `@`), `q` yok
- 401: Token yok/geçersiz
- 403: ADMIN rolü yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: yönetim paneli (hesap arama)
API Gateway üzerinden /api/v1/user/admin/profiles/search

Diğer mikroservisler:
- auth-service (panel, dönen `userId` ile Auth yönetici uçlarını çağırır)

#### Test Durumu
INTEGRATION (`AdminProfileSearchTest`: `@` önekli arama, durum/engel süzgeci yok, sınır ve joker, 400, rol ve misafir erişimi).

### USER — Gizlilik kararı (Internal, Social/Hardware/Library → User)

Durum: IMPLEMENTED (Auth kapsamı ve çağıran→hedef çiftleri hazır, T3 kapandı; tüketicilerle uçtan uca **PENDING**: T6, T7, T8)
Sorumlu: Kerem
Tüketici servisler: social-service (SOC-12), hardware-service (HW-08 `HardwareVisibilityPolicy`), library-service (LIB-11)

#### Endpoint
POST /internal/v1/privacy/decisions

#### Yetkilendirme
Internal. Gateway'de route edilmez. `typ=svc+jwt`, `aud=user-service`, `scope` ⊇ `privacy:read` (yoksa `403`); çağıran (`sub`) yalnız `svc:social-service`, `svc:hardware-service`, `svc:library-service` olabilir (aksi halde `403`). Kullanıcı token'ı `401`. Auth'ta bu kapsam ve üç çağıran→hedef çifti tanımlıdır (`social-service`, `library-service`, `hardware-service` → `user-service`, `privacy:read`); kapsam hesaba bağlı değildir, token isteğinde `accountId` gönderilmez.

#### Request Body
```json
{
  "viewerId": "UUID | null (çağıranın doğruladığı kullanıcı; misafir için null)",
  "field": "FRIENDS_LIST | LIBRARY | HARDWARE | PERFORMANCE | REVIEW_AUTHOR | RECOMMENDATION",
  "ownerIds": ["UUID (1-100; yinelenenler tek)"]
}
```

#### Response — 200
```json
{ "decisions": [ { "ownerId": "UUID", "setting": "PUBLIC | FRIENDS | PRIVATE", "allowed": false, "friends": false } ] }
```
İstek sırasıyla. `setting`: sahibin ayarı (kayıt yoksa varsayılan; yasaklı/devre dışı hesapta `PRIVATE`). `allowed`: izleyici görebilir mi (görünürlük kuralı + engel + hesap durumu). `friends`: izleyici ile sahip arkadaş mı. En çok dört sorgu (N+1 yok).

**`REVIEW_AUTHOR` (HW-USER-REQ-02, yorum/UGC kararı):** profil bölümü değildir; ürün yorumu gibi herkese açık yazar içeriği için kullanılır. Profil gizlilik ayarı (HARDWARE dahil) ve misafir erişimi **uygulanmaz**; `setting` her zaman `PUBLIC`. `allowed` yalnız hesap durumu (yasaklı/devre dışı/silinmekte → `false`, `setting=PRIVATE`) ve çift yönlü engele bağlıdır. Yansıma güvenilir değilken yazar dışında kimseye `allowed=true` dönmez. Toplu kullanım: sayfadaki tüm yazarlar tek istekte (en çok 100) sorulur; çağıran yalnız `allowed=true` yazarların yorumlarını sorgusunun içinde filtreler (sayfa aldıktan sonra eleme yapmaz). Yanıtta eksik kalan sahip, hata, 401/403/429/5xx ve timeout çağıranda ret sayılır.

**`RECOMMENDATION` (LIB-14, öneri amacıyla işleme):** görünürlük değil, kullanıcının açık rızasıdır ([Rızalarım](#user--rızalarım-lib-14)). `allowed=true` için **hepsi** gerekir: `viewerId` = sahip, sahibin profili var ve görünür hesap (ACTIVE/SUSPENDED), sahip `recommendation` rızasını vermiş. **Sahiplik kısayolu uygulanmaz**: rızası olmayan sahip de `allowed=false` alır. Başka izleyici ve misafir her zaman `false`. Social yansımasına bağlı değildir (`projection-enabled` bu alanı etkilemez; arkadaşlık/engel kullanılmaz). `setting` izinliyse `PUBLIC`, değilse `PRIVATE`; `friends` her zaman `false`. Karar her istekte DB'den okunur (önbellek yok): rıza geri çekilince bir sonraki istekte `false`.

**Profili olmayan sahip:** `setting` varsayılan döner, ama sahibi olmayan izleyiciye `allowed` **her zaman `false`** (var olmayan kullanıcı gizli kullanıcıdan ayırt edilemez).

**Fail-closed:** Social yansıması güvenilir ilan edilene kadar (`ltz.user.social.projection-enabled=false`, varsayılan) engel ve arkadaşlık bilinmez; bu yüzden **sahibi olmayan izleyiciye `allowed` her zaman `false`** döner (Hardware sözleşmesi: bilinmeyen karar reddedilir). `setting` yine döner: engel ve arkadaşlığı kendisi bilen Social yalnız `setting`'i kullanabilir. Sahip kendi bölümü için her zaman `allowed=true` alır.

#### Hata Durumları
- 400: `VALIDATION_FAILED` (boş/101+ sahip, alan yok), tanımsız alan değeri
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `aud`
- 403: `privacy:read` kapsamı yok; çağıran izinli değil; başka yöntem (GET)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
social-service, hardware-service ve library-service Auth'tan `aud=user-service`, `scope=privacy:read` servis token'ı alıp bu ucu `${USER_SERVICE_URL}` üzerinden çağırır (Auth çiftleri hazır). Gerçek tüketicilerle uçtan uca: **NOT VERIFIED**.

#### Test Durumu
UNIT + INTEGRATION (`PrivacyDecisionTest` 8, `SocialProjectionTrustedTest` 3, `PrivacyRulesTest` 21, `ConsentsTest` içinde `RECOMMENDATION` ve profilsiz sahip senaryoları).

### USER — Tercihlerim (USER-10)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/me/preferences
PUT /api/v1/user/me/preferences

#### Yetkilendirme
Authenticated (Owner). Kimlik yalnız token'dan.

#### Request Body (PUT)
Tercihlerin **tamamı** zorunludur; tanımsız alan ve tanımsız tema `400`.
```json
{
  "version": "long ≥ 0, zorunlu: son görülen sürüm; hiç kaydedilmemişse 0",
  "locale": "tr | en",
  "theme": "LIGHT | DARK | SYSTEM",
  "reducedMotion": true,
  "compactLayout": false
}
```

#### Response — 200
Aynı alanlar ve güncel `version`. Hiç kaydedilmemişse `GET` varsayılanları döner (okuma satır oluşturmaz): `locale=tr`, `theme=SYSTEM`, `reducedMotion=false`, `compactLayout=false`, `version=0`. İlk `PUT` sürüm 0 ile yazar; sonraki her değişiklik sürümü artırır, değişiklik yoksa artırmaz. Tema dilden bağımsızdır. `Cache-Control: no-store`.

#### Hata Durumları
- 400: `VALIDATION_FAILED`, `INVALID_LOCALE` (`tr`/`en` dışı), tanımsız alan, negatif sürüm
- 401: Token yok/geçersiz; servis token'ı
- 409: `CONCURRENT_MODIFICATION`: sürüm güncel değil ya da eşzamanlı ilk kayıt
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/preferences. Hesap ayarları sayfası: `/profile/settings` (`/tr/profil/ayarlar`, `/en/profile/settings`), `features/user/components/account-settings.tsx`

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`PreferenceOnboardingTest` 11).

### USER — Kullanıcının dili (Internal, Auth → User)

Durum: IMPLEMENTED (User tarafı). Auth tarafı da IMPLEMENTED (`preferences:locale:read`, `HttpUserLocaleClient`; MAIL-AUTH-REQ-02 kapandı)
Sorumlu: Kerem
Tüketici servisler: auth-service (e-posta dilini seçmek için; Mail kimseyi çağırmaz, dil Auth'tan `locale` olarak gider)

#### Endpoint
GET /internal/v1/users/{userId}/locale

#### Yetkilendirme
Internal. Gateway'de route edilmez. `typ=svc+jwt`, `aud=user-service`, `sub=svc:auth-service` (tam eşleşme), `scope` ⊇ `preferences:locale:read`, `account_id` claim'i yoldaki `userId` ile aynı olmalı. Başka `sub`, kapsam ya da `account_id` `403`; token yok, kullanıcı token'ı, yanlış `aud`/`typ` ya da süresi geçmiş token `401`. Doğrulama deseni hesap silme ve olay girişi uçlarıyla aynıdır.

#### Response — 200
```json
{ "locale": "tr | en" }
```
**Yalnız dil döner.** Tema, hareket azaltma, sıkı yerleşim ve sürüm dönmez (en az veri). Değer `user_preferences.locale` kaydıdır; kullanıcı hiç tercih kaydetmediyse varsayılan dil uydurulmaz, `404` döner. `Cache-Control: no-store`. Dil ve yanıt loglanmaz.

#### Hata Durumları
- 400: `userId` UUID değil
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `aud`
- 403: Çağıran `svc:auth-service` değil; `preferences:locale:read` kapsamı yok; `account_id` yoldaki kullanıcıyla uyuşmuyor ya da yok. Yanıt dil bilgisi içermez
- 404: `PROFILE_NOT_FOUND`: profil ya da tercih satırı yok. Auth bunu "dil bilinmiyor" sayar ve iki dilli mail gönderir
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
auth-service, `${USER_SERVICE_URL}` üzerinden (hesap silme ucuyla aynı adres: `ltz.auth.deletion.service-urls.user`) çağırır. Auth'un çağrısı en iyi çabadır: ~2 sn zaman aşımı, hata/404/zaman aşımında `locale` göndermez. Gerçek Auth token'ıyla uçtan uca: DEV'de doğrulandı (2026-11-16).

#### Test Durumu
UNIT + INTEGRATION (`InternalLocaleTest` 13).

### USER — Öneri aday keşfi (Internal, Recommendation → User, REC-13)

Durum: IMPLEMENTED (User + Auth `candidates:read` grant). Recommendation tüketicisi (REC-13) ve Social engel yansımasının `ltz.user.social.projection-enabled=true` ile güvenilir ilan edilmesi **PENDING**; yansıma kapalıyken uç hiç aday döndürmez
Sorumlu: Kerem (User sahibi onayıyla Alper'in REC-13 isteği için eklendi)
Tüketici servisler: recommendation-service (benzer oyuncu adayları; arkadaş önerisi REC-14 Social API'sine de ihtiyaç duyar)

#### Endpoint
GET /internal/v1/accounts/{accountId}/recommendation-candidates

#### Yetkilendirme
Internal. Gateway'de route edilmez. `typ=svc+jwt`, `aud=user-service`, `sub=svc:recommendation-service` (tam eşleşme), `scope` ⊇ `candidates:read`, `account_id` claim'i yoldaki `accountId` (isteği yapan oyuncu, izleyici) ile aynı olmalı. Auth bu kapsamı hesaba bağlı verir (hesap ACTIVE değilse token yok). Başka `sub`, kapsam, yok ya da farklı `account_id` `403`; token yok, kullanıcı token'ı, yanlış `aud`/`typ` `401`. Başka HTTP yöntemi `403`. İzleyici kimliği yalnız token'dan gelir; istemci aday kimliği veremez.

#### Path/Query Parameters
- accountId: UUID, zorunlu (izleyici)
- limit: 1–50, varsayılan 20
- cursor: UUID, isteğe bağlı; önceki yanıttaki `nextCursor`
- genre: katalog kodu (`^[a-z0-9][a-z0-9_-]{0,47}$`, büyük/küçük harf duyarsız), isteğe bağlı; yalnız bu türü seven adaylar
- platform: aynı biçim, isteğe bağlı; yalnız bu platformu seven adaylar
- excludeFriends: boolean, isteğe bağlı, varsayılan `false` (REC-14 arkadaş önerisi). `true` ise izleyiciyle Social yansımasında **aktif arkadaş** olanlar (iki yön) adaylardan çıkarılır. Bekleyen arkadaşlık isteği User'da tutulmadığından dışlanmaz (Social sahibiyle teyit edilmemiş varsayım). Boolean olmayan değer `400`

#### Response — 200
```json
{
  "candidates": [
    {
      "userId": "UUID",
      "playerTypes": ["CASUAL"],
      "favoriteGenres": ["rpg"],
      "favoritePlatforms": ["pc"]
    }
  ],
  "nextCursor": "UUID | null"
}
```
Yalnız tercih sinyalleri döner; ad, kullanıcı adı, e-posta, ülke, biyografi, görsel, kütüphane, puan ve token dönmez. Sıralama `user_id` (PostgreSQL uuid bayt sırası), imleç keyset'tir (deterministik, tekrar/atlama yok). `Cache-Control: no-store`.

Aday kuralı (mevcut `recommendation_granted` rızası yeniden kullanılır; ayrı rıza/migration/UI yoktur): hesap `ACTIVE`, onboarding tamamlanmış, öneri rızası açık, izleyici değil ve izleyiciyle iki yönde aktif engel yok. İzleyicinin kendisi de ACTIVE, onboarding'i bitmiş ve rızası açık olmalıdır. **Fail-closed:** izleyici uygun değilse, engeller bilinmiyorsa (`ltz.user.social.projection-enabled=false`, varsayılan) ya da uygun aday yoksa yanıt aynıdır: `200` ve boş `candidates` (neden ayırt edilemez).

#### Hata Durumları
- 400: `INVALID_CANDIDATE_QUERY` (limit aralık dışı/sayı değil, geçersiz genre/platform), `cursor`/`accountId` UUID değil
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `aud`
- 403: Çağıran `svc:recommendation-service` değil; `candidates:read` kapsamı yok; `account_id` yoldaki hesapla uyuşmuyor ya da yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
recommendation-service (REC-13), Auth'tan `audience=user-service` + `accountId` ile servis token'ı alır (`ltz.auth.service-clients.clients.recommendation-service.targets.user-service=candidates:read`). Gerçek Auth + Recommendation ile uçtan uca: **NOT VERIFIED**.

#### Test Durumu
INTEGRATION PASS (Testcontainers PostgreSQL 17): `RecommendationCandidateTest` (12) — excludeFriends (aktif arkadaş iki yönde gizli, pasif arkadaşlık gizlemez, varsayılan dışlamaz, geçersiz değer 400), uygun aday ve alan sınırı, rızasız/onboardingsiz/askıdaki/yasaklı/silinen aday dışlama, uygun olmayan izleyici → boş, iki yönlü engel, genre/platform süzgeci, deterministik sayfalama, limit/imleç doğrulama, 403 matrisi, 401/yöntem; `RecommendationCandidateFailClosedTest` (1) — yansıma güvenilmezken boş. Hedefli koşu 13/13 PASS (tam User modülü bu değişiklikten sonra yeniden koşulmadı). Auth: `ServiceClientConfigTest` (12) ve `ServiceAudienceTokenTest` (20) PASS (hedefli). Checkstyle/PMD ratchet, merkezi coverage gate ve Sonar çalıştırılmadı.

### USER — Hesap kullanılabilirliği (Internal, Messaging/Social → User)

Durum: IMPLEMENTED (User tarafı). Auth tarafında `messaging-service` ve `social-service` için `users:status:read` kapsamı tanımlı (`ServiceAudienceTokenTest`). Messaging ve Social istemcileri ayrı iştir.
Sorumlu: Kerem
Tüketici servisler: messaging-service (birebir sohbet hedefi), social-service (arkadaşlık isteği ve engel hedefi). lfp-service ihtiyaç duymuyor

#### Endpoint
POST /internal/v1/users/status

#### Yetkilendirme
Internal. Gateway'de route edilmez. `typ=svc+jwt`, `aud=user-service`, `scope` ⊇ `users:status:read`, `sub` yalnız `svc:messaging-service` ya da `svc:social-service` (tam eşleşme; başka servis `403`). Token yok, kullanıcı token'ı, yanlış `aud`/`typ` ya da süresi geçmiş token `401`. Uç, hesabın var olup olmadığını sızdırabileceği için kullanıcı token'ı kabul edilmez. Doğrulama deseni gizlilik kararı ucuyla aynıdır.

#### Request Body
```json
{ "userIds": ["UUID", "..."] }
```
En az 1, en çok 100 kimlik; yinelenenler tek sonuç verir. Boş liste, 100'den fazla kimlik, `null` eleman ve UUID olmayan değer `400`.

#### Response — 200
```json
{ "results": [ { "userId": "UUID", "status": "ACTIVE | UNAVAILABLE" } ] }
```
İstek sırasıyla, yinelenenler bir kez. **Fail-closed:** yalnız profili olan ve hesap durumu `ACTIVE` olan kullanıcı `ACTIVE` döner. Profil yok, `SUSPENDED`, `BANNED`, `DISABLED`, `PENDING_VERIFICATION`, `DELETION_REQUESTED` ve `DELETED` için `UNAVAILABLE`; var olmayan ve kullanılamaz hesap birbirinden ayırt edilemez. **Profil verisi dönmez** (ad, kullanıcı adı, görsel yok). `Cache-Control: no-store`. Tek sorgu (N+1 yok).

**Güncellik sözleşmesi:** durum, Auth'tan `AccountStatusChanged` olayıyla eşitlenen kopyadır; olay kadar günceldir, anlık değildir. Silme talebi ve vazgeçme artık Auth'tan olayla gelir (`DELETION_REQUESTED`, `ACTIVE`). Yeni kayıtta profil `UserRegistered` olayıyla açılır; o ana kadar `UNAVAILABLE` döner. Çağıran bu kısa pencereyi yeniden deneme ya da açık hata ile karşılamalıdır.

#### Hata Durumları
- 400: Geçersiz gövde (boş, >100, `null` eleman, UUID değil)
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `aud`
- 403: Çağıran izinli listede değil; `users:status:read` kapsamı yok. Yanıt durum bilgisi içermez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
messaging-service ve social-service, `${USER_SERVICE_URL}` üzerinden çağırır; hata, zaman aşımı ya da eksik sonuçta fail-closed davranır (hedef kullanılamaz sayılır). Gerçek Auth token'ıyla uçtan uca: **NOT VERIFIED**.

#### Test Durumu
UNIT + INTEGRATION (`UserStatusTest`: durum eşlemesi, profil yok, sıra ve yineleme, 100 kimlik, veri sızmaması, 400/401/403 senaryoları).

### USER — Rızalarım (LIB-14)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend (Hesap ayarları); karar library-service tarafından `POST /internal/v1/privacy/decisions` (`field=RECOMMENDATION`) ile okunur

#### Endpoint
GET /api/v1/user/me/consents
PUT /api/v1/user/me/consents

#### Yetkilendirme
Authenticated (Owner). Kimlik yalnız token'dan.

#### Request Body (PUT)
Rızaların **tamamı** zorunludur; eksik alan "rıza yok" sayılmaz, `400`.
```json
{
  "version": "long ≥ 0, zorunlu: son görülen sürüm; hiç kaydedilmemişse 0",
  "recommendation": true
}
```
`recommendation`: kişiselleştirilmiş öneri için favori/bitirilen oyun verisinin işlenmesine açık rıza. Koleksiyon görünürlüğünden (`privacy.library`) bağımsızdır.

#### Response — 200
```json
{ "recommendation": false, "recommendationChangedAt": "ISO-8601 | null", "version": 0 }
```
Hiç kaydedilmemişse varsayılan: `recommendation=false`, `recommendationChangedAt=null`, `version=0` (okuma satır oluşturmaz). İlk `PUT` sürüm 0 ile yazar; sonraki her değişiklik sürümü artırır, değişiklik yoksa artırmaz (zaman da değişmez). Geri çekilen rıza silinmez, `false` olur. `Cache-Control: no-store`.

#### Hata Durumları
- 400: `VALIDATION_FAILED` (eksik/tanımsız alan, negatif sürüm)
- 401: Token yok/geçersiz; servis token'ı
- 409: `CONCURRENT_MODIFICATION`: sürüm güncel değil ya da eşzamanlı ilk kayıt
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/consents. Hesap ayarları sayfası: `/profile/settings` (`/tr/profil/ayarlar`, `/en/profile/settings`), `features/user/components/account-settings.tsx`

Diğer mikroservisler:
library-service rızayı yalnız gizlilik kararı ucundan okur; bu uca erişmez.

#### Test Durumu
UNIT + INTEGRATION (`ConsentsTest` 13: rıza ucu ve `RECOMMENDATION` kararı). Canlı yığında Gateway üzerinden gerçek Auth token'ıyla denendi (2026-11-09). Library'nin servis token'ıyla uçtan uca: **NOT VERIFIED**.

### USER — İlk kurulum (onboarding) durumu ve tamamlama (USER-09)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/user/me/onboarding
POST /api/v1/user/me/onboarding/complete

#### Yetkilendirme
Authenticated (Owner). Profil yoksa ilk çağrıda varsayılanlarla oluşturulur.

#### Request Body (POST complete)
Tanımsız alan `400`. Favori tür ve platform listeleri zorunludur ve **boş olamaz** (en az birer tane).
```json
{
  "version": "long ≥ 0, zorunlu: GET /me/onboarding yanıtındaki version",
  "playerTypes": ["isteğe bağlı: CASUAL | COMPETITIVE | STORY | SOCIAL | COLLECTOR | EXPLORER | COMPLETIONIST | STRATEGIST | TEAM_PLAYER | CREATIVE | SPEEDRUNNER | HARDCORE (en çok 5)"],
  "favoriteGenres": ["katalog kodu (en az 1, en çok 10)"],
  "favoritePlatforms": ["katalog kodu (en az 1, en çok 10)"],
  "locale": "isteğe bağlı: tr | en",
  "theme": "isteğe bağlı: LIGHT | DARK | SYSTEM"
}
```
Seçimler profil alanlarına (`PATCH /me/profile` ile aynı doğrulama) ve tercihlere yazılır; ayrı bir onboarding tablosu yoktur. Gönderilmeyen `locale`/`theme` ve diğer tercih alanları mevcut değerinde kalır.

#### Response — 200
```json
{ "completed": false, "completedAt": "ISO-8601 | null", "missing": ["FAVORITE_GENRES", "FAVORITE_PLATFORMS"], "version": 0 }
```
`missing`: tamamlanması için eksik adımlar (tamamlanmışsa boş). `GET` yalnız durumu okur. `POST complete` **idempotenttir**: kurulum zaten tamamlandıysa hiçbir şey değişmez ve güncel durum `200` döner (seçimleri sonradan değiştirmek profil ve tercih uçlarının işidir). Dönen `version` güncel profil sürümüdür. `Cache-Control: no-store`.

#### Hata Durumları
- 400: `VALIDATION_FAILED`, `ONBOARDING_INCOMPLETE` (tür ya da platform listesi boş), `INVALID_FAVORITE_GENRES`, `INVALID_FAVORITE_PLATFORMS`, `INVALID_PLAYER_TYPES`, `INVALID_LOCALE`
- 401: Token yok/geçersiz; servis token'ı
- 409: `CONCURRENT_MODIFICATION`: profil sürümü güncel değil (kurulum tamamlanmamışken)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/onboarding ve /api/v1/user/me/onboarding/complete

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`PreferenceOnboardingTest` 11).

### USER — Bağlı hesaplar: Steam (USER-07/08)

Durum: IMPLEMENTED. Auth tarafında bağlama ucu ve `ExternalIdentityLinked` olayı hazır (T4); kullanıcıya kaldırma ucu yoktur (B10 kararı).
Sorumlu: Kerem
Tüketici servisler: Frontend

Bağlama **Auth'tadır** (kimlik kanıtı yalnız Auth'ta üretilir). User, Auth'un `ExternalIdentityLinked` / `ExternalIdentityUnlinked` olaylarından durumu yansıtır ve yalnız açık profilde gösterme iznini yönetir. Yalnız Steam; Discord kapsam dışıdır. Steam OpenID access token vermez, saklanacak token yoktur.

#### Endpoint
GET /api/v1/user/me/linked-accounts
PATCH /api/v1/user/me/linked-accounts/{provider}   (`steam`, büyük/küçük harfe duyarsız)

#### Yetkilendirme
Authenticated (Owner). Kimlik yalnız token'dan.

#### Request Body (PATCH)
Tanımsız alan reddedilir.
```json
{ "version": "long ≥ 0, zorunlu: GET yanıtındaki sürüm", "showOnProfile": true }
```

#### Response — 200
`GET`: her desteklenen sağlayıcı için bir kayıt; bağlantı yoksa `linked=false`. `PATCH`: tek kayıt. `Cache-Control: no-store`.
```json
{ "accounts": [ {
    "provider": "STEAM", "linked": true, "externalId": "76561198000000000",
    "profileUrl": "https://steamcommunity.com/profiles/76561198000000000",
    "showOnProfile": false, "linkedAt": "ISO-8601 UTC", "version": 3
} ] }
```
- `showOnProfile` varsayılanı `false`; her yeni bağlantıda (farklı Steam kimliği dahil) sıfırlanır. Aynı kimliğin yeniden bildirilmesi izni korur.
- Açık profilde (`GET /profiles/...`) `details.steam` `{ "steamId", "profileUrl" }` yalnız bağlantı etkin, sahibi `showOnProfile=true` yapmış ve izleyici `details` görebiliyorsa doludur; aksi halde `null`.
- Bağlantı kaldırılınca kimlik ve izin silinir; kayıt `linked=false` olur.

#### Hata Durumları
- 400: `VALIDATION_FAILED` (eksik/tanımsız alan, negatif sürüm)
- 401: Token yok/geçersiz; servis token'ı
- 404: `LINKED_ACCOUNT_NOT_FOUND` (bilinmeyen sağlayıcı ya da bağlantı yok)
- 409: `CONCURRENT_MODIFICATION` (sürüm güncel değil; bağlantı olayı araya girmiş olabilir)
- 500: Beklenmeyen sunucu hatası

#### Olay girişi (`POST /internal/events`, yalnız `auth-service`, sözleşme T4)
- `ExternalIdentityLinked`: `{ "accountId": "UUID = aggregateId", "provider": "STEAM", "providerSubject": "^[0-9]{17}$" }`
- `ExternalIdentityUnlinked`: `{ "accountId": "UUID = aggregateId", "provider": "STEAM" }`
- Son-durum upsert, `occurredAt` ile korunur: eski bir "bağlandı" olayı daha yeni bir "kaldırıldı"yı geri alamaz. Tanınmayan `provider` sessizce yok sayılır (`200`); geçersiz kimlik ya da başka hesapta etkin aynı kimlik `400 INVALID_EVENT`.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/user/me/linked-accounts

Diğer mikroservisler:
Auth: `ExternalIdentityLinked` outbox ile yayımlanır (`AUTH_EVENT_TARGETS` içinde `user` olmalı); `ExternalIdentityUnlinked` kaldırma ucu olmadığı için yayımlanmaz. Gerçek Auth token'ıyla uçtan uca: **NOT VERIFIED**.

#### Test Durumu
INTEGRATION (`LinkedAccountTest` 11, `AccountErasureTest` tohumu).

## MAIL

Sorumlu: Kerem · Gateway: `/api/v1/mail/**` · Görevler: MAIL-01..05, 08, 09, 10..16

> Mail Service'in **kullanıcıya açık ucu yoktur**; hepsi `/internal/**` yollarıdır ve Gateway'e açılmaz. Çağıran yalnız Auth'tur (`sub=svc:auth-service`). Auth'un `Mail*Port` sözleşmesine bire bir uyar.
>
> Kimlik doğrulama (2026-10-31, LTZ-KER-MAIL-01): Auth'un RS256 imzasını JWKS ile; `typ=svc+jwt`, `iss`, `aud=mail-service`, `sub=svc:auth-service`, UUID `account_id` claim'i ve zorunlu `exp`/`nbf`/`iat` doğrulanır. Kullanıcı token'ı hiçbir uçta geçmez. Token'daki `account_id`, gövdedeki `accountId` (silme ucunda yoldaki hesap) ile aynı olmalıdır; değilse `403`. Tanımsız her yol reddedilir. Yeni ENV'ler: `MAIL_PAYLOAD_ENCRYPTION_KEY`, `MAIL_SMTP_*`, `MAIL_FROM_ADDRESS`, `MAIL_ALLOWED_LINK_HOSTS` (hepsi `.env.example`'da, boş). Gerçek Auth token'ıyla uçtan uca doğrulama **VERIFIED** (2026-10-31, Compose: Auth `mail-service` adaptörü → Mail → Mailpit; `EMAIL_VERIFICATION` kaydı `SENT`, 1 deneme, gönderim sonrası şifreli içerik ve alıcı adresi temizlendi). Diğer 3 e-posta ucu da aynı gün uçtan uca doğrulandı (`PASSWORD_RESET_LINK`, `PASSWORD_CHANGED`, `ACCOUNT_DELETION_CONFIRMATION`: hepsi `SENT`, 1 deneme). Silme ucu da uçtan uca doğrulandı (Auth silme koordinatörü, bekleme süresi dev'de `PT0S`: onaydan sonra hesabın Mail kayıtları 2 → 0).
>
> Teslim modeli: `202` e-postanın gönderildiği anlamına gelmez; istek **kalıcı olarak kuyruğa yazıldı** demektir. Gönderim ayrı işleyicide yapılır (5 sn tarama, üstel geri çekilme 1 dk → 6 sa, en çok 8 deneme). Doğrulama kodu/bağlantı kuyrukta AES-256-GCM ile şifreli tutulur, terminal durumda silinir; e-posta adresi terminal durumda maskelenir. Kod, bağlantı ve adres loglanmaz.

### MAIL — Doğrulama kodu e-postası (MAIL-01)

Durum: IMPLEMENTED (kuyruk, şifreleme ve işleyici testli; production SMTP sağlayıcısı henüz seçilmedi, development'ta Mailpit)
Sorumlu: Kerem
Tüketici servisler: Auth

#### Endpoint
POST /internal/v1/mail/verification-codes

#### Yetkilendirme
Internal. `svc+jwt`, `aud=mail-service`, `sub=svc:auth-service`, `scope=mail:send`, `account_id` = gövdedeki `accountId`.

#### Request Body
```json
{
  "idempotencyKey": "UUID (Auth'un kod kaydı kimliği)",
  "accountId": "UUID",
  "recipientEmail": "string ≤254, geçerli e-posta",
  "code": "string, 6 hane (^[0-9]{6}$)",
  "validitySeconds": "int 60-3600",
  "locale": "tr | en (opsiyonel; yoksa e-posta TR + EN iki dilli gider)"
}
```

#### Response — 202
Gövde yok. Aynı `idempotencyKey` + aynı içerik tekrar gelirse yine `202` döner ve ikinci e-posta kuyruğa alınmaz.

Auth'un dört ucu için de (`verification-codes`, `password-resets`, `account-deletions`, `security-notifications`): `locale` "aynı içerik" karşılaştırmasına dahil değildir (yeniden denemede farklı gelirse ilk kaydedilen dil kullanılır). Mail verisi silinmiş hesaba ait istek `202` döner ama kaydedilmez.

#### Hata Durumları
- 400: Doğrulama (`VALIDATION_FAILED`, yalnız alan adı ve kural kodu döner; istek değeri geri yansıtılmaz); gövde okunamadı (`MALFORMED_REQUEST`)
- 401: `Authorization: Bearer` başlığı var ama token geçersiz (`UNAUTHENTICATED`). Başlık hiç yoksa istek CSRF filtresinde `403` ile durur
- 403: Çağıran `svc:auth-service` değil, scope `mail:send` değil veya token `account_id` ≠ gövde `accountId` (`FORBIDDEN`)
- 409: Aynı `idempotencyKey` farklı içerikle kullanıldı (`IDEMPOTENCY_CONFLICT`)
- 413: Gövde 16 KB üstü (`PAYLOAD_TOO_LARGE`)
- 503: İstek kalıcı yazılamadı, kısa süre sonra tekrar dene (`TEMPORARILY_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth → Mail, RestClient. Auth tarafı `HttpMailServiceAdapter` **IMPLEMENTED** (`ltz.auth.mail.adapter=mail-service`); uçtan uca doğrulandı (2026-10-31).

#### Test Durumu
INTEGRATION (`MailDeliveryControllerTest`, `MailDispatchServiceTest`, `MailSchemaAndRetentionTest`)

### MAIL — Parola sıfırlama e-postası (MAIL-02)

Durum: IMPLEMENTED (aynı kısıtlar: production SMTP PENDING)
Sorumlu: Kerem
Tüketici servisler: Auth

#### Endpoint
POST /internal/v1/mail/password-resets

#### Yetkilendirme
Internal. Doğrulama kodu ucu ile aynı (`scope=mail:send`).

#### Request Body
```json
{
  "idempotencyKey": "UUID",
  "accountId": "UUID",
  "recipientEmail": "string ≤254, geçerli e-posta",
  "resetLink": "string ≤512; host allowlist (MAIL_ALLOWED_LINK_HOSTS) politikasına uymalı",
  "validitySeconds": "int 60-86400",
  "locale": "tr | en (opsiyonel)"
}
```

#### Response — 202
Gövde yok.

#### Hata Durumları
- 400: Doğrulama; bağlantı politikası dışı host/şema (`INVALID_LINK`)
- 401, 403, 409, 413, 503: Doğrulama kodu ucu ile aynı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth → Mail. Auth tarafı `HttpMailServiceAdapter` **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31).

#### Test Durumu
INTEGRATION (`MailDeliveryControllerTest`)

### MAIL — Hesap silme onay e-postası (MAIL-03)

Durum: IMPLEMENTED (aynı kısıtlar: production SMTP PENDING)
Sorumlu: Kerem
Tüketici servisler: Auth

#### Endpoint
POST /internal/v1/mail/account-deletions

#### Yetkilendirme
Internal. Doğrulama kodu ucu ile aynı (`scope=mail:send`).

#### Request Body
```json
{
  "idempotencyKey": "UUID",
  "accountId": "UUID",
  "recipientEmail": "string ≤254, geçerli e-posta",
  "confirmationLink": "string ≤512; host allowlist politikasına uymalı",
  "validitySeconds": "int 60-86400",
  "locale": "tr | en (opsiyonel)"
}
```

#### Response — 202
Gövde yok.

#### Hata Durumları
- 400: Doğrulama; bağlantı politikası dışı (`INVALID_LINK`)
- 401, 403, 409, 413, 503: Doğrulama kodu ucu ile aynı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth → Mail. Auth tarafı `HttpMailServiceAdapter` **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31).

#### Test Durumu
INTEGRATION (`MailDeliveryControllerTest`)

### MAIL — Güvenlik bildirimi e-postası (MAIL-03, MAIL-04)

Durum: IMPLEMENTED (aynı kısıtlar: production SMTP PENDING)
Sorumlu: Kerem
Tüketici servisler: Auth

#### Endpoint
POST /internal/v1/mail/security-notifications

#### Yetkilendirme
Internal. Doğrulama kodu ucu ile aynı (`scope=mail:send`).

#### Request Body
```json
{
  "idempotencyKey": "UUID",
  "accountId": "UUID",
  "recipientEmail": "string ≤254, geçerli e-posta",
  "type": "PASSWORD_CHANGED | PASSWORD_RESET | EMAIL_CHANGED | ACCOUNT_SUSPENDED | ACCOUNT_BANNED | ACCOUNT_DISABLED | ACCOUNT_REACTIVATED | TWO_FACTOR_ENABLED | TWO_FACTOR_DISABLED | RECOVERY_CODE_USED | EXTERNAL_IDENTITY_LINKED | WELCOME | ACCOUNT_DELETION_CANCELLED | SUSPICIOUS_LOGIN",
  "occurredAt": "ISO-8601 (gelecekte olamaz)",
  "locale": "tr | en (opsiyonel)"
}
```
Bildirim parola, kod, bağlantı veya gerekçe metni taşımaz; yalnız ne olduğunu ve ne zaman olduğunu söyler. `EMAIL_CHANGED` eski adrese gönderilir. `TWO_FACTOR_ENABLED`, `TWO_FACTOR_DISABLED`, `RECOVERY_CODE_USED` ve `EXTERNAL_IDENTITY_LINKED` hesap ele geçirme belirtisi olan olaylardır (Google ya da Steam bağlama dahil); yalnız `occurredAt` taşır, IP/cihaz bilgisi yoktur. `WELCOME` (V85, MAIL-05) güvenlik uyarısı değil karşılama bildirimidir; Auth e-posta doğrulaması tamamlanınca gönderir, yalnız `occurredAt` taşır. `ACCOUNT_DELETION_CANCELLED` (silme talebi vazgeçildi) ve `SUSPICIOUS_LOGIN` (tanınmayan cihazdan giriş) V88 ile eklendi; ikisi de yalnız `occurredAt` taşır, IP/konum/cihaz bilgisi yoktur. Auth tetikleyicileri henüz yok (NOT VERIFIED uçtan uca). Bilinmeyen `type` (büyük/küçük harf farkı dahil) `400` döner. Süresi geçmiş (24 saatten eski) bildirim gönderilmez.

#### Response — 202
Gövde yok.

#### Hata Durumları
- 400: Doğrulama; `occurredAt` kabul edilemez (`INVALID_OCCURRED_AT`)
- 401, 403, 409, 413, 503: Doğrulama kodu ucu ile aynı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth → Mail. Auth tarafı `HttpMailServiceAdapter` **IMPLEMENTED** (Mailpit ile uçtan uca doğrulandı, 2026-10-31).

#### Test Durumu
INTEGRATION (`MailDeliveryControllerTest`)

### MAIL — Bilgilendirme e-postası (platform kapısı)

Durum: IMPLEMENTED (Mail tarafı, testli). Gerçek uçtan uca (Auth ile) NOT VERIFIED: ilk çağıran servis Auth'ta `mail:notify` hedefi alınca denenecek.
Sorumlu: Kerem
Tüketici servisler: Auth dışındaki, Mail'in izin tablosuna eklenmiş servisler (social, event, notification vb.). Şu an hiçbiri tanımlı değil.
Rehber: `docs-mail/entegrasyon-rehberi.md` (3 adımda entegrasyon, örnekler). **Notification Service ile ilgisi yoktur:** o servis kime ne bildirileceğine karar verir, bu uç yalnız e-postayı güvenle gönderir.

#### Endpoint
POST /internal/v1/mail/notices

#### Yetkilendirme
Internal. `svc+jwt`, `aud=mail-service`, `sub=svc:<servis>` (Mail'in izin tablosunda `ltz.mail.platform.callers.<servis>` ile kayıtlı), `scope=mail:notify`. Token Auth'tan `POST /internal/v1/service-tokens` ile `audience=mail-service` verilerek alınır (60 sn). İstemci-kimlikli token'da `account_id` claim'i yoktur; hesabı gövdedeki `accountId` belirler. `svc:auth-service` bu uçtan gönderemez; Auth kendi uçlarını (`mail:send`) kullanır.

#### Request Body
```json
{
  "idempotencyKey": "UUID",
  "accountId": "UUID",
  "kind": "INFO | SUCCESS | WARNING | DANGER",
  "title": "string 1..80, tek satır, düz metin",
  "message": "string 1..600, düz metin (boş satırla paragraf)",
  "actionLabel": "string ≤30 (opsiyonel, actionLink ile birlikte)",
  "actionLink": "https adres ≤2048, izinli host (opsiyonel, actionLabel ile birlikte)",
  "locale": "tr | en (opsiyonel, varsayılan tr)"
}
```
Servis alıcının e-posta adresini **vermez**: Mail adresi gönderim anında Auth'tan (`GET /internal/v1/accounts/{id}/contact`) çözer ve kalıcı yazmaz. Bilgilendirme tek dillidir; içeriği çağıran yerelleştirir. Bilinmeyen alan `400`. `kind` yalnız rengi ve etiketi belirler (INFO pembe "BİLGİLENDİRME", SUCCESS yeşil, WARNING turuncu, DANGER kırmızı "ÖNEMLİ").

#### Response — 202
Gövde yok. `202` isteğin kabul edildiği anlamına gelir; e-postanın gittiği anlamına gelmez. Verisi silinmiş hesaba ait istek `202` döner ama kuyruğa **yazılmaz** (V89). Adresi olmayan, doğrulanmamış ya da etkin olmayan (`ACTIVE` dışı) hesaba, ve silinmiş hesaba mail **gönderilmez** (çağırana ayrıca bildirilmez).

#### Hata Durumları
- 400: Doğrulama (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); içerik kabul edilemez (`INVALID_CONTENT`: kontrol/yön değiştirme karakteri, boş ya da yalnız biri verilmiş düğme); bağlantı izinli değil ya da https değil (`INVALID_LINK`)
- 401: Bearer başlığı var ama token geçersiz ya da çağıran izin tablosunda değil; başlık hiç yoksa `403` (CSRF filtresi)
- 403: Kapsam `mail:notify` değil, çağıran `svc:auth-service`
- 409: Aynı `idempotencyKey` farklı içerikle (`IDEMPOTENCY_CONFLICT`); aynı içerik `202` döner, yeni mail üretmez
- 413: Gövde 16 KB'ı aşıyor
- 429: Hız sınırı (`RATE_LIMITED`): çağıran başına ve hesap başına saatlik sınır (varsayılan hesap başına 5, çağıran başına 500; çağıran satırında değiştirilir)
- 503: Platform kapısı yapılandırılmamış (`PLATFORM_NOT_CONFIGURED`, Mail'in Auth istemci anahtarı yok) ya da kayıt yazılamadı (`TEMPORARILY_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Çağıran servis → Mail. Mail → Auth (alıcı adresi çözme, `account:contact:read`). Hesap silme akışı bu kayıtları da siler (`recipient_user_id`).

#### Test Durumu
INTEGRATION (`NoticeControllerTest`, `NoticeDispatchTest`), UNIT (`AuthRecipientResolverTest`, `PlatformPropertiesTest`, `PayloadCodecTest`)

### MAIL — Hesap verisini sil (silme akışı)

Durum: IMPLEMENTED
Sorumlu: Kerem
Tüketici servisler: Auth

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. `svc+jwt`, `aud=mail-service`, `sub=svc:auth-service`, `scope=account:erase`, `account_id` = yoldaki `accountId`.

#### Path Parameters
- accountId: UUID, zorunlu

#### Response — 204
Gövde yok. İdempotenttir: hesaba ait kayıt olmasa da `204` döner. Hesabın kuyruktaki e-postaları ve gönderim geçmişi silinir; `erased_accounts` tablosuna yalnız hesap kimliği ve zaman yazılır, böylece sonradan gelen bilgilendirme istekleri kaydedilmez.

#### Hata Durumları
- 400: `accountId` UUID değil (`MALFORMED_REQUEST`)
- 401: `Authorization: Bearer` başlığı var ama token geçersiz. Başlık hiç yoksa `403` (CSRF filtresi)
- 403: Çağıran `svc:auth-service` değil, scope `account:erase` değil veya `account_id` ≠ yol (hiçbir şey silinmez)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth → Mail, RestClient (`HttpAccountDataEraser` deseni). Auth'un silme işçisi bu ucu çağıracak şekilde yapılandırılmalıdır.

#### Test Durumu
INTEGRATION (`AccountErasureTest`)

## GAME

> Auth entegrasyonu (2026-10-22): Korumalı GAME uçları Auth'un RS256 imzasını JWKS ile,
> `typ=at+jwt`, `kid`, issuer/audience, UUID `sub` ve zorunlu `exp`/`nbf`/`iat` alanlarını
> doğrular. Mevcut `AUTH_SERVICE_URL`, `JWT_ISSUER`, `JWT_AUDIENCE` kullanılır.
> `roles` yalnız metin listesidir; ayrıcalıklı roller birebir eşleşir. Eski metin/`ROLE_`/küçük harf
> esnekliği kaldırılmıştır. Public uçlar anonim kalır; geçersiz Bearer varsa 401 döner.
> `SecurityBoundaryTest` mevcut 29 korumalı method/path için anonim 401 ve feedback dışındaki
> yollar için PLAYER 403 sınırını kontrol eder. `RealAuthIntegrationTest` gerçek Auth üreticisi/JWKS
> koduyla PLAYER feedback, ADMIN audit ve geliştirici grant senaryolarını doğrular.
> İzole PostgreSQL/Mailpit ve ayrı Auth/Gateway/Game JVM'leriyle gerçek kayıt, e-posta doğrulama,
> login, Gateway cookie/Bearer, PLAYER feedback/IDOR ve CSRF/Origin akışları **44 kontrol PASS**.
> Onaylı yerel anahtar kurulumu sonrasında mevcut DEV'de Auth/Gateway/Game health,
> Gateway routing ve Game konteynerinden Auth JWKS erişimi **PASS**.
> Auth sahibi (Kerem) gerçek Auth + Game jar'ıyla GAME-07/12/13 için **22/22** canlı kontrol bildirdi
> (ADMIN token'ıyla oyun açma, `GAME_DEVELOPER` verme, yetkisiz/rolsüz 401/403, yetki geri alma; 5 Kasım 2026).
> Game tarafında da DEV'de (5 Kasım 2026; gerçek Auth + Game imajları; doğrudan servis portları, Bearer) iki turda **82/82** canlı kontrol PASS
> (1. tur 42, 2. tur 40): GAME-07 ADMIN ile oyun açma/güncelleme (sürüm çakışması 409)/arşivleme/geri alma (fiziksel silme yok, toplu kartta
> `unavailable`), GAME-12 rol ve oyun yetkisinin ayrı denetimi ve geri alma, GAME-13 geliştirici içeriği (izinli medya hostu, not) ve
> **ADMIN ve MODERATOR** ile moderasyon (açıklama/medya/not HIDE ve RESTORE; MODERATOR admin ve geliştirici uçlarında 403), GAME-14 özel geri bildirim
> (yazar IDOR 404, OPEN -> IN_PROGRESS -> RESOLVED, atlama/yeniden açma/yanlış sürüm 409). Canlıda **denenmedi**: Gateway üzerinden çerez akışı,
> EXTERNAL oyunda manuel kilidin senkronizasyonda korunması ve kilit kaldırmanın başarılı yolu (katalog Steam'den dolmadı), gerçek dış kimlik taşıma.
> Ayrıntı: [Game–Auth entegrasyon kaydı](../docs-Game%20Service/LTZ-HAM-GAME-04-Auth-Entegrasyonu.md).

Sorumlu: Hamza · Gateway: `/api/v1/game/**` · Görevler: GAME-

### GAME — Oyun alt verileri (GAME-08)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend; ileride Recommendation

#### Endpoint
GET /api/v1/game/{gameId}/metadata

#### Yetkilendirme
Public. Bu uç yalnız okur; yönetim yazmaları ayrı, korumalı uçlardadır (admin/developer/moderation). Tanımsız yollar reddedilir.

#### Path Parameters
- gameId: UUID, zorunlu

#### Response — 200
- `gameId`: kanonik UUID.
- `genres`, `categories`, `tags`, `platforms`: birbirinden ayrı diziler; elemanlar `id`, `code`, `nameTr`, `nameEn` içerir.
- `developers`, `publishers`: ayrı ad dizileri.
- `media`: `type` (COVER/SCREENSHOT/TRAILER), `url` (HTTPS), nullable `provider`, `sortOrder`.
- `systemRequirements`: `level`, `platform`, nullable `os`, `cpu`, `gpu`, `ramMb`, `storageMb`, `rawText`.
- Sağlayıcının sunmadığı koleksiyonlar boş dizi, bilinmeyen skaler alanlar null döner. Ham metin HTML olarak işlenmez.
- `languages`: genel dil desteği için saklanan normalize kodlar; boş liste destek olmadığı anlamına gelmez. `earlyAccess`: true/false/null; null bilinmiyor. GAME-23 ayrıntıları ek alanlardadır; bu eski listenin anlamı ve filtre davranışı korunur.
- GAME-23 ek alanları: `metadataLanguage` (nullable normalize dil kodu), `languageDataState` (`UNKNOWN/EMPTY/INVALID/AVAILABLE`), `languageSupport` ve `provenance`.
- `languageSupport`: `{languageCode, interfaceSupport, audioSupport, subtitleSupport}`; her destek bağımsız `UNKNOWN/SUPPORTED/UNSUPPORTED`. Eski genel dil listesi bu üç durumu kanıtlamaz. Eski kayıtlar UNKNOWN ve boş ayrıntı listesiyle döner; false/UNSUPPORTED üretilmez.
- `provenance`: alan adı, kaynak (`ADMIN` veya gerçekten veri alınan sağlayıcı kodu), `dataState`, `recordedAt`, nullable `verifiedAt`. Kayıt/alım zamanı doğrulama değildir. ADMIN doğrulaması harici sağlayıcı doğrulaması olarak gösterilmez. Eski kaynağı bilinmeyen alanlarda kayıt yoktur; atıf/tarih uydurulmaz. Operatör kimliği ve gerekçe public yanıtta yoktur.
- `LOCALIZATION.verifiedAt` yalnız admin'in metadata dili ve dil desteği beyanını doğruladığı zamanı gösterir; description veya diğer metadata alanlarının dili, kaynağı veya doğruluğuna güvence vermez. Sağlayıcıdan dil bilgisi alınmaz ve otomatik dil tespiti yapılmaz. `GAME_TYPE` UNKNOWN ise kaynak veri durumu da UNKNOWN'dır.

#### Hata Durumları
- 400: Geçersiz UUID (ProblemDetail).
- 404: Oyun bulunamadı (ProblemDetail).
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path; gateway prefix değiştirmez.
Diğer mikroservisler: Kendi RestClient adaptörüyle doğrudan Game Service; başka DB erişimi yok.

#### Test Durumu
INTEGRATION — PostgreSQL 17/Flyway/JPA ilişkileri ve MockMvc HTTP/güvenlik testleri.

### GAME — Ortak oyun kartı (GAME-10)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend; ileride Library ve Recommendation

#### Endpoint
GET /api/v1/game/{gameId}/card

#### Yetkilendirme
Public. Yalnız ACTIVE oyunlar görünür.

#### Path Parameters
- gameId: UUID, zorunlu.

#### Response — 200
- `gameId`: tek kanonik UUID; `title`: oyun adı.
- `origin`: INTERNAL/EXTERNAL; yerelde saklama kökeni değiştirmez.
- `metadataCompleteness`: INDEX_ONLY/PARTIAL/FULL; köken veya sağlayıcı değildir.
- `gameType`: MAIN_GAME/DLC/DEMO/SOUNDTRACK/SOFTWARE/VIDEO/PACKAGE/HARDWARE/UNKNOWN. Kesin tür sinyali yoksa UNKNOWN; isimden tür tahmini yapılmaz.
- `externalReferences`: `provider`, `externalId`, nullable `lastSyncedAt` dizisi.
- `coverUrl`: mevcut kapak HTTPS URL'si; bilinmiyorsa null.

#### Hata Durumları
- 400: Geçersiz UUID.
- 404: Oyun yok veya ACTIVE değil.
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.
Diğer mikroservisler: RestClient ile Game Service; yerel okuma dış sağlayıcı beklemez.

#### Test Durumu
INTEGRATION — iki köken için ortak HTTP sözleşmesi, eksik veri, kapak seçimi ve görünürlük.

### GAME — Ortak oyun detayı ve güncellik (GAME-10, GAME-17, GAME-22)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/games/{gameId}

#### Yetkilendirme
Public. Yalnız ACTIVE oyunlar görünür.

#### Path/Query Parameters
- gameId: UUID, zorunlu.
- lang: isteğe bağlı, 2–3 küçük/büyük harfli dil kodu (ör. `tr`, `en`); biçimi bozuksa 400. Sağlayıcının o dilde GERÇEKTEN verdiği açıklama varsa `description` o metin olur ve `descriptionLanguage` o dildir; yoksa varsayılan (İngilizce) açıklama ve gerçek dili (`en`) döner. **Çeviri yapılmaz, harici çeviri hizmeti kullanılmaz.** `lang` verilmezse varsayılan açıklama. Şimdilik yalnız `tr` doldurulur (Steam mağaza metni; İngilizceden farklı ve Türkçe kanıtlı olmalıdır, aksi halde saklanmaz). Açıklaması tamamen boş olan ana oyunlarda (IGDB özeti yok) Steam'in İngilizce kısa açıklaması yedek olarak `games.description`'a yazılır (yalnız boşsa, yönetici metni ve manuel `DESCRIPTION` kilidi ezilmez; metin gerçekten İngilizce görünmelidir, başka dildeki metin yazılmaz; provenance `DESCRIPTION/STEAM`, `descriptionLanguage="en"`). V175 uygulanmadan önce tablo yoktur; alan istemciler için geriye uyumludur.

#### Response — 200
- `game`: yukarıdaki ortak kart sözleşmesi.
- `metadata`: GAME-08 alt veri sözleşmesi; aynı kanonik gameId.
- `description`: nullable, en fazla 16000 karakter; düz metin olarak işlenir. `releaseDate`: nullable ISO tarih.
- `freshness`: `status` (LOCAL/UNSUPPORTED/MISSING/FRESH/STALE), nullable `fetchedAt`, `expiresAt`, `nextAttemptAt`, `lastErrorCode`.
- `relation` (**yeni, geriye uyumlu alan; V174 uygulandıktan sonra dolar**): DLC için `{parent: {gameId,title,coverUrl}|null, dlcCount: null}` — `parent` yalnız güvenilir (aktif MAIN_GAME) ana oyun varsa dolu, bilinmiyorsa null (uydurulmaz); ana oyun için `{parent: null, dlcCount: n}` (aktif DLC sayısı); diğer türlerde `null`. Eski istemciler alanı yok sayabilir.
- `game.coverUrl`: kayıtlı kapak. Kapak kaynakları: yönetici (hiç ezilmez) > Steam başlık görseli (`shared.fastly.steamstatic.com/store_item_assets/steam/apps/{id}/{hash}/header.jpg`; yeni uygulamalarda yol içerik özeti taşır, eski `/apps/{id}/header.jpg` yolu 404 verir) > IGDB kapağı (`images.igdb.com`). Kayıtlı kapak yoksa istemci Steam'in eski başlık adresine düşer; görsel açılmazsa nötr yer tutucu gösterilir.
- Detay alanlarının kaynağı: önce IGDB (toplu, 100 oyun/2 istek: açıklama, çıkış tarihi, `developer` işaretli şirket → geliştirici, `publisher` işaretli şirket → yayıncı, dil desteği); sonra Steam'in resmî toplu mağaza API'si (`IStoreBrowseService/GetItems`, 100 oyun/istek, aynı API anahtarı): 16:9 başlık görseli, geliştirici, yayıncı ve dil desteği (arayüz her listelenen dil için SUPPORTED; ses yalnız `full_audio`, altyazı yalnız `subtitles` ise SUPPORTED, aksi UNKNOWN; Steam dil numarası mağaza dil adlarıyla çapraz doğrulanmış tabloyla koda çevrilir, ayırt edilemeyen/bilinmeyen dil atlanır). Geliştirici, yayıncı ve dil yalnız BOŞKEN doldurulur; dolu veri, yönetici düzeltmesi ve manuel kilit ezilmez. Kapak: Steam 16:9 başlık görseli IGDB'nin dikey kapağının yerine geçer; yönetici kapağı hiç ezilmez. Detay galerisi kapağı tekrar göstermez (yalnız ek görseller). `metadata.provenance[].recordedAt` kaynaktan alınma zamanıdır; `verifiedAt` yalnız açık doğrulamada dolar.
- `metadata.languages` ve `metadata.earlyAccess`: GAME-02 kapsamında yerelde bilinen dil ve erken erişim bilgisi; kaynak sağlamazsa boş/null. Çıkış durumu (`earlyAccess`, `free`, `comingSoon`) arka planda Steam'in toplu mağaza verisinden (`release.is_early_access`, `is_free`, `release.is_coming_soon`; 100 oyun/istek) alınır. **Yeniden sorma aralığı kademelidir** (`ltz.game.refresh.release.*`): sıcak oyunlar (editör seçimi, erken erişimde ya da çıkışı son 90 gün/gelecek 30 gün içinde olanlar; tarihi uzak ya da belirsiz "yakında" oyunlar sıcak SAYILMAZ, çünkü bunlar katalogun büyük kısmıdır ve her saat sorulmaları Steam kotasını tüketirdi) dev profilinde 1 saat, canlı profilde 15 dakika; diğerleri 24 saat / 6 saat. Steam oyunu tanımazsa üç alan da null kalır (false varsayılmaz). `earlyAccess` için yönetici tarafından girilen değer ezilmez; Steam'in yazdığı değer oyun erken erişimden çıkınca false olur. `free` ve `comingSoon` Steam'e aittir (yönetici düzenlemesi yok): oyun çıkınca `comingSoon` false olur. Sayfası açılan oyun (`GET /games/{id}`) ayrıca bellek içi bir ipucu bırakır ve kota sınırları içinde arka planda hemen yenilenir. Çıkış durumu taramasında ayrıca `adult` (Steam `content_descriptorids` 3 veya 4) yazılır ve Steam'in oyunu **art arda iki gözlemde (≥20 saat arayla) tanımaması** durumunda `delisted_at` işaretlenir (hata/duraklamada gözlem sayılmaz; Steam tekrar tanırsa işaret kalkar; kayıt silinmez). Tür kanıtı Steam olan ana oyunda Steam `type` 0'dan saparsa tür UNKNOWN'a döner ve yeniden sınıflanır. Yeni endpoint yoktur; `metadata.free`, `metadata.comingSoon`, `metadata.adult` (nullable) ve `metadata.delisted` (boolean; true ise detay sayfası "mağazadan kaldırıldı" notunu gösterir) yeni alanlardır (geriye dönük uyumlu).

**Liste kuralları ve tür kanıt sırası (10 Kasım 2026):** keşif listesi yalnız `ACTIVE` + `MAIN_GAME` + mağazadan kaldırılmamış oyunları gösterir. Tür kanıt sırası: yönetici kilidi > IGDB > Steam mağaza türü (yedek: `type=0` ana oyun, `type=4` DLC; başka tür, tanınmayan ve görünmez kayıt UNKNOWN kalır). Yeni oyun/DLC Steam yedeğiyle dakikalar içinde sınıflanır ve listelenir; IGDB sonra kanıt verirse tür, meta veri ve terimler IGDB'ye geçer. Steam kaynaklı sınıflı oyunlarda tür/kategori/etiket/platform terimleri Steam etiketlerinden (`SteamTermMapper`, yalnız mevcut terim kodları) yazılır; IGDB kapalı kurulumda sistem aynen çalışır.
- Güncellik son başarılı detay yanıtına aittir; alan bazlı güncellik garantisi değildir. Fiyat verisi sunulmaz.
- GET yalnız yerel okuma yapar; sağlayıcıya istek yapmaz ve DB'ye yazmaz. Tek istisna bellek içi, sınırlı bir **yenileme ipucudur** (oyun sayfası açıldı): ipucu yanıtı beklemez, kullanıcıya bağlı değildir ve oyun kota sınırları içinde (tahliye başına en çok 100 oyun, dakikada en çok 6 tahliye, aynı oyun 5 dakikada bir) arka planda yenilenir; kuyruk dolunca ipucu sessizce atılır. STALE veri korunur.
- Steam adaptörünün DETAILS yeteneği yoktur. Detay kaynağı olarak **IGDB** (5 Kasım 2026 kararı) ayrı bir adaptörle bağlıdır ve yalnız Twitch kimlik bilgileri (`IGDB_CLIENT_ID`, `IGDB_CLIENT_SECRET`) tanımlıysa etkinleşir. Kimlik bilgisi yoksa EXTERNAL kayıtlar UNSUPPORTED döner (davranış değişmez). Etkinse alanlar yalnız IGDB'nin gerçekten verdiği kadardır; kaynak `metadata` provenance'ında `IGDB` olarak görünür ve arayüzde IGDB atfı gösterilmelidir. Bkz. "Giden sözleşme: IGDB detay kaynağı".

#### Hata Durumları
- 400: Geçersiz UUID.
- 404: Oyun yok veya ACTIVE değil.
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.
Diğer mikroservisler: RestClient ile Game Service.

#### Test Durumu
INTEGRATION — PostgreSQL/Flyway üzerinde ortak model, 200/400/404, kökenin korunması, salt okunur GET ve STALE yanıtı. IGDB adaptörü: sahte sunucuyla birim/entegrasyon testli; gerçek IGDB sözleşmesi canlı doğrulandı (bkz. "Giden sözleşme: IGDB detay kaynağı"); konteynerde uçtan uca NOT VERIFIED.

### GAME — Ana oyunun DLC listesi

Durum: IMPLEMENTED (kod ve izole testler hazır; **V174 migration'ının gerçek DEV'e uygulanması onay bekliyor**)
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/games/{gameId}/dlc?page=0&size=12

#### Yetkilendirme
Public (salt okunur). Yalnız ACTIVE oyunlar görünür.

#### Path/Query Parameters
- gameId: UUID, zorunlu.
- page: 0–10000, varsayılan 0. size: 1–50, varsayılan 12.

#### Response — 200
`{items: [{game: <ortak kart>, releaseDate: ISO tarih|null}], page, size, totalElements}`. Yalnız ana oyunun **aktif DLC**'leri; çıkış tarihi yeni olan önce, tarihsizler sonda, kararlı sıra. Ana oyun olmayan kayıt için boş sayfa (`totalElements=0`). DLC'ler genel katalog listesine (`GET /api/v1/game/games`) karışmaz.

#### Hata Durumları
- 400: Geçersiz UUID veya sayfa/boyut sınırı dışı.
- 404: Oyun yok veya ACTIVE değil.

#### Veri modeli (V174)
`games.parent_game_id uuid` (self-FK, `ON DELETE SET NULL`), kısıtlar: kendine bağlanma yasak, yalnız `game_type='DLC'` ilişki taşır, ana oyun var olan bir MAIN_GAME olmalıdır (tetikleyici; DLC/UNKNOWN ana oyun reddedilir, döngü ve zincir oluşamaz); ana oyun MAIN_GAME'liğini kaybederse ilişki kopar, DLC ve Game kimliği korunur. İlişki kaynağı: IGDB `parent_game` (IGDB'nin Steam kaydı üzerinden AppID'ye çevrilir); Steam `fullgame` yalnız IGDB yokluğu, belirsiz/eşlenemeyen üst oyun ve ~%4 örneklem doğrulaması için; iki kaynak çelişirse ilişki boş kalır.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path (`/api/v1/game/**`).

#### Test Durumu
INTEGRATION — GameDlcRelationTest (detay ilişkisi, sayfalama, sıralama, 400/404, katalogda DLC gizliliği), GameParentRelationMigrationTest (V173→V174 kayıpsız yükseltme, kısıtlar, silme/tür değişimi), DlcParentIntegrationTest (IGDB/Steam kaynak kuralları, çelişki, UNKNOWN ana oyun, gereksiz Steam isteği yok). Frontend: game-dlc.test.tsx.

### GAME — Yerel Steam indeks araması (GAME-16)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/catalog

#### Yetkilendirme
Public. Yalnız ACTIVE ve STEAM referanslı yerel kayıtlar; varsayılan sonuçlar yalnız MAIN_GAME.

#### Query Parameters
- q: zorunlu, 1–128 karakter; normalize edilmiş başlıkta önek araması. Boş/whitespace reddedilir; `%`/`_` joker değildir.
- page: opsiyonel, varsayılan 0, en az 0.
- size: opsiyonel, varsayılan 20, 1–100.
- includeUnclassified: opsiyonel boolean, varsayılan false; true ise UNKNOWN kayıtlar da türleri belirtilerek eklenir. DLC/demo/diğer bilinen oyun dışı türler bu seçenekle eklenmez.

#### Response — 200
- `items`: ortak GAME-10 kartları; kanonik oyun başına tek sonuç.
- `page`, `size`, `totalElements`: yerel sonuç bilgisi. Sıra normalizedTitle ve gameId artandır.
- `lastSuccessfulAt`: nullable son başarılı indeks turunun başlangıç zamanı.
- `providerTotal`: null; sağlayıcı evreninin toplamı verilmediğinden kapsam yüzdesi uydurulmaz.
- Bu hafif indeks aramasıdır; genel keşif/sıralama ve gelişmiş filtreler Faz 3 kapsamındadır. İstek sağlayıcıya çağrı yapmaz.

#### Hata Durumları
- 400: Eksik/geçersiz q, page veya size.
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: Gateway üzerinden aynı path.
Diğer mikroservisler: Kendi RestClient adaptörüyle Game Service.

#### Test Durumu
UNIT + INTEGRATION — PostgreSQL üzerinde sayfalama, stabil sıra, wildcard kaçışı, sağlayıcı kesintisinde yerel okuma, HTTP validation ve GAME-21 tür temizliği.

### GAME — İndeks kapsamı ve ilerleme (GAME-16, GAME-19, GAME-22)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/catalog/status

#### Yetkilendirme
Public. Yalnız katalog kapsamı ve güvenli operasyon kodları; anahtar/ham sağlayıcı hatası içermez.

#### Response — 200
- `provider`: STEAM; `runMode`: null/INITIAL/INCREMENTAL.
- `syncStatus`: IDLE/RUNNING/COMPLETE/FAILED.
- `cursor`: son uygulanan AppID; `processedCount`: aktif/son turda işlenen kayıt sayısı.
- `indexedEntries`: saklanan STEAM referans sayısı; `mainGameEntries` ve `unclassifiedEntries`: türlerine göre referans sayıları (aktif/arşivli tüm saklanan referanslar). `providerTotal`: null.
- `runStartedAt`, `lastSuccessfulAt`: nullable UTC zamanlar; `lastErrorCode`: nullable güvenli kod.
- `failureCount`: art arda başarısız sayfa sayısı; `nextAttemptAt`: nullable otomatik tekrar zamanı. FAILED ve null nextAttemptAt, otomatik denemenin durduğunu belirtir.
- Aktarım her çağrıda tek sayfa işler. `game.catalog.sync.enabled=true` ile isteğe bağlı zamanlayıcı etkinleşir; varsayılan kapalıdır. İlk aktarım, yapılandırılmış aralıkta (`ltz.game.catalog.sync-interval`: dev 1 saat, canlı 15 dakika; son başarılı turdan sonra, kesintide ilk fırsatta tek tur) çalışan artımlı turlar (`if_modified_since` = son başarılı turun başlangıcı − 1 sn) ve kalıcı checkpoint üzerinden devam desteklenir. Başarısız artımlı tur checkpoint'i ilerletmez; sonraki aralıkta aynı watermark'tan yeniden başlar.
- Geçici hata en fazla beş otomatik tekrar alır; kalıcı hata veya bütçe aşımında aktarım FAILED kalır. Servis yeniden başlarken FAILED aktarım cursor korunarak sürdürülür. HTTP mutasyon endpoint'i yoktur.
- Steam son sayfada `have_more_results` ve `last_appid` göndermez; kısa veya boş sayfa son sayfa sayılır (tam dolu sayfa devam eder). Kayıt düzeyi hatalı kayıt (boş ad, geçersiz `last_modified`) atlanır, loglanır ve cursor ilerler; sağlayıcı düzeyi hata FAILED yapar ve kodu `lastErrorCode` ile loglara yazılır.
- Steam isteği `include_games=true`, `include_dlc=true`, `include_software/videos/hardware=false` gönderir; yanıt tür vermediğinden kayıtlar UNKNOWN indekslenir. Steam `last_modified` son doğrulanan senkrondan sonra değilse kayıt yazılmaz (değişmemiş kayıt yeniden işlenmez); değişen kayıtta yalnız farklı başlık güncellenir.
- Türü belirsiz kayıtlar zamanlayıcıyla, IGDB `game_type` kanıtıyla toplu (250 AppID/istek) ve en yeni AppID önce sınıflandırılır; kanıt yoksa UNKNOWN kalır ve (son 30 günde ilk kez görülen kayıt için 1 gün, eski kayıt için 7 gün) yeniden sorulmaz (provenance `GAME_TYPE/UNKNOWN` gözlemi); sağlayıcı hatası gözlem yazmaz ve geçici hata olarak bekleyip yeniden dener. Adımlar en yeni ve en eski AppID uçlarından dönüşümlü ilerler; Steam taraması sürerken IGDB işleri beklemez. `game.catalog.classification.backlog-enabled` (varsayılan `true`) kapalıysa ve aday sayısı 2.000'i aşarsa sınıflandırma çalışmaz; yeniden başlatma kendiliğinden deneme grubu başlatmaz. Türü doğrulanmış (MAIN_GAME/DLC) kayıtların eksik metadata'sı bir kez zenginleştirilir (`IGDB_METADATA` gözlemi): çıkış tarihi, tür, platform, kategori (IGDB oyun modları) ve etiket (IGDB temaları; keywords eşlenmez), hepsi yalnızca boşsa. Sınıflanan kayıtlara, yalnız boşsa, IGDB `first_release_date` ile tür ve platform terimleri yazılır.

#### Hata Durumları
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: Gateway üzerinden aynı path.
Diğer mikroservisler: RestClient ile Game Service.

#### Test Durumu
INTEGRATION — kalıcı checkpoint, idempotent tekrar, ayrı incremental watermark, eşzamanlı sayfalar, kısmi hata, retry bütçesi, backoff ve açık resume. Scheduler opt-in koşulu test edildi; canlı tam katalog aktarımı yapılmadı.

GAME-21 notu: Canlı GetAppList yanıtı kayıt başına kesin tür alanı sunmadığından Steam indeks girdileri UNKNOWN kalır. `include_games` filtresi tek başına demo/soundtrack ayrımı kanıtı kabul edilmez. Bu kayıtlar önek aramasında `includeUnclassified=true` ile bulunabilir; doğrulanmış MAIN_GAME sinyali olmadan varsayılan ana oyun sonuçlarına girmez. Gerçek detay zenginleştirme, Faz 2 sağlayıcı onayı beklemektedir.

### GAME — Tür ve platform terim listesi (filtre önerileri)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/terms

#### Yetkilendirme
Public. Salt okunur; sağlayıcıya istek atmaz.

#### Query Parameters
- kind: `GENRE` veya `PLATFORM`, zorunlu (`CATEGORY`/`TAG` kabul edilmez)
- limit: tamsayı, opsiyonel, varsayılan 200, 1–200

#### Response — 200
```json
{ "kind": "GENRE", "items": [ { "code": "role-playing-rpg", "nameTr": null, "nameEn": "Role-playing (RPG)", "gameCount": 123 } ] }
```
- Yalnız public katalogdaki (ACTIVE + MAIN_GAME) oyunlara bağlı terimler; `gameCount` bu oyunların sayısıdır. Sıra: `gameCount` azalan, sonra `code`.
- `code`, `GET /api/v1/game/games?genre=` ve `?platform=` filtrelerinin kabul ettiği değerdir. `nameTr`/`nameEn` boş olabilir (sağlayıcı vermediyse uydurulmaz). Terim yoksa `items` boş döner.
- `Cache-Control: public, max-age=300`.

#### Hata Durumları
- 400: `kind` eksik/geçersiz/desteklenmeyen (`INVALID_TERM_KIND`) veya `limit` sınır dışı (`INVALID_LIMIT`)
- 403: Yazma yöntemleri kapalıdır
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: Gateway üzerinden aynı path.
Diğer mikroservisler: -

#### Test Durumu
INTEGRATION — herkese açık erişim, yalnız ACTIVE + MAIN_GAME terimleri ve sayıları, sıralama, limit, boş liste, geçersiz kind/limit, önbellek başlığı ve IGDB'den gelen kodların `genre`/`platform` filtreleriyle eşleşmesi.

### GAME — Birleşik yerel katalog (GAME-01, GAME-04, GAME-05)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend; ileride Library, Recommendation

#### Endpoint
GET /api/v1/game/games

#### Yetkilendirme
Public. Kullanıcı onayıyla yalnız GET. Yalnız ACTIVE + MAIN_GAME kayıtları; INTERNAL ve EXTERNAL aynı kuralla listelenir. UNKNOWN, DLC/demo ve diğer türler genel keşfe dahil değildir. Diğer HTTP metotları deny-by-default; editör mutasyon endpoint'i yoktur.

#### Query Parameters
- page: varsayılan 0, 0–10000. size: varsayılan 20, 1–100.
- q: opsiyonel; verilirse 1–128 karakter, boş olamaz. NFKC + whitespace normalizasyonu ve Locale.ROOT küçük harf; normalize başlıkta önek araması. `%`, `_`, `!` literal olarak kaçırılır; NUL reddedilir.
- genre, platform: opsiyonel, 1–64 karakterlik yerel sözlük kodu. Tür filtresi yalnız GENRE terimidir; kategori/etiket yerine geçmez. Kodlar büyük/küçük harfe duyarlıdır.
- language: opsiyonel; normalize küçük harf dil kodu, ör. tr/en/en-us. Kesin saklanan kodla eşleşir; dil ailesinden destek tahmini yapılmaz.
- earlyAccess: opsiyonel boolean. Bilinmeyen null kayıt, true veya false filtresine eşleşmez.
- releasedAfter, releasedBefore: opsiyonel ISO tarih, yıl 0001–9999; iki sınır da dahil. Ters aralık reddedilir.
- popularOnly: varsayılan false; true ise yalnız editör listesine alınmış uygun kayıtlar.
- includeAdult: varsayılan **false** ("+18 oyunları göster"). false iken Steam'in yetişkin içerik işaretli (`adult=true`, içerik tanımlayıcısı 3/4) oyunları listeden gizlenir; `adult` null (bilinmiyor) olan oyun gizlenmez. true ise yetişkin içerikli oyunlar da listelenir, **ancak yalnız yaşı doğrulanmış kullanıcıda**: istek, Auth'un imzaladığı access token'daki boolean `adult_verified=true` iddiasını taşımalıdır (tarayıcıda Gateway çerezi `Authorization: Bearer` başlığına çevirir). Anonim istek, iddiası olmayan veya `false` olan token ve boolean olmayan değer (metin `"true"`, sayı vb.) **sessizce yok sayılır**: hata dönmez, yetişkin oyunlar gizli kalır ve yanıtta `includeAdultApplied=false` döner. Sahte (yanlış imzalı) veya süresi dolmuş token mevcut davranışla `401` alır. Kapı yalnız `GET /games` ve `GET /games/search` içindir; `GET /games/popular` (parametre almaz, +18 her zaman gizli), `GET /games/{id}`, `/card`, `/batch`, Library ve Review okumaları etkilenmez. Yaş bilgisi Game'de saklanmaz ve Auth/User'a sorulmaz; karar yalnız token'dandır. Doğrulama geri alınırsa iddia en çok ≈60 sn (token ömrü) sonra düşer. Mağazadan kaldırılmış oyunlar (`delisted`) her iki durumda da keşif listelerinde, aramada ve popüler listede **gizlidir**. Doğrudan bağlantı (`GET /games/{id}`), kütüphane ve `/batch` okumaları bu filtreden etkilenmez. Liste, sayım, arama ve popüler uç aynı SQL'i kullanır. Geçersiz boolean 400.
- sort: TITLE (varsayılan), RELEASE_DATE veya POPULARITY. direction: ASC (varsayılan) veya DESC. Alan/yön allowlist ile sınırlıdır.
- minRating: opsiyonel ondalık, 1–10 aralığında ve en çok iki ondalık (ör. `7`, `7.5`, `7.25`); sınır dahildir (`average >= minRating`). Aralık/ondalık dışı değer 400 verir, boş sonuç üretmez.
- sort=RATING: LTZ puan ortalamasına göredir (ASC düşükten, DESC yüksekten). direction ile birlikte kullanılır.
- discountedOnly: varsayılan false; true ise yalnız ülke/para birimine uygun, süresi dolmamış yerel ITAD teklifinde currentPrice < regularPrice olan oyunlar. country/currency varsayılan US/USD (kod: `GameDiscoveryRequest`), ISO büyük harf; kur dönüşümü yok. Eksik/eski fiyat eşleşmez. Toplam sonuç tüm katalogdaki **bilinen güncel teklifleri** kapsar; bütün mağaza/oyunların fiyatının indekslendiği garantisi yoktur. Aynı SQL filtresi count ve sayfaya uygulanır.

Filtreler AND ile birleşir. İlgili metadata bilinmiyorsa o filtreye eşleşmez; filtresiz listede kayıt kalır. Fiyat/indirim filtresi uygulanmadı. Her sıralamada gameId ASC bağlayıcıdır. Null tarih ve editör sırası her iki yönde sonda. POPULARITY DESC küçük editör sırasını önce getirir; ölçülmüş kullanıcı etkileşimi puanı değildir.

**LTZ puanı (GAME-04, GAME-05, GAME-15):** Puan Review Service'ten **istek anında okunmaz**. Game, Review'ın imleçli dışa aktarma ucunu periyodik tarayıp kendi `game_rating_projection` tablosuna yazar; filtre, sıralama ve gösterilen puan aynı projeksiyondan ve aynı transaction görünümünden gelir (sayfalar arasında tutarlıdır; istek başına Review çağrısı, N+1 ve Review'a senkron bağımlılık yoktur). Eksik değer kuralları:
- `minRating=x` yalnız `average >= x` olan **puanlı** oyunları döndürür; **puansız oyunlar hariç tutulur** (puansız oyun için `average` bilinmediğinden hiçbir eşiği sağlamaz).
- `sort=RATING` puansız oyunları **her iki yönde sona** koyar; eşit ortalamada `gameId ASC` ile kararlı sıralanır. `ratingCount` sıralamayı etkilemez.
- **Hazırlık:** Projeksiyon ilk hatasız taramayı tamamlayana kadar boş tablo "kimsenin puanı yok" sayılmaz: `minRating` ve `sort=RATING` **400 `RATING_INTEGRATION_PENDING`** verir ve her öğenin puan durumu `UNAVAILABLE` olur. Hiç tarama tamamlanmazsa (ör. Auth istemci gizli anahtarı yok, Review erişilemez) bu durum sürer; Review kesintisi sonradan olursa son hatasız projeksiyon sunulmaya devam eder ve `ratingsSyncedAt` eskir.
- **Tazelik:** Sınır tarama periyodudur (`ltz.game.rating.sync.interval`, varsayılan 5 dk). Gerçek zamanlı garanti yoktur; puan güncellemesi veya hesap silme kaynaklı puan değişimi bir sonraki hatasız taramada görünür. Hatasız biten tarama, görmediği satırları puansız yapar; yarıda kesilen taramada hiçbir satır sıfırlanmaz.

#### Response — 200
- items: her elemanda `game` (ortak GameCardResponse), nullable `releaseDate`, nullable `earlyAccess`, nullable `free`, nullable `comingSoon`, nullable `adult` (Steam yetişkin içerik işareti; null = bilinmiyor), `languages`, nullable `editorialRank`, nullable `popularityUpdatedAt`, `rating`. `earlyAccess`, `free` (ücretsiz oyun) ve `comingSoon` (henüz çıkmamış) Steam'in mağaza bilgisidir; **null = bilinmiyor** (Steam oyunu tanımadı veya henüz taranmadı), false değildir. Yeni alanlar eklenmiştir (geriye dönük uyumlu); keşif filtresi yoktur.
- `rating`: `{status, averageRating, ratingCount}`. `status=RATED`: `averageRating` iki ondalık (0,5–10; yarım yıldız desteğiyle, V179) ve `ratingCount` benzersiz puan veren sayısı dolu. `status=UNRATED`: doğrulanmış "henüz puan yok" (`averageRating=null`, `ratingCount=0`). `status=UNAVAILABLE`: puan verisi henüz alınamadı (`averageRating=null`, `ratingCount=null`; **0 değildir**, istemci 0 puan göstermemelidir).
- **`includeAdultApplied`** (boolean): +18 oyunlar bu yanıta katıldı mı. Yalnız istek `includeAdult=true` gönderdi **ve** kullanıcı doğrulanmışsa `true`; aksi halde (gönderilmediyse de) `false`. İstemci `includeAdult=true` isteyip `false` alırsa "yaşını doğrula" ipucunu gösterir. `includeAdult=true` istenen yanıtlarda `Cache-Control: private, no-store` ve `Vary: Authorization, Cookie` gönderilir (kullanıcıya göre değişebilen yanıt aracı önbellekte paylaşılmasın); diğer yanıtların başlıkları değişmez.
- page, size, totalElements; sort, direction; popularityBasis=EDITORIAL; `ratingsSyncedAt`: puan projeksiyonunun son hatasız tamamlanan tarama zamanı (ISO-8601 UTC) veya hiç tamamlanmadıysa `null`.
- Kayıt yoksa boş items ve gerçek totalElements. Aynı veri kümesinde kararlı sayfalama; farklı istekler arasında katalog değişirse snapshot devamlılığı garanti edilmez.
- Count, sayfa, toplu kart ilişkileri ve puan projeksiyonu durumu tek REPEATABLE_READ transaction görünümündedir. Dolu sayfada toplu SQL okumaları (puan projeksiyonu sayfa sorgusuna LEFT JOIN ile katılır); HTTP/sağlayıcı çağrısı veya oyun başına servis çağrısı yoktur.

#### Hata Durumları
- 400: Geçersiz parametre/enum/aralık (`minRating` 1–10 ve en çok iki ondalık dışı dahil). Puan projeksiyonu ilk hatasız taramasını tamamlamadan `minRating` veya `sort=RATING`: ProblemDetail code=RATING_INTEGRATION_PENDING (kod sabittir; anlamı "puan verisi henüz hazır değil").
- 500: Beklenmeyen sunucu hatası; SQL veya iç hata ayrıntısı dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Mikroservisler: sözleşmeli RestClient ile Game Service; başka DB erişimi yok. Puan projeksiyonunun Review'dan beslenmesi: "GAME — Giden sözleşme: Review puan projeksiyonu" kaydı.

#### Test Durumu
INTEGRATION — birleşik kökenler, görünürlük/tür temizliği, toplam/sayfa, boş sayfa, filtre bileşimi ve eksik veri, allowlist, null sırası, 400/403 ve 100.000 kayıtta eşzamanlı ölçüm. Puan: `GameRatingDiscoveryTest` (hazır olmayan projeksiyonda 400/UNAVAILABLE; RATED/UNRATED; `minRating` sınırı dahil ve puansız hariç; `sort=RATING` puansız her iki yönde sonda, eşitlikte gameId; sayfalar arası tekrar/atlama yok; geçersiz `minRating` 400; tür/durum/arama ile birleşim) ve `RatingSyncEndToEndTest` (gerçek token/Review istemcileri + sahte HTTP + PostgreSQL). Gerçek Auth servis token üretimi + gerçek Game/Review jar'ları + ayrı geçici PostgreSQL ile ops/dev.mjs e2e game-review: 11 kontrol PASS. Kullanıcı/admin ve D4 token'ları fixture anahtarından; gerçek kullanıcı login'i ve Auth silme worker'ı kapsam dışıdır. Ölçüm (`CatalogRatingPerformanceTest`, 100.000 oyun, ~40.000 puanlı satır, geçici PostgreSQL 17 Testcontainers, geliştirici makinesi) p95: liste 65 ms, `minRating=7` 36 ms, `sort=RATING` DESC 49 / ASC 52 ms, tür filtresi + `minRating=5` + `sort=RATING` 132 ms, derin sayfa (page=2000) 105 ms; hedef 300 ms, hepsi altında. Üretim ölçümü değildir; `EXPLAIN` planı alınmadı.

### GAME — Birleşik yerel oyun araması (GAME-03)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/games/search

#### Yetkilendirme
Public GET. Yalnız ACTIVE + MAIN_GAME, iki köken birlikte. Diğer HTTP metotları kapalıdır.

#### Query Parameters
q zorunludur; diğer filtreler, sayfa ve sıralama parametreleri birleşik katalog kaydıyla aynıdır. Eksik/boş q reddedilir. Arama yalnız yerel önek aramasıdır; canlı harici arama eklenmedi. Eski `/api/v1/game/catalog` Steam indeks araması mevcut sözleşmesiyle korunur.

#### Response — 200
GameDiscoveryResponse; birleşik katalog kaydıyla aynı alanlar (`rating` ve `ratingsSyncedAt` dahil; `minRating` ve `sort=RATING` aynı kurallarla çalışır). Eşleşme yoksa 200 + boş items.

#### Hata Durumları
- 400: Eksik/boş/geçersiz q veya diğer parametreler; puan projeksiyonu hazır değilken `minRating`/`sort=RATING` için RATING_INTEGRATION_PENDING (bkz. Birleşik yerel katalog).
- 500: Genel sunucu hatası.

#### Bağlantı
Frontend: Gateway üzerinden aynı path. Diğer servisler: RestClient; dış sağlayıcı erişimi gerekmez.

#### Test Durumu
INTEGRATION — Unicode normalizasyonu, literal jokerler, boş arama, tür temizliği, kararlı sayfalar ve sağlayıcı kesintisinden bağımsız eşzamanlı sorgular.

### GAME — Editör seçimine dayalı popüler oyunlar (GAME-06, GAME-20)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/games/popular

#### Yetkilendirme
Public GET. Yalnız ACTIVE + MAIN_GAME ve editör listesinde bulunan oyunlar. Bu uç yalnız okur; listeyi değiştirmek için `PUT /api/v1/game/admin/popular` (Admin) kullanılır.

#### Query Parameters
page: varsayılan 0, 0–10000. size: varsayılan 20, 1–100. Sabit sıra POPULARITY DESC + gameId ASC; diğer filtreler için genel liste + popularOnly kullanılır.

#### Response — 200
GameDiscoveryResponse. popularityBasis=EDITORIAL, sort=POPULARITY, direction=DESC. editorialRank seçim sırası, popularityUpdatedAt bu seçimin UTC zamanıdır. Steam trendi veya LTZ etkileşim skoru iddiası yoktur. Editör listesi boşsa sonuç boş gelir; oyunlara tek tek dış detay çağrısı yapılmaz.

#### Hata Durumları
- 400: Geçersiz page/size.
- 500: Genel sunucu hatası.

#### Bağlantı
Frontend: Gateway üzerinden aynı path. Liste yetkili yönetim ucuyla (`PUT /api/v1/game/admin/popular`) hazırlanır.

#### Test Durumu
INTEGRATION — uygunluk, sıralama, seçim zamanı, atomik liste değiştirme/temizleme, operatör/gerekçe doğrulaması, başarısız komutta önceki listeyi koruma ve detay yenileme önceliği. Gerçek detay sağlayıcısı entegrasyonu GAME-17'de bekliyor.

### GAME — Toplu oyun kartı (GAME-15)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Library Service, Review Service, Frontend

#### Endpoint
POST /api/v1/game/games/batch

#### Yetkilendirme
Public. Kimlik/JWT gerekmez ve gelecekte de zorunlu tutulmaz. Yalnız herkese açık (ACTIVE) kart verisi döner; kişisel, yönetimsel veya LTZ puanı verisi içermez (puan listelerde `GET /games` ve `/games/search` yanıtındadır). Kullanıcıya özel ya da yetki gerektiren toplu okumalar bu uca eklenmez, ayrı korumalı sözleşmeyle tasarlanır. Geçersiz bir `Authorization` başlığı yine 401 verir. CSRF istisnası bu salt-okunur uçta yalnız `Content-Type: application/json` olan POST isteğine uygulanır. Diğer içerik türleri anonim çağrıda 403 alır.
**İstek sınırı:** kart, fiyat ve Recommendation metadata batch uçları istemci başına jeton kovasını paylaşır (ani yük 100, sürekli 20 istek/sn; `ltz.rate-limit.batch.*`). Aşımda 429. İstemci anahtarı doğrudan bağlantı adresidir; `X-Forwarded-For` varsayılan olarak yok sayılır. Gateway istemci IP'sini iletmediği sürece Gateway'den gelen trafik tek bir kovayı paylaşır; doğrudan çağıran iç servisler kendi anahtarını kullanır.

#### Request Body
```json
{ "gameIds": ["UUID (1–50 adet, tekrarlar tek sayılır)"] }
```

#### Response — 200
```json
{
  "items": [ { "gameId": "UUID", "title": "…", "origin": "INTERNAL|EXTERNAL", "metadataCompleteness": "…", "gameType": "…", "externalReferences": [], "coverUrl": "https://… | null" } ],
  "unavailable": ["UUID"]
}
```
- `items`: istek sırasını korur; her eleman `GET /{gameId}/card` ile aynı sözleşmedir. Tür (MAIN_GAME, DLC vb.) fark etmeksizin ACTIVE kayıtlar döner.
- `unavailable`: bulunamayan, ARCHIVED veya MERGED kimlikler. Nedenler birbirinden ayırt edilmez. Library Service bu kimlikler için kendi anlık görüntüsünü kullanır (LIB-17).
- Yetişkin içerikli (`adult`) ve mağazadan kaldırılmış (`delisted`) oyunlar ACTIVE ise **döner**; keşif listelerindeki gizleme bu uca uygulanmaz.
- "Oyun yok" bu uçta 404 ile değil, `200` + `unavailable` ile anlatılır. Tek kimlik sorulduğunda biçim sabittir: var ise `items=[o]` ve `unavailable=[]`; yoksa `items=[]` ve `unavailable=[kimlik]`.

**Tüketici sözleşmesi (Review Service, 12 Kasım 2026):** Review frontend'i (`credentials: "omit"`, Gateway üzerinden) kart için `items[].gameId`, `title`, `coverUrl`, `externalReferences[provider=STEAM]` ve `unavailable[]` alanlarını okur. Review backend'i yazma isteklerinde (inceleme, puan, tavsiye) oyunun varlığını tek kimlikle bu uçtan doğrular: `unavailable=[kimlik]` → 404; ağ hatası, 429 veya 5xx → 503 (yeniden deneme yok). Bu alanların adı veya anlamı ve 50 kimlik üst sınırı kırıcı biçimde değiştirilmez; değişecekse bu kayıtta duyurulur. `GameBatchControllerTest` bu biçimi sabitler.
**Kapasite notu:** Gateway'den gelen tarayıcı trafiği (Review, Library) tek istek kovasını paylaşır (yukarıdaki istek sınırı). Review sayfaları yaygınlaştığında toplam sürekli üst sınır 20 istek/sn'dir; aşımda Review kartları başlıksız ("Oyun") açılır, veri gizlenmez. Çözüm Gateway'in istemci IP'sini güvenilir iletmesi (`ltz.rate-limit.trusted-proxies`) veya kova değerlerinin artırılmasıdır; Gateway sahibiyle birlikte karara bağlanır.

#### Hata Durumları
- 400: Boş/51+ kimlik, null eleman, geçersiz UUID, bilinmeyen alan, bozuk gövde (ProblemDetail).
- 401: Geçersiz Bearer token gönderildi.
- 403: `Content-Type: application/json` değil (CSRF).
- 429: İstek sınırı aşıldı (`code: RATE_LIMITED`, `Retry-After` saniye cinsinden başlığıyla; ProblemDetail).
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.
Diğer mikroservisler: RestClient ile doğrudan; sayfa başına tek çağrı. 429 alınırsa `Retry-After` süresi beklenmeli, otomatik sıkı döngüyle yeniden denenmemelidir. Sabit sayıda SQL (oyunlar + dış referanslar) çalışır; oyun başına sorgu yoktur. Bu uç puan alanı üretmez ve Review'ı çağırmaz; puan için bkz. Birleşik yerel katalog.

#### Test Durumu
INTEGRATION — sıra, tekrar, 50/51 sınırı, geçersiz gövdeler, arşiv/MERGED/olmayan kimlikler, tek kart sözleşmesiyle eşitlik, yönetim verisi sızıntısı olmaması, anonim erişim, CSRF atlamasının kapsamı (yalnız JSON, diğer tüm mutasyon yolları korumalı), salt-okunurluk, 429 istek sınırı (sahte başlıkla atlatılamaz) + birim testleri (jeton kovası, istemci adresi çözümleme).

### GAME — Recommendation için toplu katalog metadatası (GAME-15, REC-02/05/06)

Durum: IMPLEMENTED — Game sağlayıcı ucu
Sorumlu: Hamza
Tüketici servisler: Recommendation Service (Alper)

#### Endpoint
POST /api/v1/game/games/recommendation-metadata/batch

#### Yetkilendirme
Public, anonim ve salt-okunur. Yalnız herkese açık Game katalog alanları döner. Çerez ve kullanıcı bağlamı kullanılmaz. Bu tam yolda yalnız JSON POST için mevcut toplu okuma CSRF istisnası uygulanır. Geçersiz Bearer 401 alır. Uç, toplu kart ve fiyat okumalarıyla aynı istemci başına hız kotasını paylaşır.

#### Request Body
`{"gameIds":["2b0d1ef4-30e3-45b3-acf6-eb1835edf0e1"]}` biçiminde, 1–100 tekil kanonik LTZ oyun UUID’si. UUID büyük/küçük harf farkı tekrar sayılır. Üst gövde sınırı 8 KiB. Yalnız `gameIds` alanı kabul edilir.

#### Response — 200
`Cache-Control: no-store`. Her istenen kimlik, kendi dizisinde istek sırası korunarak tam bir kez `items` veya `unavailable` içinde döner.

- `items[]`: `gameId`, `gameType: MAIN_GAME`, `adult: false`, `visible: true`, `genres: [{code}]`, `platforms: [{code}]`, `systemRequirements: []`, `requirementsProvenance: null | {field, source, dataState, recordedAt, verifiedAt}`. Tür ve platformlar kod sırasındadır. Boş liste, ilgili kayıt bulunmadığını ifade eder.
- Yalnız ACTIVE, mağazadan kaldırılmamış, `adult=false` olarak kayıtlı ana oyunlar döner. Olmayan, arşivlenmiş, birleştirilmiş, mağazadan kaldırılmış, yetişkin, yetişkin durumu bilinmeyen ve desteklenmeyen türdeki kimlikler `unavailable: UUID[]` içindedir. Yanıt neden veya alternatif kimlik vermez.
- `systemRequirements[]`: kayıtlı `platform` kodu, `level: MINIMUM | RECOMMENDED` ve `cpu`, `gpu`, `ramMb`, `storageMb`, `os`, `vramMb`, `driver` alanları. Her alan `{value, state}` biçimindedir. Satırlar platform ve seviyeye göre sıralıdır. Eksik platform/seviye için satır üretilmez.
- `AVAILABLE`, alanın kayıtlı olduğunu belirtir. Pozitif `ramMb` ve `storageMb` Game kataloğunda saklanan tam sayı MB değeridir. Katalog kaynakları için ondalık/ikili birim doğrulaması bulunmadığından birim dönüştürülmez. `storageMb` kurulum için katalogda bildirilen alanı ifade eder. OS metni, normalize edilmiş sürüm veya uyumluluk kararı taşımaz.
- Kayıtlı CPU/GPU metni `UNCOMPARABLE` durumundadır. Game, donanım kimliği, benchmark veya eşdeğerlik sırası üretmez. Boş metin, bulunmayan değer, sıfır RAM/depolama ve mevcut şemada ayrı alanı bulunmayan VRAM/sürücü `{value:null,state:"UNKNOWN"}` döner. Tüketici, eksik ya da karşılaştırılamayan alanlardan tam uyumluluk kararı çıkaramaz.
- `requirementsProvenance` yalnız Game’de saklanmış `SYSTEM_REQUIREMENTS` alanının kaynağını ve zamanlarını verir. Kayıt yoksa `null`. Ham sağlayıcı metni, kullanıcı bilgisi ve özel geliştirici içeriği yanıta dahil edilmez.

#### Hata Durumları
- 400: Şema, boş/101+ kimlik, geçersiz UUID veya tekrar (`INVALID_GAME_IDS`, `DUPLICATE_GAME_ID`).
- 401: Geçersiz Bearer. 403: JSON dışı anonim POST, mevcut CSRF kuralı. 415: MVC katmanına ulaşan desteklenmeyen içerik türü.
- 413: Gövde 8 KiB sınırını aştı. 429: Ortak istek kotası aşıldı (`RATE_LIMITED`, `Retry-After`).
- 503: Geçici veritabanı erişim hatası veya işlem zaman aşımı (`GAME_METADATA_UNAVAILABLE`). 500: Beklenmeyen hata.
- Hatalar ProblemDetail biçimindedir.

#### Bağlantı
Recommendation → Game (doğrudan RestClient). Game yalnız kendi veritabanında, aynı salt-okunur anlık görünümde en fazla üç toplu SQL sorgusu çalıştırır. Tüketici öneri isteği başına en fazla 5 batch / 500 oyun, 3000 ms bağlantı ve 5000 ms okuma zaman aşımı, otomatik yönlendirme ve retry olmadan çağırır. 503 veya ağ hatası, başarıyla dönmüş boş metadata olarak ele alınmaz. Favori ve tamamlanan oyun sinyallerini ayrı değerlendirme ve eksik-veri davranışı Recommendation kapsamındadır.

#### Test Durumu
INTEGRATION + MVC — geçici PostgreSQL ile 10/10 PASS. Kimlik sırası ve görünürlük, minimum/önerilen ayrımı, alan durumları ve kaynak, şema ve boyut sınırı, anonim JSON erişimi, ortak hız kotası ve 503 kapsamda. Recommendation tüketicisi ve uçtan uca kabul NOT VERIFIED.

### GAME — Giden sözleşme: Review puan projeksiyonu (GAME-04, GAME-05, GAME-15)

Durum: IMPLEMENTED — DEV'de (2026-11-05; auth/game/review yeni imajla, temiz DB) Auth'tan token alma, Review'ın imleçli ucunu okuma ve ilk hatasız taramanın tamamlanması (`ratingsSyncedAt` doldu) doğrulandı. Ayrıca `node ops/dev.mjs e2e game-review` ile gerçek Auth/Game/Review jar'ları ve üç ayrı geçici PostgreSQL üzerinde puanlı veriyle 11 kabul kontrolü geçti (RATED, minRating, iki yönlü sayfalama, güncelleme, Review silme etkisi ve Review kesintisi). Game servis token'ını gerçek Auth HTTP üreticisinden alır; kullanıcı/admin ve D4 kimlikleri yalnız geçici test anahtarıyla imzalanır. Gerçek kullanıcı login'i, Auth silme worker'ı ve canlı DEV fiyat/veri hazırlığı bu fixture'ın kapsamı dışındadır. Auth istemci gizli anahtarı (`AUTH_GAME_SERVICE_CLIENT_SECRET`) Game ortamında tanımlı değilse tarama çalışmaz.
Sorumlu: Hamza
Tüketici servisler: - (iç kullanım; sonucu `GET /api/v1/game/games` ve `/games/search` yanıtlarında Frontend görür)

#### Endpoint
Game'in **çağırdığı** uç: `GET {REVIEW_SERVICE_URL}/internal/v1/games/rating-summaries?after={uuid}&limit={1..500}` (sahibi Review; sözleşme: bu dosya → REVIEW → "Game → Review puan dışa aktarma iç ucu"). Game bu işlem için yeni bir HTTP ucu **açmaz**; mevcut Game uçları ve güvenlik zinciri değişmedi.

#### Yetkilendirme
Internal (Game → Review). `POST {AUTH_SERVICE_URL}/internal/v1/service-tokens` ile `{clientId: "game-service", clientSecret, audience: "review-service"}` karşılığı alınan `svc+jwt` (`scope` içinde `rating-summaries:read` (güncel Auth ayrıca `game-references:read` verir), `sub=svc:game-service`, ≤60 sn) `Authorization: Bearer` ile gönderilir. Token hedef başına bellekte tutulur ve bitimden 15 sn önce yenilenir. Kullanıcı token'ına geri düşme yoktur; gizli anahtar (`AUTH_GAME_SERVICE_CLIENT_SECRET`) boşsa istemci kapalıdır: Auth'a da Review'a da istek atılmaz.

#### Tarama protokolü
1. Tek tarayıcı: veritabanı kiralaması (`game_rating_sync_state`, süre `ltz.game.rating.sync.lease-ttl`, her sayfada yenilenir). Çok örnekli dağıtımda aynı anda yalnız bir örnek tarar; kiralamayı kaybeden tarama durur.
2. Sayfalar (`limit=500`) `nextAfter` boşalana kadar sırayla çekilir ve `game_rating_projection` tablosuna upsert edilir (Game kataloğunda olmayan `gameId` atlanır; eski bir tarama yeni taramanın satırını ezmez).
3. Tarama **hatasız tamamlanırsa** görülmeyen projeksiyon satırları puansız (`average=NULL`, `count=0`) yapılır ve `last_completed_at` yazılır. **Yarıda kesilirse** (hata, zaman aşımı, 401/403, geçersiz yanıt, kiralama kaybı) hiçbir satır sıfırlanmaz, `last_completed_at` değişmez; hata yalnız sabit kodla (`REVIEW_REJECTED`, `REVIEW_UNAVAILABLE`, `TOKEN_UNAVAILABLE`, `INVALID_RESPONSE`, `LEASE_LOST`, `SYNC_ERROR`) kaydedilir.
4. Review yanıtı güvenilmez girdidir: sıra (kanonik küçük harf metin sırasıyla artan), ortalama aralığı (1–10, ≤2 ondalık), sayı (≥1), sayfa/imleç tutarlılığı ve sayfa sayısı üst sınırı (10.000) doğrulanır; ihlalde tarama başarısız sayılır.
5. Periyot `ltz.game.rating.sync.interval` (varsayılan PT5M; ilk tarama açılıştan PT30S sonra). Kapatmak: `ltz.game.rating.sync.enabled=false`.

#### Hata ve güvenilirlik davranışı
Bağlantı/okuma zaman aşımı 1 sn / 2 sn (genel RestClient ayarından bağımsız), yönlendirme izlenmez. **401/403'te yeniden deneme yok** (bellekteki token atılır, sonraki tarama yenisini alır); 5xx/zaman aşımında aynı sayfa için **en çok bir** 300 ms sonraki yeniden deneme. Hata iletilerine ve loglara token, gizli anahtar veya yanıt gövdesi yazılmaz. Review kesintisi Game'in sayfalarını kırmaz: listeler projeksiyondan sunulur; hiç tamamlanmış tarama yoksa puan `UNAVAILABLE` (0 değil) görünür.

#### Bağlantı
Frontend: -
Diğer mikroservisler: RestClient ile Auth (`/internal/v1/service-tokens`) ve Review (yukarıdaki uç). Auth çifti (`game-service → review-service / rating-summaries:read`) Auth `origin/main` bf473ed'de mevcuttur. Yeni ENV adı yalnız `AUTH_GAME_SERVICE_CLIENT_SECRET`'tır (adı `.env.example`'da zaten vardır; `docker-compose.yml`'de `game-service` ortamına geçirilir); `REVIEW_SERVICE_URL` ve `AUTH_SERVICE_URL` mevcuttur. Şema: `V172__create_game_rating_projection.sql` (`game_rating_projection`, `game_rating_sync_state`). Projeksiyon yalnız toplamları tutar, kişisel veri içermez; hesap silme bu tabloları etkilemez.

#### Test Durumu
UNIT + INTEGRATION — `ReviewRatingClientTest` (Bearer/imleç sorgusu, 401/403'te yeniden deneme yok ve token atma, 5xx'te tek yeniden deneme, sınırlı zaman aşımı, erişilemez Review, yönlendirme izlenmez, geçersiz/çelişkili yanıtlar, işaretli UUID sırası tuzağı), `AuthServiceTokenClientTest` (hedefe özgü token, önbellek ve 15 sn yenileme payı, invalidate, kapalı istemci, sızıntı yok), `GameRatingSyncServiceTest` (gerçek PostgreSQL: çok sayfalı tarama, bilinmeyen oyun, tamamlanan taramada puansızlaşma, yarıda kesilende sıfırlama yok, kiralama ve eski tarama koruması), `RatingSyncEndToEndTest` (gerçek istemciler + sahte Auth/Review HTTP), `RealAuthServiceClientTokenTest` (Auth'un **gerçek** `ServiceClientTokenIssuer`'ı geçici dizine derlenip `game-service → review-service` token'ı üretilir; token typ/iss/aud/sub/scope/≤60 sn, RS256 imzası ve Game istemcileriyle uyumu sınanır; Auth'un gerçek `application.properties`'indeki çift ve secret ENV adı sözleşme olarak denetlenir; Review'ın kendi güvenlik zinciri Review testlerindedir), `RatingProjectionMigrationTest`. Gerçek Review ve Game uygulamalarıyla ops/dev.mjs e2e game-review otomatik kabulü eklendi ve 11 kontrol PASS; DEV'de önceki boş tarama doğrulaması ayrıca korunur. 100.000 oyunla süre ölçümü yapıldı (bkz. Birleşik yerel katalog, p95 ≤ 132 ms); `EXPLAIN` planı alınmadı.

### GAME — Bölgesel toplu fiyat okuma (GAME-24)

Durum: IMPLEMENTED — kod ve izole sağlayıcı/PostgreSQL testleri; gerçek ITAD anahtarıyla canlı veri NOT VERIFIED.
Sorumlu: Hamza
Tüketici servisler: Frontend oyun kartları/detayı; diğer servisler için herkese açık katalog verisi.

#### Endpoint
GET /api/v1/game/games/prices?gameIds={uuid}&gameIds={uuid}&country=US&currency=USD

#### Yetkilendirme
Public, salt okunur. Kullanıcı isteği ITAD veya Steam çağırmaz; tek oyunluk okuma yalnız bellek içi bir yenileme ipucu bırakır (yukarıdaki oyun detayı ipucuyla aynı sınırlar; yalnız yapılandırılmış pazarlar için). GET'e toplu kartla aynı istemci IP kovası uygulanır: kapasite 100, sürekli 20 istek/sn; süreç içi, trusted-proxies politikasına bağlı. Diğer HTTP metotları kapalıdır.

#### Path/Query Parameters
- gameIds: zorunlu UUID listesi; ham listede en fazla 50, tekrarlar ilk görülme sırasında tekilleşir.
- country: zorunlu ISO 3166-1 alpha-2 büyük harf; currency: zorunlu ISO 4217 büyük harf. Başka ülke fiyatı veya kur dönüşümüyle sonuç uydurulmaz.
- Request Body: yok.

#### Response
200 `{market:{country,currency},items:[{gameId,status,offers:[]}]}`, `Cache-Control: no-store`.
Status: AVAILABLE (en az bir güncel teklif; yalnız güncel teklifler), STALE (eski snapshot; güncel fiyat değildir), NO_OFFER (taze başarılı kontrolde eşleme/teklif yok), UNAVAILABLE (veri hiç alınmadı, yok/arşivli oyun veya kontrol eskidi). NO_OFFER/UNAVAILABLE ücretsiz oyun veya 0 fiyat anlamına gelmez.
Offer: gameId, store, market, regularPrice, currentPrice, source (`ITAD` veya `STEAM`), fetchedAt, expiresAt, url, discountPercent, sourceUpdatedAt. Ücretsiz gerçek teklif currentPrice=0 olabilir. ITAD kaynaklı teklifte provider'ın tutar/para birimi, indirim ve affiliate URL'si korunur; linke backend istek atmaz. **`source=STEAM` (yeni):** "Steam" mağaza satırı Steam'in kendi mağaza fiyatından (`IStoreBrowseService/GetItems`, ülke bazlı) alınır; bağlantı düz `https://store.steampowered.com/app/{appid}` adresidir (ITAD iş ortaklığı bağlantısı değildir) ve ITAD'in aynı oyundaki "Steam" satırının yerini alır. Steam'in ücretsiz veya "yakında" dediği oyunun fiyatı yoktur: ücretsiz oyun `metadata.free`, çıkmamış oyun `metadata.comingSoon` ile ayırt edilir (NO_OFFER/UNAVAILABLE bunları söylemez).
Listeleme, aktif oyun kimlikleri + fiyatlar + boş teklif durumu için sabit sayıda toplu SQL kullanır; HTTP/SQL N+1 yoktur. Aynı transaction görünümü kullanılır.

- Yenilenen pazarlar (`ltz.game.pricing.markets`, 13 pazar): `US/USD`, `GB/GBP`, `DE/EUR`, `CA/CAD`, `AU/AUD`, `NZ/NZD`, `PL/PLN`, `BR/BRL`, `JP/JPY`, `KR/KRW`, `IN/INR`, `CN/CNY`, **`TR/TRY`** (10 Kasım 2026'da eklendi). ITAD ülke başına tek para birimi döndürdüğünden ülke ve para birimi birlikte verilir; çiftler canlı ITAD ile doğrulanmıştır. Listede olmayan pazarlar yenilenmez (İsviçre, Norveç, Meksika gibi ülkelerde ITAD yerel para birimi döndürmez); yenilenmeyen pazar `UNAVAILABLE` döner. Listedeki pazarların arka plan yenilemesi talebe bağlıdır (aşağıda "Talebe göre pazar"). **Türkiye notu:** ITAD TR için tüm teklifleri TL döndürür; Fanatical, Humble, GameBillet, IndieGala, DLGamer sabit kurla dönüştürülmüş, Epic/GOG/GreenManGaming bölgesel fiyattır. Steam Türkiye'de ABD doları ile sattığından Steam fiyatı TR için doğrudan alınmaz ve ITAD'in "Steam" satırı **TR pazarında gösterilmez** (Steam para birimi doğrulanmamış pazar kuralı); Steam doğrudan fiyat pazarları 12'de kalır.
- **Tüm mağazalar:** `capacity=5` kaldırıldı; her oyunda ITAD'in döndürdüğü **tüm mağaza teklifleri** döner (ABD'de oyun başına ortalama ≈1,85, en çok 21; 64'ten fazlası bozuk yanıt sayılır). DLC'ler de fiyat yenileme adayıdır. Mağazadan kaldırılmış oyun aday değildir. Varsayılan kademeler (`ltz.game.pricing.ttl=PT20M`): sıcak 20 dk, ılık 2 sa, soğuk 8 sa. ITAD istemcisi 5 dakikada en çok ≈850 istek atar (canlı; DEV'de 150, istemci tarafı uyarlamalı sınırlayıcı).
- ITAD fiyatı olmayan oyun için satır döndürmez: o oyun `NO_OFFER` olur ve aynı istekteki diğer oyunların fiyatını geçersiz kılmaz.

#### Hata Durumları
400 eksik/geçersiz UUID, 51+ kimlik, geçersiz ülke/para birimi; 401 public uçta bozuk Bearer; 429 IP kovası + Retry-After; 403 diğer metotlar; 500 beklenmeyen hata. Sağlayıcı kesintisi bu yerel okumayı durdurmaz.

#### Bağlantı
Frontend → Gateway → GamePriceController → GamePriceService → GamePriceRepository. V173 fiyat/state/kiralama tabloları; kişisel veri yok. Eski endpoint/DTO alanları korunur. `/games` ve `/games/search` yeni `discountedOnly`, `country`, `currency` filtrelerini aynı yerel veriden kullanır.

#### Test Durumu
UNIT + INTEGRATION — ItadPriceClientTest / ItadPriceIntegrationTest: toplu kimlik eşleme/fiyat, gerçek HTTP adaptörü ve PostgreSQL, TTL, NO_OFFER/UNAVAILABLE ayrımı, manuel snapshot koruma, ülke/para birimi, indirim, lease kaybı, rollback, SQL CHECK, validation ve kimliksiz GET. Canlı ITAD adaptör → geçici PostgreSQL → güvenlik filtreleri etkin public API pilotu PASS (7 Kasım 2026); TR/TRY ve TTL tekrar turu doğrulandı. Frontend fiyat/atıf durumları birim testleriyle doğrulandı; DEV/prod dağıtımı yapılmadı.

10 Kasım 2026 düzeltmesi: `currency` belirtilmeyen API isteklerinde sunucu varsayılanı **US/USD**'dir; web arayüzü varsayılan pazarı arayüz diline göre seçer (Türkçe → TR/TRY, diğer diller → US/USD) ve seçimi her zaman kullanıcıya bırakır. **DEPRECATED:** önceki "TR/TRY pazarı kapalı" notu (10 Kasım 2026'da TR/TRY pazarı açıldı). Açıkça currency gönderen istek değiştirilmez; yanlış para birimine kur dönüşümü yapılmaz.

**Gizleme süresi ve yenileme aralığı ayrıdır (10 Kasım 2026):** Bir teklif, oyun kademesinin yenileme aralığının `ltz.game.pricing.display-grace` (varsayılan 3) katı kadar gösterilir (kaynağın kendi bitişi, ör. indirim sonu, daha erkense o zaman gizlenir); böylece kısa bir servis duraklamasında fiyatlar kaybolmaz. Yenileme aralıkları (`ltz.game.pricing.ttl=PT20M`, dev ve canlı aynı): sıcak/ılık/soğuk 20 dk / 2 sa / 8 sa; gizleme süreleri bunların 3 katıdır (1 sa / 6 sa / 24 sa). `NO_OFFER` durumu da aynı gizleme süresiyle (soğuk aralığın 3 katı) geçerlidir.

### GAME — Giden sözleşme: IsThereAnyDeal fiyat sağlayıcısı (GAME-24)

Durum: IMPLEMENTED — anahtar boşsa kapalı; canlı ITAD yerel pilotu PASS (7 Kasım 2026).
Sorumlu: Hamza
Tüketici servisler: Game iç kullanımı; sağlayıcı frontend'e doğrudan açılmaz.

#### Endpoint
Game'in çağırdığı resmî uçlar: POST https://api.isthereanydeal.com/lookup/id/shop/61/v1 (Steam `app/{AppID}` → ITAD UUID), POST https://api.isthereanydeal.com/games/prices/v3?country={country}&vouchers=false (toplu ITAD UUID). İsimle otomatik eşleme yoktur; Steam AppID veya LTZ gameId değiştirilmez. Her tur en çok 50 oyun, toplam en çok iki HTTP çağrısı; oyun başına çağrı yoktur.

#### Yetkilendirme
Yalnız backend `ITAD-API-Key` başlığı. Anahtar URL/gövde/log/DTO'ya yazılmaz. `ITAD_API_KEY` boşsa ağ isteği yok. Kullanıcı boş .env.example satırını ve game-service Compose aktarımını onayladı. Kullanıcı daha sonra anahtarı sağladı ve yazmayı açıkça istedi; yalnız .env.dev dosyasına ITAD_API_KEY eklendi. OAuth bilgileri kullanılmadı. Anahtar veya gerçek ENV içeriği belgeye/teste/loga kopyalanmaz.

#### Path/Query Parameters ve Request Body
Steam mağazası kimliği 61; eşlemede `["app/570",…]`, fiyat sorgusunda `["<itad UUID>",…]`. Birincil pazar `ltz.game.pricing.country=US`, `currency=USD` (ek pazarlar `ltz.game.pricing.markets`). Sağlayıcı başka para birimi döndürürse sessiz dönüşüm yerine başarısız kontrol olarak kaydedilir. En fazla 5 teklif/oyun; kupon gerektiren fiyatlar kapalıdır. Resmî HTTPS itad.link ve isthereanydeal.com bağlantıları değiştirilmeden korunur; benzer görünen başka hostlar kabul edilmez. İstek User-Agent değeri LTZ-Game-Service/1.0'dır.

#### Response / Yenileme
Başlangıç 30 sn, turlar arası bekleme 15 sn (`ltz.game.pricing.sync.delay`); her yapılandırılmış pazar için turda en çok 10 parti × 200 aktif MAIN_GAME veya DLC/Steam oyunu yenilenir (ITAD isteklerinde istemci tarafı sınır: 5 dakikada ≈850 istek; bunun 150'si **sayfası açılan oyunlara ayrılmıştır**: toplu turlar pencerede en çok ≈700 isteğe ulaşır, ayrılmış pay yalnız `refreshNow` ile gelen sayfa açılışı yenilemelerine açıktır; toplu tur payı tüketse bile kullanıcının baktığı oyunun fiyatı yenilenebilir, ITAD'in kendi 429'u ise herkesi durdurur). Kademeli yenileme: SICAK (editör seçimi, son 90 günde çıkmış veya 30 gün içinde çıkacak oyun) `ltz.game.pricing.ttl` aralığıyla (dev ve canlıda 20 dk; yapılandırılabilir 1 dk–2 sa), ILIK (son 2 yıl) 6×, SOĞUK (diğer, tarihsiz) 24× aralıkla yeniden sorulur. Bu aralıklar hedeftir: sağlayıcı kotası (ITAD 429) yetmediğinde adaylar her turda kademeler arasında paylaştırılır (sıcak %40, ılık %30, soğuk %30; bir kademenin payını dolduracak aday yoksa artan pay aynı turda sonraki kademeye, yani ılık ve sonra soğuk kademeye devredilir; kota boş gitmez), böylece büyük sıcak talep ılık ve soğuk oyunları aç bırakmaz ve gerçek yenileme aralıkları oransal uzar; teklif son kullanma (gizleme) zamanı kademe aralığının `display-grace` (3) katına ve sağlayıcının satış bitişine göre kısaltılır, uzatılmaz. **Steam'in kendi fiyatı (10 Kasım 2026):** "Steam" mağaza satırı sıcak oyunlarda (`ltz.game.refresh.steam-price.hot-direct`, canlıda açık), ITAD'in Steam teklifi vermediği oyunlarda (`gap-fallback`; Steam'in ücretsiz/yakında dediği oyun hariç) ve sayfası açılan oyunlarda doğrudan Steam'den alınır ve ITAD'in Steam satırını ezer; Steam çağrısı başarısız olursa ITAD satırı kalır. Steam fiyatı yalnız para biriminin pazarla aynı olduğu doğrulanmış 12 pazarda alınır; birden çok satın alma seçeneğinde paket (bundle) olmayanların en düşük fiyatı seçilir. ITAD anahtarı yoksa yalnız Steam (sıcak + sayfası açılan) çalışır. Aday sırası: editör seçimi, sıcak→ılık→soğuk, en eski kontrol. Popülerlik/talep verisi güvenilir olmadığından kullanılmaz. Süresi geçen teklif güncel fiyat gibi gösterilmez (`STALE`): sunucu bayat durumda son bilinen teklifleri yanıtta döndürür; istemci bunları indirim rozeti ve üstü çizili eski fiyat olmadan, her satırda "güncel olmayabilir" rozeti ve en üstte son kontrol yaşı notuyla gösterir. Bayat veya doğrulanmış fiyatı olmayan (`STALE`, `UNAVAILABLE`) durumda istemci sayfa açılışı ipucuyla yenilenen veriyi görmek için en çok iki kez (12 sn ve 30 sn sonra) yeniden okur; `NO_OFFER`'da ve ücretsiz/çıkmamış oyunda yeniden okuma ve bayat liste yoktur. **Gözlem (12 Kasım 2026):** ITAD istemcisi her 429'u `ITAD kotasi: olay=429 ...` satırıyla (pencere içi istek sayısı, `Retry-After` ham değeri, engel süresi, art arda sayı) loglar, dakikada bir `ITAD ozet:` satırı yazar ve başarılı yanıtta `X-RateLimit*` başlıkları varsa yalnız gözlemler; yenileme turu satırı `sorgu_ms`, `itad_ms`, `steam_ms`, `yazma_ms`, `parti` alanlarını taşır. `node ops/game-freshness-report.mjs` pazar ve kademe kırılımını (taze, bayat, kontrolü gelmiş, NO_OFFER, FAILED), ITAD 429'unu ve yerel hız sınırı turlarını ayrı raporlar. **Hata yönetimi (12 Kasım 2026):** ITAD 429'u (`PRICE_RATE_LIMITED`), yerel hız sınırı (`PRICE_LOCAL_THROTTLE`) ve ITAD bloğu (`PRICE_PROVIDER_BLOCKED`) oyunun hatası değildir: oyunlar `FAILED` yazılmaz (`NO_OFFER` durumu bozulmaz), blok sırasında ağır aday sorgusu çalıştırılmaz ve sayfası açılan oyunun ipucu atılmaz, bloğun bitiminden sonra en çok iki kez yeniden denenir. Diğer hatalar `Retry-After` yoksa türüne göre bekletilir (geçici `PRICE_UNAVAILABLE` 2 dk, erişim hatası 15 dk, veri hatası 6 sa) ve `IllegalArgumentException` (geçersiz yanıt) `INVALID_PRICE_RESPONSE` sayılır; böylece aynı parti her turda yeniden başa gelip pazarı tıkamaz. Veri hatası veren parti ikiye bölünerek zehirli oyun ayıklanır (pazar/tur başına en çok 16 ek parti): yalnız tek oyuna inen ve diğer parçalar başarılıyken hata veren oyun 6 saat bekletilir (`zehirli_oyun=<id>` günlüğü); hiçbir parça başarılı olmazsa tüm parti 15 dk bekletilir. **Hız ayarı:** `ltz.game.pricing.rate.*` (`limit`, `reserve`, `window`, `max-wait`, `interactive-max-wait`, `adaptive`, `floor`, `increase-interval`). DEV varsayılanı `limit=150`, `reserve=30` (DEV anahtarı ekip tarafından paylaşılır ve ölçülen gerçek eşik 5 dakikada ≈160-220 istektir); canlı `850`/`150`. `adaptive=true`: kendi trafiğimiz etkin limitin en az yarısına ulaşmışken gelen 429'da etkin limit o ana kadar atılan istek sayısının %70'ine (en az `floor`; DEV 90, canlı 100) iner. Küçük bir gözlemde (restart sonrası kısa patlama, ekipten başka bir tüketici) gelen 429 limiti düşürmez, yalnız `Retry-After` bloğu geçerli olur. 429'suz her `increase-interval`'de `limit/10` artar ve yapılandırılmış limiti aşmaz; ayrılmış pay etkin limitle orantılı küçülür. Etkileşimli (sayfa açılışı) istekler en çok `interactive-max-wait` bekler. **Eşleme ve NO_OFFER (12 Kasım 2026):** ITAD'in eşleştiremediği Steam AppID 24 saat bellekte tutulur ve her partide yeniden `lookup` isteği doğurmaz. Fiyatı olmayan (`NO_OFFER`) oyunun yeniden kontrol aralığı kademe süresinin 6 katıdır (sıcak 2 sa, ılık 12 sa, soğuk 48 sa); yanıtta `NO_OFFER` gösterme süresi de aynı çarpanla genişler (DEV'de 144 saat, sonra `UNAVAILABLE`). Sayfası açılan oyun bu aralığı beklemeden yine hemen yenilenir. **Talebe göre pazar (12 Kasım 2026, V176):** yapılandırılmış 13 pazarın hepsi sürekli yenilenmez; `US/USD` ve `TR/TRY` her zaman, diğerleri yalnız son 7 günde en az 3 okuma almışsa (okunma sırasıyla en çok 3 tane) arka planda yenilenir. Etkin olmayan pazar yalnız sayfa açılışında yenilenir, süresi dolunca `STALE`/`UNAVAILABLE` görünür ve okunmaya başlayınca kendiliğinden etkin olur. Okumalar bellekte sayılır ve her turun başında `game_price_market_demand` tablosuna günlük sayaç olarak yazılır (pazar ve gün başına okuma sayısı, kişisel veri yok; 45 günden eski satırlar silinir). Ayarlar: `ltz.game.pricing.demand.*` (`enabled`, `always-markets`, `window`, `min-reads`, `max-secondary`); `enabled=false` 13 pazarın tamamını yenileyen eski davranışı geri getirir. Sayaç okunamazsa yalnız sabit pazarlar yenilenir. Uygulama süreci/örneği çoğalsa da DB kiralaması tek fiyat worker'ı sağlar. Ağ çağrısı transaction dışında; yalnız lease sahibi atomik snapshot yayımlar. Başarılı boş yanıtta teklif silinir ve NO_OFFER kaydedilir; yarım/geçersiz yanıtta eski snapshot korunur. Fiyat TTL veya provider expiry'den erken olan zamanda eskir; provider timestamp ayrıca korunur.

#### Hata Durumları
401/403 yeniden deneme yok; 429 Retry-After saniye/HTTP-date kalıcı next_attempt_at ile izlenir; başlık bozuksa 15 dk. 5xx/transport bir turu başarısız yapar, sıkı retry yoktur. Bağlantı/okuma 1/3 sn; redirect yok; yanıt en çok 4 MiB. Hatalar PRICE_ACCESS_DENIED, PRICE_RATE_LIMITED, PRICE_CURRENCY_UNAVAILABLE, PRICE_STALE_SOURCE, PRICE_MAPPING_LIMIT, AMBIGUOUS_PRICE_MAPPING, PRICE_UNAVAILABLE, INVALID_PRICE_RESPONSE gibi sabit kodlardır. Eksik/mükerrer/istenmeyen oyun satırı, bozuk sayı/UUID/URL fiyat olarak kabul edilmez.

#### Bağlantı
GamePriceSchedulingConfiguration → GamePriceService → GamePriceProvider / ItadPriceClient. Yeni bağımlılık yok. Kullanım koşulları: herkese açık ticari kullanım mümkün, rakip fiyat karşılaştırma ürünü oluşturmak yasak; fiyat/affiliate URL değiştirilemez; kaynak belirtmek önerilir. LTZ'nin kullanım uygunluğu sağlayıcıyla teyit edilmeden anahtar etkinleştirilmemeli. Deploy otomatik ücretli plana geçiş olarak belgelenmiyor; gelecekteki ücret/kota garantisi verilmez.
Resmî kaynaklar: https://docs.isthereanydeal.com/ ; https://github.com/IsThereAnyDeal/API/blob/master/docs/routes/lookup/gid-by-shopid.v1.yaml ; https://github.com/IsThereAnyDeal/API/blob/master/docs/routes/games/prices.v3.yaml .

#### Test Durumu
UNIT + INTEGRATION — sahte ITAD HTTP sunucusu + gerçek adaptör, PostgreSQL ve HTTP API. Frontend fiyat/atıf, bölgesel seçim, affiliate URL ve ekrandayken TTL dolması testleri eklendi. Gerçek anahtarla `node ops/dev.mjs e2e game-provider-pilot --allow-env-files --itad` PASS: gerçek eşleme/fiyat → geçici PostgreSQL → public API, TR/TRY ve TTL ikinci turu doğrulandı. Anahtar yalnız seçili test sürecinin ortamına aktarılır; normal CI dış ağa bağımlı değildir. Ticari kullanım uygunluğu, yüksek hacim kotası ve DEV/prod dağıtımı bu pilotla onaylanmış sayılmaz. `ltz.game.pricing.sync.enabled=false` zamanlamayı kapatır.

Son doğrulama: Game 428/428, LINE %97,96 / değişen %94,12, merkezi kalite ve Trivy kapıları PASS; BACKEND TEST CHECK PASSED. Frontend lint/typecheck ve 395 test PASS (1 mevcut SKIP); çalıştırıcı 3/3 PASS. `logs/game-itad-verify.log`.

### GAME — Giden sözleşme: IGDB detay kaynağı (GAME-17, GAME-23)

Durum: IMPLEMENTED — kod ve sahte sunucu testleri hazır; kimlik bilgisi yoksa **KAPALI** (hiçbir bean kurulmaz, IGDB'ye istek atılmaz). 5 Kasım 2026'da gerçek Twitch/IGDB anahtarlarıyla salt okunur canlı doğrulama yapıldı (Steam AppID 570): Twitch token isteği form gövdesiyle 200; `external_game_sources` adıyla Steam (id 1); `external_games` eşlemesi tek oyun; `games` alanları (`summary`, `first_release_date`, `involved_companies.company.name`, `language_supports` ve tür adları `Interface`/`Audio`/`Subtitles`) adaptörün beklediği biçimde. 7 Kasım 2026'da gerçek sağlayıcı → Game servisi → geçici PostgreSQL → güvenlik filtreleri etkin public API pilotu da geçti; DEV/prod dağıtımı yapılmadı.
Sorumlu: Hamza
Tüketici servisler: - (iç kullanım; sonucu `GET /api/v1/game/games/{gameId}` ve `/{gameId}/metadata` yanıtlarında Frontend görür)

#### Endpoint
Game'in **çağırdığı** uçlar (sahibi IGDB/Twitch; şema: api-docs.igdb.com): `POST https://id.twitch.tv/oauth2/token` ve `POST https://api.igdb.com/v4/{external_game_sources|external_games|games}` (Apicalypse gövdesi). Game bu iş için yeni bir HTTP ucu **açmaz**.

#### Yetkilendirme
Internal (Game → IGDB). Twitch client-credentials; `client_id`/`client_secret` yalnız ortam değişkeninden gelir ve **form gövdesinde** gönderilir (URL'de değil). Token bellekte tutulur, bitiminden önce yenilenir. IGDB'ye `Client-ID` ve `Authorization: Bearer` başlıklarıyla gidilir. İki kimlik bilgisi de dolu değilse kaynak kapalıdır (fail-closed).

#### Eşleme ve alanlar
1. **Eşleme:** Katalogdaki Steam AppID, IGDB `external_games` kaydıyla tam eşleşme kanıtıyla bulunur: `external_game_source` Steam kaynağının kimliği **adından** çözülür (kullanımdan kalkan `category` ve sabit kimlik kullanılmaz). Sıfır aday `PROVIDER_ITEM_NOT_FOUND`, birden çok farklı IGDB oyunu `AMBIGUOUS_PROVIDER_MAPPING` verir; **otomatik birleştirme yapılmaz**, kanonik `gameId` değişmez. İkisi de kalıcı hatadır (yeniden denenmez; yönetici sıfırlayana kadar durur).
2. **Alanlar (yalnız IGDB'nin verdiği):** açıklama (`summary`), çıkış tarihi (`first_release_date`), geliştirici/yayıncı (`involved_companies`), dil desteği (`language_supports`). Veri yoksa hiçbir alan uydurulmaz; boş yanıt mevcut veriyi silmez.
3. **GAME-23 dil verisi:** Dil kodu IGDB'nin yerel ayarıdır, küçük harfe çevrilir (`tr-tr`, `en-us`); dil ailesine indirgenmez. IGDB yalnız desteklenen türleri listeler: listelenmeyen arayüz/ses/altyazı **UNKNOWN** kalır, UNSUPPORTED sayılmaz; bilinmeyen tür adları ve bozuk yerel ayarlar atlanır. Yazılan veri `game_language_supports` + provenance (`LOCALIZATION`, kaynak `IGDB`, doğrulanmamış) olarak saklanır. Düz dil listesi (`game_languages`, `language` filtresi) yalnız **boşsa** doldurulur; yönetici verisi ezilmez. Dil filtresi saklanan kodla birebir eşleşir (ör. `language=tr-tr`).
4. **Kilitler:** Yöneticinin manuel düzelttiği alanlar (`DESCRIPTION`, `RELEASE_DATE`, `DEVELOPERS`, `PUBLISHERS`, `LOCALIZATION`) IGDB verisiyle ezilmez.
5. **Provenance:** Her alan için kaynak `IGDB` yazılır (katalog kaynağı `STEAM` kalır). Arayüz IGDB atfını göstermelidir.

#### Hata ve güvenilirlik davranışı
Zaman aşımı 2 sn / 5 sn, yönlendirme izlenmez, gövde ≤1 MiB. İstekler arası en az 300 ms (IGDB sınırı 4 istek/sn; en çok 8 açık istek). Hata kodları mevcut yeniden deneme politikasına uyar: `RATE_LIMITED` (Retry-After), `PROVIDER_UNAVAILABLE` (5xx), `PROVIDER_TRANSPORT_ERROR` geçicidir; `PROVIDER_ACCESS_DENIED` (401/403; token atılır, aynı çağrıda yeniden deneme yok), `INVALID_PROVIDER_RESPONSE` ve eşleme hataları kalıcıdır. Hata iletilerine ve loglara anahtar, token, URL veya ham yanıt yazılmaz. IGDB kesintisi yerel okumayı bozmaz; GET yalnız yerel veriyi okur.

#### Bağlantı
Frontend: -
Diğer mikroservisler: Game, katalog sağlayıcısını (Steam) değiştirmez; yalnız detay yeteneği ve provenance kaynağı eklenir. Yeni ENV adları: `IGDB_CLIENT_ID`, `IGDB_CLIENT_SECRET` (`.env.example` ve compose'a eklendi). **Ticari kullanım:** IGDB belgesi API'nin Twitch Developer Service Agreement şartlarıyla yalnızca ticari olmayan kullanım için ücretsiz olduğunu söyler; ticari çıkışta Twitch ile ayrıca anlaşma gerekir, canlıya çıkmadan önce karar verilmelidir. Şema değişikliği yoktur (provenance kaynağı serbest metindir).

#### Test Durumu
UNIT + INTEGRATION — `IgdbDetailSourceTest` (belgelenmiş istek biçimi ve başlıklar, gizli anahtarın URL'de olmaması, token/kaynak kimliği önbelleği ve süre dolunca yenileme, sıfır/belirsiz eşleme, enjeksiyon denemeleri, 401/403/429/5xx/ulaşılamaz, Twitch hataları, bozuk yanıt, hız aralığı), `IgdbConfigurationTest` (kimlik yokken hiçbir değişiklik, kısmi kimlik kapalı, iki kimlikle yalnız detay yeteneği eklenir, https zorunlu), `PhaseTwoCatalogTest` (dil desteği + provenance kaynağı, manuel kilit, boş yanıt veriyi silmez, düz liste yalnız boşken). Canlı IGDB: `ITGameProviderLivePilot` / `node ops/dev.mjs e2e game-provider-pilot --allow-env-files` ile gerçek sağlayıcı, geçici PostgreSQL, public HTTP controller ve TTL tekrar okuması PASS (7 Kasım 2026). Normal CI dış ağa bağımlı değildir. DEV/prod dağıtımı NOT VERIFIED.

### GAME — Herkese açık geliştirici içeriği (GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/game/games/{gameId}/developer-content

#### Yetkilendirme
Public GET. Yalnız ACTIVE oyunlar; yalnız VISIBLE (moderasyonla gizlenmemiş, silinmemiş) içerik.

#### Path Parameters
- gameId: UUID, zorunlu

#### Response — 200
`contributor` her zaman `DEVELOPER`: içerik katalog/sağlayıcı verisi değil, oyunun yetkili geliştiricisi tarafından eklenmiştir ve yayın öncesi onaylanmamıştır. Yazar kimliği dönmez.
```json
{
  "gameId": "UUID",
  "contributor": "DEVELOPER",
  "description": { "text": "düz metin", "updatedAt": "UTC" },
  "media": [ { "id": "UUID", "type": "IMAGE|VIDEO|DEMO", "url": "https://…", "altText": "…|null", "createdAt": "UTC" } ],
  "updateNotes": [ { "id": "UUID", "title": "…", "body": "düz metin", "createdAt": "UTC", "updatedAt": "UTC" } ]
}
```
`description` içerik yoksa null; listeler boş olabilir. Metinler düz metindir, istemci kaçışlı göstermelidir (HTML işlenmez). En fazla 50 güncelleme notu, yeniden eskiye sıralı.

#### Hata Durumları
- 400: Geçersiz UUID.
- 404: Oyun bulunamadı veya ACTIVE değil.
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Oyun sayfasında katalog verisinden ayrı bölüm olarak gösterilir.

#### Test Durumu
INTEGRATION — yalnız görünür içerik, gizlenen içeriğin çıkması/geri gelmesi, yazar kimliği sızıntısı olmaması, boş içerik, arşivlenmiş/olmayan oyun.

### GAME — Yönetici: oyun oluşturma (GAME-07)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
POST /api/v1/game/admin/games

#### Yetkilendirme
Admin. Auth sözleşmesine uygun Bearer JWT ve birebir `ADMIN` rolü zorunludur (GAME ortak Auth notuna bakınız). Aktör kimliği yalnız doğrulanmış `sub` UUID'sinden alınır. İmza kaynağı yokken token kabul edilmez; hatalı yapılandırma uygulama başlangıcını engeller.

#### Request Body
```json
{
  "title": "zorunlu, ≤256", "gameType": "zorunlu: MAIN_GAME|DLC|DEMO|SOUNDTRACK|SOFTWARE|VIDEO|PACKAGE|HARDWARE|UNKNOWN",
  "description": "≤16000", "releaseDate": "yyyy-MM-dd", "earlyAccess": true,
  "languages": ["tr", "en"], "developers": ["…"], "publishers": ["…"],
  "genres": ["action"], "categories": ["single-player"], "tags": ["indie"], "platforms": ["pc"],
  "coverUrl": "https://… (izinli görsel hostu)"
}
```
Köken (`INTERNAL`), durum (`ACTIVE`) ve `gameId` sunucuda belirlenir; istekte gönderilirse 400. Terim kodları `[a-z0-9][a-z0-9-]{0,63}`; yoksa sözlüğe eklenir. Diller küçük harf BCP47 benzeri kod.

#### Response — 201
AdminGameResponse: `gameId`, `status`, `version`, `updatedAt`, `game` (ortak detay yanıtı), `manualOverrides` (INTERNAL oyunda boş). `metadataCompleteness` yalnız var olan veriyi yansıtır (INDEX_ONLY/PARTIAL), FULL iddiası yoktur.

#### Hata Durumları
- 400: Doğrulama, bilinmeyen alan, geçersiz terim/dil/URL (`code`: `INVALID_TITLE`, `INVALID_MEDIA_URL` vb.).
- 401: Token yok/geçersiz. 403: Rol ADMIN değil.
- 500: Beklenmeyen sunucu hatası.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Eylem `game_admin_audits` kaydına (append-only) yazılır.

#### Test Durumu
INTEGRATION — oluşturma, public katalogda görünme, istemci kontrollü alanların reddi, doğrulama, denetim kaydı.

GAME-23 — Yukarıdaki admin oluşturma isteğine isteğe bağlı `localization` eklenmiştir; eski istekler değişmez:
```json
{"metadataLanguage":"tr-TR","dataState":"AVAILABLE","languageSupport":[{"languageCode":"tr","interfaceSupport":"SUPPORTED","audioSupport":"UNKNOWN","subtitleSupport":"UNKNOWN"}],"verified":false,"evidence":"Dil bilgisi kaynak üzerinden kontrol edildi"}
```
`evidence` nesne varsa 8–1000 karakterdir. En çok 100 benzersiz normalize dil kodu; boş/dil etiketi olmayan metin reddedilir. Türkçe/Turkish/Turkce etiketleri `tr` olarak normalize edilir; HTML/asterisk metni destek yok diye yorumlanmaz, 400 döner. Eksik destek türü UNKNOWN olur. AVAILABLE için dolu ayrıntı listesi, diğer durumlar için boş liste gerekir. Eksik liste güncellemede mevcut listeyi korur; `[]` açıkça temizler. Dil kodu null ise mevcut değer kalır; boş metin metadata dilini temizler. `verified` opsiyoneldir; sadece `true` ile admin açık doğrulama beyanı yaparsa sunucu saatiyle `verifiedAt` kaydedilir. UNKNOWN/INVALID doğrulanmış sayılamaz. Sonraki sıradan düzenleme önceki doğrulama zamanını kaldırır. İstemci `source`/`verifiedAt`/operatör atayamaz. Bu alanlar role/sürüm/audit sınırlarını değiştirmez.
Test: INTEGRATION — `LocalizationMetadataTest`; eski istek, durum ayrımı, rol, sürüm, kilit/senkronizasyon, kaynak ve doğrulama testleri. Migration: `LocalizationMigrationTest` V40→V171 veri koruması.
### GAME — Yönetici: oyun görünümü (GAME-07)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
GET /api/v1/game/admin/games/{gameId}

#### Yetkilendirme
Admin (Auth sözleşmesine uygun Bearer JWT, rol `ADMIN`; ortak doğrulama kuralları için bkz. GAME Auth notu).

#### Response — 200
AdminGameResponse (ARCHIVED oyunlar dahil; MERGED da görülebilir). `version` PATCH için iyimser kilit sürümüdür; `manualOverrides` senkronizasyonun ezmediği alanlardır.

#### Hata Durumları
- 400: Geçersiz UUID. 401/403: Kimlik/rol. 404: Oyun yok.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.

#### Test Durumu
INTEGRATION.

### GAME — Yönetici: oyun güncelleme ve manuel düzeltme (GAME-07)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
PATCH /api/v1/game/admin/games/{gameId}

#### Yetkilendirme
Admin (Bearer JWT, rol `ADMIN`).

#### Request Body
GAME-23: isteğe bağlı localization nesnesi oluşturma isteğiyle aynı kurallara tabidir. Gönderilmezse yeni ve eski dil verileri değişmez; LOCALIZATION manuel kilidi EXTERNAL oyunda yeniden kullanılır.

`version` zorunlu. Diğer alanlar oluşturmadakiyle aynıdır ve yalnız gönderilenler değişir: gönderilmeyen (null) alan değişmez; boş metin/boş dizi alanı açıkça temizler. Bu nedenle kısmi istek sağlayıcı alanlarını silmez. `releaseDate` ve `earlyAccess` bu fazda yalnız ayarlanır, null'a döndürülemez.

#### Response — 200
AdminGameResponse. Değişiklik yoksa sürüm ve denetim kaydı değişmez. Dönen `version` istekteki tüm yazmalardan sonraki nihai sürümdür.
**Manuel düzeltme koruması:** EXTERNAL oyunda `title`, `description`, `releaseDate`, `gameType`, `developers`, `publishers` alanlarından gerçekten değişenler `manualOverrides` içine kilitlenir; katalog aktarımı ve detay yenilemesi bu alanları ezmez. Kilit `manual-overrides/{field}/release` ile kaldırılır. INTERNAL oyunda kilit gerekmez.

#### Hata Durumları
- 400: Doğrulama / `version` yok. 401/403: Kimlik/rol. 404: Oyun yok.
- 409: `VERSION_CONFLICT` (eski sürüm), `GAME_MERGED`, `CONCURRENT_MODIFICATION`.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Eylem ve değişen alan adları denetim kaydına yazılır (içerik metni yazılmaz).

#### Test Durumu
INTEGRATION — kısmi güncelleme, sürüm çakışması, kilitlenen alanların katalog aktarımı ve detay yenilemesinde korunması.

### GAME — Yönetici: oyunu arşivleme ve geri alma (GAME-07)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli); Library/Review (yan etki: kartlar `unavailable` döner)

#### Endpoint
POST /api/v1/game/admin/games/{gameId}/archive
POST /api/v1/game/admin/games/{gameId}/restore

#### Yetkilendirme
Admin (Bearer JWT, rol `ADMIN`).

#### Request Body
```json
{ "reason": "zorunlu, 8–1000 karakter" }
```

#### Response — 200
AdminGameResponse. Arşivleme görünürlüğü kapatır (public detay/kart/liste/batch'te görünmez, editör seçimi temizlenir); oyun ve alt verileri **fiziksel olarak silinmez**. Fiziksel silme uç noktası bilinçli olarak yoktur: Library/Review referansları başka servislerde olduğundan doğrulanamaz. İşlemler idempotenttir; tekrar çağrı denetim kaydı eklemez.

#### Hata Durumları
- 400: Gerekçe yok/kısa. 401/403. 404: Oyun yok. 409: `GAME_MERGED` (kimlik birleştirme işlemidir).

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. `ARCHIVE_GAME` / `RESTORE_GAME` denetim kaydı gerekçeyle yazılır.

#### Test Durumu
INTEGRATION — gizlenme, veri korunması, idempotency, geri alma, MERGED reddi, gerekçe doğrulaması.

### GAME — Yönetici: dış kimliği yeniden eşleme ve ayırma (GAME-26)

Durum: IMPLEMENTED — iki modlu. **Varsayılan (`ltz.game.identity.coordination.enabled=false`)**: mevcut korumalı davranış değişmez; no-op reassign 200, gerçek reassign ve tüm split istekleri 409 `FOREIGN_REFERENCE_SAFETY_UNVERIFIED`. **Bayrak açıkken**: iki aşamalı prepare/finalize koordinasyonu çalışır; Game koordinatördür ve yalnız **hiç referansı olmayan** oyunlarda gerçek taşıma/ayırma yapar (iş kuralı 7 Kasım 2026'da onaylandı). Katılımcılar: Library, Review, Community, Content, Event (`events.game_id`), LFP (`lfp_listings.game_id`); Game'in kendi tabloları yerel olarak sayılır. Performance katılımcısı iptal edildi. Recommendation yalnız türetilmiş veri tuttuğundan katılımcı **değildir**. Gerçek Auth + Game + katılımcılar ortak kabulü ve DEV dağıtımı **NOT VERIFIED**.

Auth'ta `game-identity:prepare|finalize|read|decision:read` kapsamları ve hedef çiftleri tanımlı ve uygulanmıştır; bu yalnız servis token izinleridir.

Sözleşme: `docs-Game Service/GAME-26-Servis-Sahipleri-Entegrasyon-Sozlesmesi.md`, karar: `docs/decisions/0002-oyun-dis-kimlik-duzeltme.md`.
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
POST /api/v1/game/admin/identity/reassign
POST /api/v1/game/admin/identity/split

#### Yetkilendirme
Auth sözleşmesine uygun Bearer JWT; yalnız `ADMIN`.

#### Path/Query Parameters
Yok.

#### Request Body
Header: `Idempotency-Key` — bayrak kapalıyken yok sayılır; **bayrak açıkken zorunludur**, deseni `[A-Za-z0-9._:-]{8,128}`. Aynı anahtar + aynı gövde aynı sonucu verir (replay); aynı anahtar + farklı gövde 409.
```json
{
  "provider": "STEAM",
  "externalId": "12345",
  "expectedGameId": "11111111-1111-1111-1111-111111111111",
  "targetGameId": "22222222-2222-2222-2222-222222222222",
  "evidence": "Yönetici tarafından incelenen eşleme gerekçesi"
}
```
`targetGameId` yalnız reassign için zorunludur; split isteğinde gönderilmez.
Provider STEAM; externalId pozitif uint32 kanonik ondalık kimliktir. expectedGameId zorunlu mevcut eşlemedir. Gerekçe 8–1000 karakterdir. `force` gibi ek alanlar reddedilir.

#### Response — 200
Bayrak kapalı: reassign yalnız mevcut=beklenen=hedef olduğunda 200 `{ "gameId": "..." }` (no-op; veri ve başarı audit'i oluşmaz).
Bayrak açık, koordine edilmiş başarı:
```json
{ "gameId": "22222222-2222-2222-2222-222222222222", "operationId": "33333333-3333-3333-3333-333333333333", "state": "COMMITTED" }
```
Split'te `gameId` önceden ayrılmış yeni oyunun kimliğidir. Başarıda Game eşlemeyi değiştirir, audit yazar ve türetilmiş önbellekleri (`game_price_quotes`, `game_price_refresh_state`, `game_localized_descriptions`) siler; oyunların derlenmiş puan izdüşümünü (`game_rating_projection`, "satır yok = puanlanmamış") ve DLC üst bağlantılarını (`parent_game_id` ile `DLC_PARENT` kaynak kaydı; ilgili DLC'ler yeniden bağlanır) da sıfırlar; tüm katılımcılara COMMITTED kararı dayanıklı kuyrukla (kira + fence + üstel geri çekilme) iletilir.

#### Hata Durumları
- 400: Eksik/geçersiz gövde, kimlik, gerekçe veya `Idempotency-Key` (`INVALID_GAME_IDENTITY_OPERATION`).
- 401/403: Kimlik doğrulama/ADMIN rolü.
- 404: Dış referans veya aktif hedef oyun bulunamadı.
- 409: `REFERENCE_MAPPING_CONFLICT` (beklenen eşleme eski), `FOREIGN_REFERENCE_SAFETY_UNVERIFIED` (bayrak kapalı), `GAME_REFERENCES_EXIST` (Game'de veya bir katılımcıda referans var), `GAME_IDENTITY_PARTICIPANT_REJECTED` (katılımcı reddetti), `GAME_IDENTITY_OPERATION_IN_PROGRESS` (aynı kimlik/oyun için açık operasyon; yanıt `operationId` taşır), `GAME_IDENTITY_IDEMPOTENCY_CONFLICT`.
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (katılımcı erişilemez, kilit zaman aşımı, zaman aşımı). İşlem ABORTED olarak kayıtlanır; tüm katılımcılara ABORTED iletilir. Operasyon kaydı başlamadan DB erişimi geçici koparsa (kilit zaman aşımı dahil) hiçbir kayıt oluşmaz ve istemci aynı anahtarla güvenle yeniden dener. Sürücü beklenmeyen bir çalışma zamanı hatası alırsa operasyon `COORDINATOR_ERROR` nedeniyle ABORTED yapılır (commit gerçekte yapılmışsa karar değişmez, COMMITTED olarak teslim sürer); süreç çökerse kurtarma işçisi `COORDINATOR_TIMEOUT` ile iptal eder.
Yanıtlar ProblemDetail biçimindedir (`code`, uygunsa `operationId`).

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.
Diğer mikroservisler: game-service → library, review, community, content, event, lfp (`/internal/v1/game-identity/operations/{id}/prepare|finalize`). Game'in yerel referansları (`game_developer_grants`, `game_developer_contents`, `game_developer_media`, `game_update_notes`, `game_achievement_definitions`, `game_developer_feedback`) aynı sayıma dahildir; bu yazıcılar (`DeveloperGrantService`, `DeveloperContentService`, `GameModuleService`, `GameFeedbackService`) hazırlık sırasında 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`, oyun kilidi 2 sn içinde alınamazsa 503 `GAME_IDENTITY_COORDINATION_UNAVAILABLE` verir; yetki denetimi (403) bu engelden önce yapılır. Etkilenen uçların kendi "Hata Durumları" bölümleri: geliştirici yetkisi verme, açıklama, medya ekleme, güncelleme notu ekleme, başarım tanımı ve geri bildirim oluşturma.
Kalıcı tablolar: `game_identity_operations`, `game_identity_operation_participants` (migration V177).
Zamanlanmış işçi (`ltz.game.identity.coordination.worker`, varsayılan açık): takılı PREPARING operasyonları COORDINATOR_TIMEOUT ile ABORTED yapar ve bekleyen finalize çağrılarını yeniden dener; bayraktan bağımsız çalışır.
ENV önerisi (onay bekliyor): `ltz.game.identity.coordination.enabled` (varsayılan false) ve isteğe bağlı `...urls.<katılımcı>`; yeni gizli değer yoktur. Katılımcı adresleri mevcut `LIBRARY_SERVICE_URL`, `REVIEW_SERVICE_URL`, `COMMUNITY_SERVICE_URL`, `CONTENT_SERVICE_URL`, `EVENT_SERVICE_URL`, `LFP_SERVICE_URL` değişkenlerinden okunur (boşsa `http://<ad>:8080`); bayrak açıkken katılımcı listesi altı servisin hepsini içermiyorsa uygulama açılışı reddeder. Katılımcı kümesi **operasyon başlarken dondurulur** (`game_identity_operation_participants`); altı katılımcıya geçişten önce dört katılımcıyla başlamış bir operasyon, kendi dondurulmuş kümesiyle kurtarılır/teslim edilir (silinmez, yeniden yazılmaz) (kısmi katılımcıyla koordinasyon çalışmaz). Karar teslimi tekrar tekrar başarısız olursa (5. denemeden itibaren) WARN log yazılır; bu operasyonlar için tek gözlemlenebilirlik sinyalidir.

#### Test Durumu
INTEGRATION — gerçek PostgreSQL üzerinde `GameIdentityCoordinationTest` (24: committed reassign/split, replay, abort yolları, mapping değişimi, çakışma, kayıp ACK ve yeniden iletim, kilit/fence, yarış, yerel yazıcı korumaları), `GameIdentityParticipantClientTest` (7), `GameIdentityCoordinationMigrationTest`, `GameIdentityCoordinationDisabledTest` (bayrak kapalıyken işçi/durum/karar uçları), `GameIdentityCoordinationPropertiesTest`; mevcut korumalı yol testleri (`GameIdentitySafetyTest`, `AdminGameIdentityControllerTest`) korunur. **Gerçek çok servisli kabul (11 Aralık 2026, izole PostgreSQL + Auth, Game, Library, Review, Community, Content jar'ları, gerçek Auth servis token'ları; kullanıcı/admin token'ları fixture anahtarıyla imzalıdır, gerçek login DEĞİLDİR):** 63/63 kontrol PASS (başarı, replay, çakışma, referans reddi, katılımcı kesintisi + yeniden iletim, split, çözücüyle kendi kendine kurtarma, yetkilendirme, bayrak kapalı). Event/LFP katılımcı olmadığından bayrak etkinleştirmesi BLOCKED; DEV dağıtımı ve Sonar NOT VERIFIED.

### GAME — Yönetici: kimlik operasyonu durumu (GAME-26)

Durum: IMPLEMENTED (bayrak açıkken anlamlıdır; kapalıyken kayıt oluşmaz, her sorgu 404 döner).
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
GET /api/v1/game/admin/identity/operations/{operationId}

#### Yetkilendirme
Bearer JWT; yalnız `ADMIN`.

#### Path/Query Parameters
- operationId: UUID, zorunlu.

#### Response — 200
`{ "operationId", "kind", "state" (PREPARING | COMMITTED | ABORTED), "abortReason", "sourceGameId", "targetGameId", "participants": [ { "participant", "prepareState" (PENDING | PREPARED | REJECTED | FAILED), "finalizeState" (PENDING | ACKED), "finalizeAttempts" } ] }`. Kanıt metni, kişisel veri, token veya iç hata ayrıntısı içermez.

#### Hata Durumları
- 400: operationId geçersiz.
- 401/403: kimlik doğrulama/ADMIN rolü.
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND`.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.

#### Test Durumu
INTEGRATION — `GameIdentityCoordinationTest` (ADMIN durumu okur; USER/anonim reddedilir). Ortak kabul NOT VERIFIED.

### GAME — Internal: katılımcıların koordinatör kararını okuması (GAME-26)

Durum: IMPLEMENTED — bayrak kapalıyken operasyon olmadığından 404 döner.
Sorumlu: Hamza
Tüketici servisler: library-service, review-service, community-service, content-service

#### Endpoint
GET /internal/v1/game-identity/operations/{operationId}/decision

#### Yetkilendirme
Internal; Gateway'de route edilmez. Servis token'ı: `typ=svc+jwt`, `aud=game-service`, kapsam `game-identity:decision:read`. Çağıranın `sub` değeri `svc:<katılımcı>` olmalı ve operasyonun katılımcılarından biri olmalıdır; başka servisler 403 alır. Kullanıcı JWT'si kabul edilmez.

#### Path/Query Parameters
- operationId: UUID, zorunlu.

#### Response — 200
`{ "contractVersion": 1, "operationId": "uuid", "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid", "participants": ["library-service", "..."], "state": "PREPARING | COMMITTED | ABORTED", "decisionVersion": 1 }` (`decisionVersion` PREPARING iken null). Katılımcı yalnız COMMITTED/ABORTED kararını uygular; PREPARING kararı engeli kaldırmaz.

#### Hata Durumları
- 401/403: token, kapsam veya katılımcı eşleşmesi hatalı.
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND`. Katılımcı 404'ü karar saymaz; engel kalkmaz.

#### Bağlantı
Frontend: Yok. Katılımcılar yalnız finalize çağrısı kaybolduğunda zamanlanmış çözücüyle çağırır.

#### Test Durumu
INTEGRATION — `GameIdentityCoordinationTest` (karar ucu, başka servis reddi); katılımcı tarafı `GameIdentityDecisionClientTest`. Ortak kabul NOT VERIFIED.

### GAME — Yönetici: manuel düzeltme kilidini kaldırma (GAME-07)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
POST /api/v1/game/admin/games/{gameId}/manual-overrides/{field}/release

#### Yetkilendirme
Admin (Bearer JWT, rol `ADMIN`).

#### Path Parameters
- gameId: UUID. field: `TITLE|DESCRIPTION|RELEASE_DATE|GAME_TYPE|DEVELOPERS|PUBLISHERS`.

#### Request Body
`{ "reason": "zorunlu, 8–1000 karakter" }`

#### Response — 200
AdminGameResponse. Sonraki senkronizasyon bu alanı sağlayıcı verisiyle yeniden yazabilir.

#### Hata Durumları
- 400: Geçersiz alan/gerekçe. 401/403. 404: Oyun veya kilit yok (`OVERRIDE_NOT_FOUND`).

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. `RELEASE_OVERRIDE` denetim kaydı.

#### Test Durumu
INTEGRATION.

### GAME — Yönetici: editör (popüler) listesi (GAME-20 yönetim girişi)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
PUT /api/v1/game/admin/popular

#### Yetkilendirme
Admin (Bearer JWT, rol `ADMIN`).

#### Request Body
```json
{ "gameIds": ["UUID, sıralı, ≤100, benzersiz"], "reason": "zorunlu, 8–1000 karakter" }
```
Boş liste mevcut seçimi temizler. Yalnız ACTIVE MAIN_GAME seçilebilir; tüm liste doğrulanır, hatalı komut önceki listeyi değiştirmez.

#### Response — 204

#### Hata Durumları
- 400: Geçersiz/yinelenen/olmayan/uygun olmayan oyun, gerekçe. 401/403.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Seçen aktör kimliği ve gerekçe oyuna yazılır; `SET_EDITORIAL` denetim kaydı eklenir. Okuma: `GET /api/v1/game/games/popular`.

#### Test Durumu
INTEGRATION.

### GAME — Yönetici: geliştirici yetkisi (GAME-12)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
POST /api/v1/game/admin/games/{gameId}/developers
GET /api/v1/game/admin/games/{gameId}/developers
POST /api/v1/game/admin/games/{gameId}/developers/{developerUserId}/revoke

#### Yetkilendirme
Admin (Bearer JWT, rol `ADMIN`).

#### Request Body
Verme: `{ "developerUserId": "UUID", "reason": "8–1000" }`. Geri alma: `{ "reason": "8–1000" }`.

#### Response
Verme 200: `{ "grantId", "gameId", "developerUserId", "grantedAt" }`; aynı geliştirici/oyun için tekrar çağrı aynı aktif kaydı döndürür (idempotent, tek aktif kayıt DB kısıtıyla korunur). Listeleme 200: aktif yetkiler. Geri alma 204; yetki kaydı silinmez, `revoked_*` alanlarıyla kapatılır.
Bu kayıt yalnız **oyun bazlı yetkidir**. Kullanıcının `GAME_DEVELOPER` rolüne sahip olup olmadığı Auth Service'in konusudur; kullanım anında token rolü ve bu yetki ayrı ayrı denetlenir.

#### Hata Durumları
- 400: Doğrulama. 401/403. 404: Oyun yok veya (geri almada) aktif yetki yok (`GRANT_NOT_FOUND`).
- Yalnız `POST .../developers` (yetki verme): `409 GAME_IDENTITY_OPERATION_IN_PROGRESS` (GAME-26: oyun için açık kimlik operasyonu varsa yeni ilişki yazılmaz) ve `503 GAME_IDENTITY_COORDINATION_UNAVAILABLE` (oyun kilidi 2 sn içinde alınamadı; güvenle yeniden denenebilir).

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. `GRANT_DEVELOPER` / `REVOKE_DEVELOPER` denetim kayıtları.

#### Test Durumu
INTEGRATION + DB kısıtı testleri.

### GAME — Geliştirici: yönetilen oyunlar ve içerik görünümü (GAME-12, GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (geliştirici alanı)

#### Endpoint
GET /api/v1/game/developer/games
GET /api/v1/game/developer/games/{gameId}/content

#### Yetkilendirme
Owner. Auth sözleşmesine uygun Bearer JWT; rol `GAME_DEVELOPER` **ve** o oyun için aktif geliştirici yetkisi gerekir (ikisi ayrı denetlenir). Yetkisiz oyun için 403 (IDOR); ARCHIVED oyun için 404. Ortak doğrulama kuralları için bkz. GAME Auth notu.

#### Response — 200
`/games`: `[ { "gameId", "title" } ]` (yalnız yetkili ve ACTIVE oyunlar). `/content`: açıklama (durum, sürüm, moderasyon gerekçesi), medya ve güncelleme notları; silinmiş kayıtlar hariç, HIDDEN kayıtlar durumuyla birlikte görünür.

#### Hata Durumları
- 401: Token yok/geçersiz. 403: Rol veya oyun yetkisi yok (`ACCESS_FORBIDDEN`). 404: Oyun ACTIVE değil.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.

#### Test Durumu
INTEGRATION — rol var/yetki yok, yetki var/rol yok, başka oyun, geri alınmış yetki, arşivlenmiş oyun.
Geliştirici içerik yazmaları ve yetki iptali aynı oyun satırını transaction sonuna kadar kilitler.
READ COMMITTED altında kilit beklenirken commit edilen iptal, yazma öncesindeki ikinci yetki okumasında reddedilir (403).
`DeveloperRevocationRaceTest`, iptalin önce commit edildiği ve yazmanın kilidi önce aldığı iki sırayı gerçek PostgreSQL ile sınar.

### GAME — Geliştirici: açıklama (GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (geliştirici alanı)

#### Endpoint
PUT /api/v1/game/developer/games/{gameId}/description

#### Yetkilendirme
Owner (rol `GAME_DEVELOPER` + oyun yetkisi).

#### Request Body
```json
{ "description": "düz metin, 1–8000", "version": "mevcut içerik varsa zorunlu (iyimser kilit)" }
```
Sunucu yalnız `description` ve `version` alanlarını kabul eder; yazar ve durum sunucuda belirlenir. Kontrol karakterleri reddedilir. İçerik katalog açıklamasından (`games.description`) ayrı saklanır.

#### Response — 200
`{ "text", "status", "version", "moderationReason", "updatedAt" }`

#### Hata Durumları
- 400: Doğrulama. 401/403/404.
- 409: `VERSION_CONFLICT`, `CONTENT_HIDDEN` (moderasyonla gizli içerik düzenlenemez), `CONCURRENT_MODIFICATION`, `GAME_IDENTITY_OPERATION_IN_PROGRESS` (GAME-26: oyun için açık kimlik operasyonu).
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (oyun kilidi 2 sn içinde alınamadı; yeniden denenebilir). Yetki, GAME-26 engelinden ÖNCE denetlenir: yetkisiz çağıran 403 alır, operasyon durumunu 409 ile öğrenemez.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.

#### Test Durumu
INTEGRATION.

### GAME — Geliştirici: medya bağlantıları (GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (geliştirici alanı)

#### Endpoint
POST /api/v1/game/developer/games/{gameId}/media
DELETE /api/v1/game/developer/games/{gameId}/media/{mediaId}

#### Yetkilendirme
Owner (rol `GAME_DEVELOPER` + oyun yetkisi).

#### Request Body
```json
{ "type": "IMAGE|VIDEO|DEMO", "url": "https://…", "altText": "≤200, isteğe bağlı" }
```
**Bağlantı politikası:** yalnız bağlantı saklanır; sunucu bu adreslere istek atmaz. Zorunlu: HTTPS, tam host eşleşmesi ve tür bazlı yol öneki allowlist'i, kullanıcı bilgisi/port/fragment yok, IP/alan adı taklidi yok, ASCII RFC 3986 karakterleri, ≤1024; yolda nokta segmenti, çift eğik çizgi, yüzde kodlaması ve noktalı virgül yok; görsellerde `.jpg/.jpeg/.png/.webp/.gif` uzantısı. Kaynaklar `application.properties` içinde `ltz.game.media.{image,video,demo}-sources` ile merkezi yönetilir (kayıt biçimi `host` veya `host/yol-öneki`). Varsayılanlar gerçek Steam sayfası ve örnek URL'lerle doğrulanmıştır: görsel `shared.akamai.steamstatic.com` ve `shared.fastly.steamstatic.com` (`/store_item_assets/steam/apps/`) ile `cdn.akamai.steamstatic.com` (`/steam/apps/`); video `www.youtube.com` (`/watch`, `/embed/`), `www.youtube-nocookie.com` (`/embed/`), `youtu.be`, `vimeo.com`, `player.vimeo.com` (`/video/`); demo `store.steampowered.com` (`/app/`). Dosya yükleme yoktur. Tür başına sınır: 10 görsel, 5 video, 3 demo.

#### Response
POST 201: `{ "id", "type", "url", "altText", "status", "moderationReason", "createdAt" }`. DELETE 204 (yumuşak silme).

#### Hata Durumları
- 400: `INVALID_MEDIA_URL` ve doğrulama. 401/403. 404: `MEDIA_NOT_FOUND`.
- 409: `MEDIA_LIMIT_REACHED`; yalnız `POST` (medya ekleme): `GAME_IDENTITY_OPERATION_IN_PROGRESS` (GAME-26: oyun için açık kimlik operasyonu).
- 503: yalnız `POST`: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (oyun kilidi 2 sn içinde alınamadı; yeniden denenebilir). Yetki önce denetlenir: yetkisiz çağıran 403 alır.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Medya depolama kararı bekliyor; ayrı media servisi yoktur.

#### Test Durumu
UNIT + INTEGRATION — URL politikası tablo testleri (taklit host, userinfo, port, IP, şema, kaçış, uzunluk), tür/host eşleşmesi, sınır, silme.

### GAME — Geliştirici: güncelleme notları (GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (geliştirici alanı)

#### Endpoint
POST /api/v1/game/developer/games/{gameId}/update-notes
PUT /api/v1/game/developer/games/{gameId}/update-notes/{noteId}
DELETE /api/v1/game/developer/games/{gameId}/update-notes/{noteId}

#### Yetkilendirme
Owner (rol `GAME_DEVELOPER` + oyun yetkisi).

#### Request Body
`{ "title": "1–120", "body": "düz metin, 1–4000", "version": "yalnız PUT, zorunlu" }`

#### Response
POST 201 / PUT 200: `{ "id", "title", "body", "status", "version", "moderationReason", "createdAt", "updatedAt" }`. DELETE 204 (yumuşak silme; gizlenmiş not da kaldırılabilir). Oyun başına en fazla 100 not.

#### Hata Durumları
- 400: Doğrulama / `VERSION_REQUIRED`. 401/403. 404: `NOTE_NOT_FOUND`.
- 409: `VERSION_CONFLICT`, `CONTENT_HIDDEN`, `NOTE_LIMIT_REACHED`; yalnız `POST` (not ekleme): `GAME_IDENTITY_OPERATION_IN_PROGRESS` (GAME-26: oyun için açık kimlik operasyonu).
- 503: yalnız `POST`: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (oyun kilidi 2 sn içinde alınamadı; yeniden denenebilir). Yetki önce denetlenir: yetkisiz çağıran 403 alır.

#### Bağlantı
Frontend: API Gateway üzerinden aynı path.

#### Test Durumu
INTEGRATION.

### GAME — Moderasyon: geliştirici içeriğini gizleme/geri alma (GAME-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (moderasyon paneli)

#### Endpoint
POST /api/v1/game/moderation/games/{gameId}/developer-content/actions

#### Yetkilendirme
Admin veya Moderator (Bearer JWT; rol `ADMIN` ya da `MODERATOR`). Geliştirici bu uca erişemez.

#### Request Body
```json
{ "target": "DESCRIPTION|MEDIA|UPDATE_NOTE", "targetId": "MEDIA/UPDATE_NOTE için zorunlu, DESCRIPTION için yok", "action": "HIDE|RESTORE", "reason": "zorunlu, 8–1000" }
```

#### Response — 200
`{ "target", "targetId", "status": "VISIBLE|HIDDEN" }`. Gizlenen içerik public görünümden çıkar, sahibi düzenleyemez ama kaldırabilir ve gerekçeyi yönetim görünümünde görür. İşlem idempotenttir. Eylem `HIDE_/RESTORE_DEVELOPER_CONTENT` olarak, işlemi yapan rolle birlikte denetim kaydına yazılır. Bu politika yayın sonrası moderasyondur; yayın öncesi onay yoktur. Moderasyon bildirimi sahibine henüz gönderilmez (notification-service entegrasyonu yok).

#### Hata Durumları
- 400: Doğrulama / `INVALID_TARGET`. 401/403. 404: Oyun veya içerik yok (`CONTENT_NOT_FOUND`).

#### Bağlantı
Frontend: API Gateway üzerinden aynı path. Admin Service iş akışı bu faza dahil değildir.

#### Test Durumu
INTEGRATION — roller, hedef doğrulaması, çapraz oyun kimliği, idempotency, denetim rolü, sahibin düzenleme engeli, geri alma.

### GAME — Genişletilebilir modül okuma (GAME-11)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (oyun detayları)

#### Endpoint
GET /api/v1/game/games/{gameId}/modules/{type}

#### Yetkilendirme
Public. Yalnız aktif kanonik oyun ve görünür tanımlar.

#### Path/Query Parameters
gameId UUID; type ACHIEVEMENTS/GUIDES/EASTER_EGGS/EXPERIENCES.
page=0 (0–10000), size=20 (1–50); sıralama code ASC, id ASC.
contractVersion=1 (varsayılan, eski sözleşme) veya 2 (Community kaynak yönlendirmesi).

#### Response — 200
`{gameId,type,state,items,page,size,totalElements}`. ACHIEVEMENTS için state
AVAILABLE/EMPTY görünür tanım listesini anlatır. `items` alanları
`{id,code,title,description,visible,version,source,updatedAt,externalId,iconUrl,lockedIconUrl,hidden,globalPercent,titleTr,descriptionTr}`.
`source` değeri ADMIN veya STEAM olur. Global yüzde Steam oyuncu topluluğuna aittir.
Sağlayıcının vermediği isteğe bağlı alanlar null döner. Gizli Steam başarımlarının açıklamaları null döner. Türkçe metin sağlanmadığında arayüz İngilizceye döner.

Sözleşme v2 ayrıca `achievementSync: {state,lastSuccessfulSyncAt}` döndürür. Durumlar
AVAILABLE, EMPTY, UNSUPPORTED, PENDING, SYNCING, UNAVAILABLE ve STALE'dir. SYNCING, ilk
veri çekimi sırasında süreli iş kilidi bulunan oyunları gösterir. Oyun detayı ve v2
başarım paneli arka plan sırasına talep ekler. HTTP isteği Steam çağrısı beklemez. EMPTY doğrulanmış boş
Steam koleksiyonunu ifade eder. STALE durumunda son başarılı tanımlar sunulmaya devam eder.
`lastSuccessfulSyncAt` ilk başarılı senkronizasyona dek null olur.

GUIDES/EASTER_EGGS/EXPERIENCES için `contractVersion=2` yanıtı:
`{gameId,type,state:"EXTERNAL",items:[],page,size,totalElements:null,contentSource:{service:"COMMUNITY",listPath:"/api/v1/community/games/{gameId}/content?type=GUIDES&page=0&size=20"}}`.
Yol istenen tür ve sayfalama değerleriyle üretilir; yalnız aktif oyun için verilir.
EASTER_EGGS sekmesi, oturumlu manuel yazma için mevcut Community
`POST /api/v1/community/posts` sözleşmesini `contentType=EASTER_EGGS`, kanonik `gameId`,
başlık ve sonunda `Source: <https-url>` satırı bulunan açıklamayla kullanır. Liste,
başlığı, açıklamayı, kaynak bağlantısını ve görselleri spoiler açılana dek gizler.
Açılan karttaki bağlantı Community'deki aynı gönderiyi gösterir. Liste, oturuma
göre Community görünürlüğünü uygular.

EXTERNAL, sağlayıcının o anda erişilebilir veya içeriğin dolu olduğu iddiası değildir.
İçerik ve gerçek toplam, istemcinin kendi kullanıcı oturumu ile bu Gateway yolundan
alınır. Game servis token'ı kullanmaz, UGC saklamaz ve kullanıcıya özel sonuç cache'lemez.

`contractVersion=1` dış modülleri **DEPRECATED**: eski istemcileri korumak için
INTEGRATION_PENDING, items=[], totalElements=null yanıtı ve eski JSON şekli korunur.
Bu eski durum sağlayıcının güncel geliştirme durumunu anlatmaz. Yeni Game ekranı v2
kullanır; eski tüketiciler Frontend oyun detay istemcileridir ve v2'ye geçmelidir.

#### Hata Durumları
400 geçersiz tip/UUID/sayfalama veya contractVersion (kod: INVALID_MODULE_CONTRACT_VERSION);
404 olmayan veya aktif olmayan oyun. Community'nin 401/404/429/503 hataları Game
yanıtına çevrilmez; doğrudan yapılan ikinci okumada kendi HTTP durumlarıyla ele alınır.

#### Bağlantı
Gateway üzerinden aynı path. Game backend'inden dış servis çağrısı veya içerik aktarımı yoktur.
Game web modülü: `features/game/services/game-api.ts`, component → hook → service →
ortak apiRequest akışı. Seçilen dış modül için bir Game kaynak sorgusu ve bir
Community liste sorgusu; içerik başına çağrı yok. Detay yalnız kullanıcı seçince okunur.
TR `/tr/oyunlar`, `/tr/oyunlar/{gameId}`; EN `/en/games`, `/en/games/{gameId}`.
Kişiye özel yanıtlar `cache:no-store` ve mevcut Gateway çereziyle alınır; hata halinde
eski veya boş içerik başarı gibi gösterilmez. UGC düz metindir, HTML yorumlanmaz.

#### Test Durumu
INTEGRATION — GameModuleTest: eski JSON/sürüm uyumu, v2 üç kaynak yolu, başarımlar,
aktif oyun sınırı, geçersiz sürüm ve sayfalama. Frontend: game-api.test.ts,
game-modules.test.tsx (sınırlı çağrı, kaynak doğrulama, düz metin, hata/boş sonuç,
sayfalama ve odakta görünürlük yenileme). Gerçek Game/Community/Gateway kabul
komutu: `node ops/dev.mjs e2e game-community`; yalnız geçici PostgreSQL ve fixture JWKS
kullanır; gerçek Auth login'i ve Social/Admin olay teslimi kapsam dışıdır.
7 Kasım 2026: Game clean verify 427/427 PASS; frontend Vitest 343 PASS/1 mevcut SKIP,
lint ve izole TypeScript PASS; fixture API'li masaüstü/mobil Playwright 2/2 PASS.
İlk ortak koşudaki Community DB kesintisi 500/503 farkı, kullanıcının açık talimatıyla
Community'de dar hata eşlemesi ve gerçek PostgreSQL kesinti testiyle düzeltildi.
Son gerçek Game/Community/Gateway kabulü **17/17 PASS**; ilk doğrudan kesinti yanıtı
ve Gateway üzerinden 503 dahil. Community clean verify **501/501 PASS**, merkezi
kapsam, yeni ihlal ve Trivy kapıları PASS. Önceki Game Trivy engeli de mevcut
doğrulanmış JAR yeniden taranarak giderildi (runtime envanteri tam, HIGH/CRITICAL 0).
Gerçek Auth login'i, Social/Admin olay teslimi ve üretim dağıtımı bu fixture kabulünün dışındadır.

### GAME — ADMIN başarım tanımı yönetimi (GAME-11)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (yönetim paneli)

#### Endpoint
GET /api/v1/game/admin/games/{gameId}/achievements
PUT /api/v1/game/admin/games/{gameId}/achievements/{code}

#### Yetkilendirme
Admin — Auth sözleşmesine uygun Bearer JWT ve `ADMIN`; ortak JWT/JWKS doğrulaması için bkz. GAME Auth notu. Bu uçta canlı Auth oturumuyla işlem **NOT VERIFIED**; izole API güvenlik testleri mevcuttur.

#### Path/Query Parameters
gameId UUID; code küçük harf/rakam/tire, 1–64 karakter.
GET page=0 (0–10000), size=20 (1–50); code ASC, id ASC; gizli tanımlar dahil.

#### Request Body
PUT: `{title,description,visible,version,reason}`. title zorunlu 1–120, description
opsiyonel en çok 2000, visible zorunlu boolean, reason 8–1000 karakter. Düz metindir.
Yeni tanımda version gönderilmez; var olan tanımda mevcut version zorunlu.
Bir oyunda en çok 1000 tanım; gizlemek için visible=false kullanılır. Fiziksel silme yoktur.

#### Response — 200
GET modül sayfası; PUT yukarıdaki Achievement nesnesi. PUT aktif oyunda çalışır.
İşlem mevcut append-only admin audit'e UPDATE_GAME ve achievement ID'siyle yazılır;
başarım başlığı/açıklaması audit'e kopyalanmaz. Kaynak ADMIN'dir.

#### Hata Durumları
400 girdi; 401 anonim; 403 ADMIN dışı; 404 oyun yok/PUT için aktif değil;
409 VERSION_CONFLICT, ACHIEVEMENT_LIMIT_REACHED, CONCURRENT_MODIFICATION veya GAME_IDENTITY_OPERATION_IN_PROGRESS (GAME-26: oyun için açık kimlik operasyonu);
503 GAME_IDENTITY_COORDINATION_UNAVAILABLE (oyun kilidi 2 sn içinde alınamadı; yeniden denenebilir).

#### Bağlantı
Gateway üzerinden aynı path. Oyun satır kilidi, unique(game_id,code), version ve transaction kullanılır.

#### Test Durumu
INTEGRATION — GameModuleTest; ADMIN/USER/developer/moderator/anonim, sürüm, kota ve audit.

### GAME — Oyuncunun özel geliştirici geri bildirimleri (GAME-14)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (oyuncu geri bildirim alanı)

#### Endpoint
POST /api/v1/game/feedback
GET /api/v1/game/feedback
GET /api/v1/game/feedback/{id}

#### Yetkilendirme
Authenticated/Owner — Auth sözleşmesine uygun Bearer JWT; gerçek `PLAYER` token'ı desteklenir.
Kimlik yalnız doğrulanmış `sub` üzerinden güvenlik bağlamından alınır.
GET yalnız yazarın kendi kayıtlarıdır; başka yazara ait id 404 verir.
ADMIN/MODERATOR rolü başka yazarların kayıtlarını açmaz. Gerçek Auth üreticisiyle
oluşturma/okuma ve yazar IDOR kontrolü izole PostgreSQL üzerinde testlidir.
Ayrıca gerçek kayıt/e-posta doğrulama/login sonrasında Gateway üzerinden iki PLAYER
oturumuyla oluşturma, okuma ve çapraz kullanıcı 404 kontrolü geçici HTTP ortamında **PASS**.

#### Path/Query Parameters
id UUID. Liste: opsiyonel gameId UUID, type GENERAL/BUG_REPORT/EARLY_ACCESS,
status OPEN/IN_PROGRESS/RESOLVED; page=0 (0–10000), size=20 (1–50).
Sıralama createdAt DESC, id ASC. Arşivlenen oyunda yazar eski kaydını okumaya devam edebilir.

#### Request Body
POST: `{gameId,type,title,body}`. gameId/type zorunlu; title 1–120, body 1–4000
karakter, boş/kontrol karakteri içeren metin reddedilir. Düz metin; HTML olarak render edilmez.
userId, authorId, status, version gibi istemci alanları kabul edilmez.
Oyun aktif olmalıdır. EARLY_ACCESS yalnız earlyAccess=true için kabul edilir;
false/null erken erişim sayılmaz. Genel kayıt Review incelemesi/puanı değildir.

#### Response — 201 / 200
POST 201, tek GET 200: `{id,gameId,type,status,title,body,version,createdAt,updatedAt}`.
İlk status OPEN. Yazar kimliği/profili yanıt içinde yoktur.
Liste 200: `{items,page,size,totalElements}`. Cache-Control: private, no-store.
Yazarın içerik düzenleme, durum değiştirme, yorumlaşma veya yeniden açma ucu yoktur.

#### Hata Durumları
400 geçersiz girdi/filtre/sayfa veya GAME_NOT_EARLY_ACCESS;
401 anonim/geçersiz JWT; 403 yetkisiz işlem; 404 kayıt/aktif oyun bulunamadı;
409 GAME_IDENTITY_OPERATION_IN_PROGRESS (yalnız oluşturma; GAME-26: oyun için açık kimlik operasyonu);
429 FEEDBACK_RATE_LIMITED + Retry-After (oluşturma);
503 GAME_IDENTITY_COORDINATION_UNAVAILABLE (yalnız oluşturma; oyun kilidi 2 sn içinde alınamadı, yeniden denenebilir).

#### Bağlantı
Gateway üzerinden aynı path. Başka servis DB/API çağrısı yoktur.
Kullanıcı başına kova: ani 5, sürekli 1/dk; IP başına ani 30, sürekli 30/dk.
Mevcut sınırlı bellekli token bucket ve güvenilir proxy/IP çözümleme yeniden kullanılır.
Sınır süreç içidir; dağıtık değildir. Gateway gerçek IP bağımlılığı nedeniyle Gateway
trafiği ortak IP kotası paylaşabilir; kullanıcı kotası JWT sub ile ayrıca korunur.
Gerçek Auth, bildirim ve servisler arası koordinasyon bu fazda tamamlanmış sayılmaz.

#### Test Durumu
INTEGRATION — GameFeedbackTest, GameFeedbackTransactionTest; JWT öznesi, IDOR,
gizlilik, tür, arşiv, filtre/sıralama, validation, rollback.
UNIT — FeedbackRateLimitTest; kullanıcı/IP kotaları, sahte forwarded header ve cache.

### GAME — Yetkili geliştiricinin özel geri bildirim yönetimi (GAME-14)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend (geliştirici alanı)

#### Endpoint
GET /api/v1/game/developer/games/{gameId}/feedback
GET /api/v1/game/developer/games/{gameId}/feedback/{id}
PATCH /api/v1/game/developer/games/{gameId}/feedback/{id}/status

#### Yetkilendirme
Bearer JWT GAME_DEVELOPER rolü VE ilgili oyunda aktif game_developer_grants yetkisi.
ADMIN/MODERATOR rolü tek başına yeterli değildir. Kimlik istemciden alınmaz.

#### Path/Query Parameters
gameId/id UUID; başka oyunun feedback kimliği 404.
Liste type/status/page/size ve sıralaması oyuncu listesiyle aynıdır; gameId path'ten gelir.

#### Request Body
PATCH: `{status,version}`; ikisi zorunlu, version >= 0. Yalnız OPEN -> IN_PROGRESS
ve IN_PROGRESS -> RESOLVED geçişleri vardır. Atlama, tekrarlı durum ve yeniden açma reddedilir.

#### Response — 200
Tek kayıt/listede yukarıdaki özel FeedbackResponse/FeedbackPageResponse;
Cache-Control private, no-store. Yazar UUID/profili ve audit gerekçesi dönmez.
Durum değişikliği mevcut admin audit'e GAME_DEVELOPER, UPDATE_GAME, feedback ID,
önceki/sonraki durum ve sunucu zamanı ile yazılır. Başlık/gövde audit'e kopyalanmaz.

#### Hata Durumları
400 validation/filtre; 401 JWT yok/geçersiz; 403 rol veya aktif oyun grant'i yok;
404 aktif oyun veya bu oyuna ait kayıt yok; 409 VERSION_CONFLICT,
INVALID_FEEDBACK_TRANSITION veya CONCURRENT_MODIFICATION. ProblemDetail kullanılır.

#### Bağlantı
Gateway üzerinden aynı path. Mevcut GameAccessPolicy kullanılır. Durum yazması oyun
kilidi altında grant'i tekrar denetler; geri bildirim version ve transaction ile korunur.
Audit başarısızsa durum değişikliği de geri alınır. Yeni mesajlaşma/dosya/bildirim sistemi yoktur.

#### Test Durumu
INTEGRATION — GameFeedbackTest, GameFeedbackTransactionTest; roller/grant,
çapraz oyun IDOR, durum/sürüm, iptal yarışı, eşzamanlı yazma ve audit rollback.

### GAME — Hesap verisi silme iç ucu

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal; Gateway'e yönlendirilmez. RS256/Auth JWKS, tam `typ=svc+jwt`,
`iss=ltz-auth` (JWT_ISSUER), tek `aud=game-service`, dolu `kid/jti`,
ham `iat`, `nbf/exp`, pozitif ve en çok 60 saniye ömür, en çok 30 saniye saat toleransı.
Yalnız `SCOPE_account:erase`; tam `sub=svc:auth-service` ve
`account_id` = yol UUID'si zorunlu. Kullanıcı token'ı (ADMIN dahil) iç uçta,
servis token'ı kullanıcı namespace'inde reddedilir. Servis rollerinden yetki türetilmez.

#### Path Parameters
- accountId: UUID, zorunlu; token'ın account_id claim'iyle eşleşmeli.

#### Request Body
Yok.

#### Response — 204
Gövde yok. Hesabın geliştirici içerikleri, medya bağlantıları, güncelleme notları,
özel feedback ve kendi grant satırları silinir. Editör/moderatör REF'leri NULL;
audit/alan kilidi ve başkasının grant'ındaki ilgili aktörler nil UUID olur.
Revoke edilmiş grant'ta revoked_by nil olur; revoked_at korunur (CHECK).
İlgili nullable reason/details metinleri NULL; NOT NULL evidence sabit
`[silinen hesap: metin kaldırıldı]` olur. Hedef kişi audit'leri de kapsanır;
başka hesapların aktörleri/verileri korunur. Regex ile metin temizlenmez.
V171'in kontrollü DB fonksiyonu tek transaction'da çalışır; son REF kontrolü ve
commit tamamlanmadan 204 verilmez. Veri yok/tekrar çağrı idempotent 204 döner.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok, kullanıcı token'ı, geçersiz imza/issuer/audience/tür/süre veya eksik token claim'i.
- 403: Silme kapsamı yok, çağıran Auth değil veya account_id eksik/yoldaki hesaptan farklı.
- 503: ACCOUNT_ERASURE_PENDING — kilit/zaman aşımı gibi geçici hata veya eksik temizlik; transaction geri alınır.
- 500: Beklenmeyen sunucu hatası; silme onayı değildir.

#### Bağlantı
Frontend: Yok. Gateway route'u eklenmedi.
Diğer mikroservisler: Auth mevcut GAME_SERVICE_URL üzerinden RestClient ile doğrudan çağırır.
Auth yalnız 200/204'ü onaylar; bu uç gövdesiz 204 kullanır. Yeni ENV yok.
Karar raporu ve onaylı politika: `docs-Game Service/LTZ-HAM-GAME-04-Auth-Entegrasyonu.md` §13–§14.
Migration: V171; ayrı runtime DB rolü varsa yalnız `erase_game_account_data(uuid)`
EXECUTE yetkisi tahsis edilir, özel bağlam tablosuna DML verilmez.

#### Test Durumu
UNIT + INTEGRATION — AccountErasureTest, ServiceTokenDecoderConfigurationTest.
RealAuthIntegrationTest gerçek Auth ServiceTokenIssuer/JWKS uyumluluğunu sınar.
AccountErasureMigrationTest gerçek PostgreSQL'de silme/anonimleştirme, V40 yükseltmesi,
çapraz hesap izolasyonu, normal audit değişmezliği, DB yetkisi, rollback ve kilit tekrarını sınar.
DEV Auth görevinin CONFIRMED olması NOT VERIFIED.

### GAME — Web tüketici doğrulaması (7 Kasım 2026)

Yeni backend endpoint veya sözleşme değişikliği yoktur. Yukarıdaki Game yönetim,
geliştirici, moderasyon, başarım, feedback, katalog ve fiyat uçları `features/game`
üzerinden tüketilir. TR/EN yönetim rotası `/games/manage` iç yoludur; TR adresi
`/tr/oyunlar/yonetim`, EN adresi `/en/games/manage`. Rol görünürlüğü `/api/v1/auth/me`
ile alınır; sunucu izinleri her istekte ayrıca uygular. Çerezli yazmalardan önce
mevcut `/api/v1/auth/csrf` kullanılır. Diğer servis kodu/API kaydı değiştirilmedi.

`ops/dev.mjs e2e game-auth`: gerçek Auth kayıt/doğrulama/login → Gateway → Game **8/8 PASS**;
kişisel feedback izolasyonu, CSRF ve PLAYER rol sınırı dahil. İki geçici DB ve
Mailpit temizlenir. HTTP CookieJar kabulüdür; tarayıcı HTTPS deploy kabulü değildir.
Birim/tarayıcı fixture testleri gerçek ITAD, gerçek Admin/Notification olay akışı
veya kimlik mutasyonu protokolünün yerine geçmez.
Web birim testleri 395 PASS / 1 mevcut SKIP; Game Chromium 5/5 PASS, lint/typecheck
PASS. Game merkezi kontrolü 427 test ve kapsam/kalite/Trivy kapılarıyla
BACKEND TEST CHECK PASSED verdi.

**Review bağlantısı (12 Kasım 2026):** Backend endpoint veya sözleşme değişikliği yoktur. Oyun detay sayfasına (`features/game/components/game-detail.tsx`) Review sayfasına giden "İncelemeleri gör" / "See reviews" bağlantısı eklendi (`Game.reviewsLink`). Hedef: `/reviews/games/[gameId]` (TR `/incelemeler/oyun/[gameId]`), Review PR #110 ile main'de. Review sayfaları oturum ister; oturumsuz kullanıcı girişe yönlenir ve dönüşte hedefe gelir. Review sayfaları `noindex`'tir; Game metadata'sına inceleme/puan içeriği taşınmaz. Detay yüklenemezse bağlantı gösterilmez. Game detayında LTZ puanı gösterilmediği için istatistik sayfasına (`/reviews/games/[gameId]/statistics`) bağlantı yoktur.

### LIBRARY — Profil koleksiyonunu listeleme (LIB-10, LIB-11)

Durum: IMPLEMENTED (Library tarafı, User HTTP adaptörü ile); gerçek User ile uçtan uca NOT VERIFIED. User `ltz.user.social.projection-enabled=false` iken sahibi olmayan izleyiciye `allowed=false` döndürdüğü için başkasının koleksiyonu 403 olur; bayrak açılana kadar bu bilinçlidir.
Sorumlu: Hamza
Tüketici servisler: Frontend / User profil akışı

#### Endpoint
GET /api/v1/library/users/{userId}/entries

#### Yetkilendirme
Authenticated; kanonik kullanıcı rolü ve mevcut at+jwt doğrulaması.
Görüntüleyen yalnız JWT sub'dır; viewerId/userId query veya kimlik başlığı yetki vermez.
Owner kendi verisine erişir. Başka owner için LibraryVisibilityPort açık ALLOW vermelidir.
Üretim adaptörü (`UserServiceLibraryVisibility`) her okumada User'a `POST /internal/v1/privacy/decisions`
(`field=LIBRARY`, `viewerId` = doğrulanmış JWT sub, tek `ownerId`; token `aud=user-service`, `scope=privacy:read`)
sorar ve yalnız `allowed` alanını okur: true → ALLOW, false → DENY (403). Adres/servis sırrı yoksa, token alınamazsa,
HTTP hatası/yönlendirme/zaman aşımı, bozuk yanıt, eksik/yinelenen/yabancı sahip → UNAVAILABLE (503); retry ve cache yoktur.
ADMIN rolü gizlilik denetimini atlamaz. Anonim profil koleksiyonu erişimi sunulmaz.
User, kullanıcı isteğinde o kullanıcının kendi at+jwt'sini bu uca iletir (Auth karar K1); token
saklanmaz ve arka planda kullanılmaz (User'ın sorumluluğu). Ayrı delegasyon token'ı yoktur.

#### Path/Query Parameters
userId: hedef UUID. page: >=0, varsayılan 0; size: 1..50, varsayılan 20.
Sıra addedAt DESC, id DESC; bu uçta filtre/ad sırası parametresi yoktur.

#### Request Body
Yok.

#### Response — 200
LibraryCollectionPageResponse: items[].entry, items[].game, page, size, totalElements,
metadataPartial. Mevcut kişisel liste ile aynı DTO; Cache-Control: no-store.
Görünürlük denetimi DB sayımı/listeleme ve Game çağrısından önce yapılır.

#### Hata Durumları
400: geçersiz UUID/page/size. 401: kimlik yok/geçersiz. 403: rol yok veya görünür değil.
503: karar alınamıyor, null karar veya adaptör hatası. ProblemDetail; veri/sayaç dönmez.
Olmayan/gizli kullanıcı için özel varlık sorgusu veya ayırt edici ret açıklaması üretilmez.

#### Bağlantı
Gateway üzerinden. Görünürlük User'ın sorumluluğundadır; Library kararı `USER_SERVICE_URL` (`ltz.library.user.base-url`)
üzerinden User'dan alır. Docker'da servis sırrı (`AUTH_LIBRARY_SERVICE_CLIENT_SECRET`) compose ile library-service konteynerine geçirilir;
boşsa token alınamaz ve karar UNAVAILABLE olur.
Karar cache'lenmez. ALLOW sonrası mevcut Library liste/Game batch akışı kullanılır.

#### Test Durumu
UNIT + INTEGRATION — LibraryApiTest.PrivacyTests, LibraryAccessServiceTest ve UserServiceLibraryVisibilityTest (9).
İzinli/ret/ulaşılamama/null/adaptör hatası, owner, ADMIN, kimlik sahteciliği ve sayaç sızıntısı; adaptör sahte HTTP
(MockRestServiceServer) ile sınandı: istek gövdesi, Bearer, allowed eşlemesi, 4xx/5xx/3xx/zaman aşımı, bozuk ve yabancı yanıt.
Gerçek User ile uçtan uca NOT VERIFIED (Kerem'in dalı main'e alınınca denenecek).

### LIBRARY — Profil koleksiyon sayacı (LIB-10, LIB-11)

Durum: IMPLEMENTED (Library tarafı, User HTTP adaptörü ile); gerçek User ile uçtan uca NOT VERIFIED.
Sorumlu: Hamza
Tüketici servisler: Frontend / User profil akışı

#### Endpoint
GET /api/v1/library/users/{userId}/entries/statistics

#### Yetkilendirme
Profil koleksiyon listesiyle aynı at+jwt/rol/owner ve açık görünürlük izni denetimi.
Sayaçlar gizli koleksiyonu açığa çıkaramaz; User `allowed=false` derse 403, karar alınamazsa 503, veri/sayaç dönmez.

#### Path/Query Parameters
userId: UUID. Query parametresi yok.

#### Request Body
Yok.

#### Response — 200
LibraryStatisticsResponse: totalGames, favoriteGames, completedGames. Cache-Control: no-store.

#### Hata Durumları
400: UUID. 401: kimlik. 403: rol/ret. 503: görünürlük kararı alınamıyor. ProblemDetail.

#### Bağlantı
Gateway; izin sonrası yalnız Library aggregate. Game çağrısı yok. Liste ve sayaç ayrı
HTTP istekleridir; ikisi arasında ortak snapshot veya dağıtık gizlilik kilidi vaat edilmez.

#### Test Durumu
INTEGRATION — PrivacyTests: owner sayacı, izinli hedef izolasyonu, ret/ulaşılamama,
doğrulanmış viewer kullanımı; UserServiceLibraryVisibilityTest. Gerçek User entegrasyonu NOT VERIFIED.

### LIBRARY — Profil özeti olayı LibrarySummaryChanged (LIB-10, giden olay)

Durum: IMPLEMENTED (Library tarafı). DEV'de (2026-11-09) sentetik bir kullanıcı işaretiyle Auth token'ı + User `POST /internal/events`
teslimi doğrulandı (2xx, işaret silindi); gerçek hesaplı profil `summary.library` doğrulaması NOT VERIFIED.
Sorumlu: Hamza
Tüketici servisler: user-service (profil özeti `summary.library`)

#### Endpoint
Yeni Library ucu yoktur. Library, User'ın `POST /internal/events` ucuna `LibrarySummaryChanged` olayı gönderir.

#### Yetkilendirme
Auth'tan `aud=user-service`, `scope=events:ingest` servis token'ı (`sub=svc:library-service`, 60 sn). Token günlüğe yazılmaz.

#### Request Body
```json
{ "eventId": "UUID (her teslimde yeni)", "eventType": "LibrarySummaryChanged", "eventVersion": 1,
  "occurredAt": "ISO-8601 UTC (gönderim anı, mikrosaniye)", "producer": "library-service", "aggregateId": "<userId>",
  "payload": { "userId": "<userId = aggregateId>", "collectionCount": 0, "completedCount": 0, "favoriteCount": 0 } }
```
Sayılar **mutlak**dır ve gönderim anında okunur. Kullanıcı başına tek bekleyen işaret vardır (`library_summary_outbox`,
V43): koleksiyon her değiştiğinde (ekle/sil/favori/bitirildi) veriyle aynı transaction'da işaretlenir; relay (varsayılan
5 sn'de bir, 50'şerli) sayıları okur, gönderir ve yalnız gönderilen sürümü siler. Gönderim sürerken yeni değişiklik olursa
işaret kalır ve hemen yeniden gönderilir. Hata: 5 sn × 2^n, en çok 300 sn geri çekilme; sınırsız yeniden deneme.
V43 var olan koleksiyon sahiplerini bir kez işaretler (başlangıç aktarımı). Hesap silinince bekleyen işaret de silinir ve
o hesap için olay gönderilmez. Adres veya servis sırrı yoksa relay hiçbir şey denemez ve deneme hakkı yanmaz.

#### Response — 200
Bu olay için Library'nin yanıtı yoktur; User `outcome` (`PROCESSED`/`DUPLICATE`) döner, 2xx dışı teslim sayılmaz.

#### Hata Durumları
User tarafı 400/401/403/429/5xx, yönlendirme ve zaman aşımı: teslim edilmedi sayılır, geri çekilmeyle yeniden denenir.

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
user-service (profil `summary.library`). Sözleşme User tarafında `docs/api.md` → USER → "Servisler arası olay girişi".

#### Test Durumu
UNIT + INTEGRATION — UserServiceSummaryPublisherTest (6) ve LibrarySummaryOutboxTest (13, gerçek PostgreSQL):
işaretleme/coalescing, mutlak sayılar, sıfır sayı, geri çekilme, teslim sırasında değişiklik, kira, hesap silme, V43 aktarımı.
DEV'de sentetik işaretle gerçek Auth + User teslimi 2xx (2026-11-09); gerçek hesaplı profil özeti NOT VERIFIED.

### LIBRARY — User servisinin profil okuması (LIB-10, LIB-11)

Durum: DEPRECATED (karar K1, 2026-10-30). Kod yerinde ve kapalıdır; kullanılmaz, kaldırılması ayrı bir temizlik işidir.
Sorumlu: Hamza
Tüketici servisler: yok. User, kullanıcının kendi at+jwt'siyle yukarıdaki public profil uçlarını çağırır.

Auth (Kerem) görüntüleyeni taşıyan delegasyon veya library:profile:read kapsamlı token üretmez
(docs-auth/verilen-cevaplar/library-service/talep-01-servisler-arasi-yetki-iptal-ve-d4.md K1).
Bu iç uçlara gerçek token verilemediği için fail-closed kalır; yeni tüketici eklenmez.

#### Endpoint
GET /internal/v1/library/users/{userId}/entries
GET /internal/v1/library/users/{userId}/entries/statistics

#### Yetkilendirme
Internal; RS256/JWKS svc+jwt, issuer, tek aud=library-service, kid/jti/iat/nbf/exp ve
en fazla 60 saniye ömür; mevcut 30 saniye saat toleransı. Scope library:profile:read,
sub tam svc:user-service, imzalı target_user_id yoldaki kanonik UUID ile aynı olmalıdır.
viewer_id imzalı kanonik UUID claim'i zorunludur; query/header görüntüleyen seçemez.
Viewer=owner ise kişisel erişim; aksi halde PROFILE amacıyla açık görünürlük izni gerekir.
Mevcut Auth bu scope/delegasyon claim'lerini üretmez. D4 account:erase yetkisi kabul edilmez.

#### Path/Query Parameters
userId: UUID. Liste: page>=0 varsayılan 0, size=1..50 varsayılan 20.
İstatistik: query yok.

#### Request Body
Yok.

#### Response — 200
Liste: LibraryCollectionPageResponse; sayaç: LibraryStatisticsResponse.
Cache-Control: no-store. Public profil uçlarıyla aynı veri ve gizlilik sınırı.

#### Hata Durumları
400: parametreler. 401: token yok/geçersiz, yanlış typ/aud/issuer/zaman.
403: scope/sub/target/viewer geçersiz veya görünürlük reddi. 503: karar alınamıyor.
ProblemDetail. Token hatasında veri/görünürlük portu çağrılmaz.

#### Bağlantı
Yalnız servis iç ağı; Gateway iç yolları yönlendirmez. User tüketici adaptörü ve Auth
istemci/hedef/kapsam/delegasyon desteği uygulanmadı. Gerekenler ayrı bağımlılık raporunda.

#### Test Durumu
INTEGRATION — gerçek RSA/JWKS ve PostgreSQL; yerelde üretilmiş test token'larıyla
sub/scope/target/viewer pozitif-negatif sınanır. Gerçek token edinme ve User E2E PENDING.

### LIBRARY — Recommendation girdileri (LIB-14)

Durum: IMPLEMENTED (Library kabul sınırı, Auth signals:read sözleşmesi ve User `RECOMMENDATION` rıza kararı); gerçek User ve Recommendation ile uçtan uca NOT VERIFIED. Recommendation Service henüz bir istemci içermiyor.
Sorumlu: Hamza
Tüketici servisler: recommendation-service

#### Endpoint
GET /internal/v1/library/users/{userId}/recommendation-signals

#### Yetkilendirme
Internal; Auth'un yayımlanmış hesaba bağlı servis token'ı (talep-01 K2): RS256/JWKS, typ=svc+jwt,
iss=ltz-auth, tek aud=library-service, kid/jti/iat/nbf/exp, en fazla 60 sn ömür, 30 sn saat toleransı.
sub tam svc:recommendation-service; scope signals:read; account_id yoldaki {userId} ile kanonik
UUID olarak aynı olmalıdır (eşleşmezse veya yoksa 403). Eski library:recommendation:read ve
target_user_id artık kabul edilmez. Kullanıcı at+jwt'si, D4 account:erase token'ı ve başka
servislerin token'ları kabul edilmez. Ardından RECOMMENDATION amacıyla User'dan ayrı açık izin
gerekir: Auth hesabın ACTIVE olduğunu denetler, kullanıcı iznini kanıtlamaz. Owner eşitliği bu amacı
atlatmaz; PUBLIC profil tercihi kendi başına öneri kullanım izni sayılmaz. Üretim görünürlük
adaptörü User'a `POST /internal/v1/privacy/decisions` ile `field=RECOMMENDATION`, `viewerId = ownerId` sorar;
User `allowed=true` ancak sahip, profil görünür ve açık rıza verilmişse döner (sahiplik kısayolu yok). Rıza yoksa 403,
karar alınamazsa 503; Library yalnız `allowed` alanını okur.

#### Path/Query Parameters
userId UUID. page>=0 varsayılan 0; size=1..50 varsayılan 20.
addedAt DESC, id DESC. Yalnız favorite OR completed olan satırlar; toplam aynı filtrededir.

#### Request Body
Yok.

#### Response — 200
```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0 }
```
items[] yalnız gameId, favorite, completed içerir. Yerel kayıt UUID'si, kullanıcı kimliği,
tarih/version veya Game metadata'sı yoktur. Liste/toplam REPEATABLE_READ; no-store.

#### Hata Durumları
400: UUID/page/size. 401: kimlik/token sözleşmesi. 403: kapsam/caller/hedef/izin reddi.
503: izin kararı alınamıyor. ProblemDetail; özel kayıt ve sayaç dönmez.

#### Bağlantı
Doğrudan Library iç ağı; Game/diğer DB çağrısı yoktur. Auth tarafı hazırdır (PR #36, origin/main):
Recommendation, POST /internal/v1/service-tokens ile clientId=recommendation-service, audience=library-service,
accountId=<hesap UUID> göndererek token alır. Recommendation istemcisi henüz yoktur; kullanılabilir üretim entegrasyonu olarak değerlendirilmez.
Recommendation 403'ü "kullanıcı izni yok, atla", 503'ü "geçici hata, sonra dene" diye ele almalıdır.

#### Test Durumu
INTEGRATION — LibraryApiTest.PrivacyTests: 3 sinyal/2 sayfa, her iki bayrak, işaretsiz kayıt ve başka
owner dışlama, alan azaltma, yüksek offset, parametre sınırları, ret/ulaşılamama/izin iptali; signals:read
sınırları (yanlış sub/scope/account_id, eksik veya kanonik olmayan account_id, süresi dolmuş, yanlış aud/typ,
eski taslak kapsamı, D4 ve sinyal token'ının çapraz kullanılamaması). AuthIssuedServiceTokenIntegrationTest:
Auth'un gerçek ServiceClientTokenIssuer çıktısı Library'nin gerçek HTTP/PostgreSQL katmanına karşı
(User kararı SAHTE); UserServiceLibraryVisibilityTest (RECOMMENDATION alanı, rıza yok → DENY, farklı viewer → DENY).
Gerçek Recommendation ve gerçek User izin kararı E2E'si NOT VERIFIED.

### LIBRARY — Kütüphane listeleme (LIB-05, LIB-06, LIB-07, LIB-08, LIB-16, LIB-17)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/library/entries

#### Yetkilendirme
Authenticated + Owner. Mevcut RS256/JWKS kullanıcı token'ı ve kanonik rol sözleşmesi;
yalnız JWT sub sahibinin koleksiyon satırları. userId query/header sahip seçemez.

#### Path/Query Parameters
- page: integer, minimum 0, varsayılan 0.
- size: integer, 1–50, varsayılan 20.
- favorite: isteğe bağlı boolean. Yoksa bu bayrak filtrelenmez; true işaretlileri, false işaretsizleri seçer.
- completed: isteğe bağlı boolean; aynı davranış.
İki filtre birlikte AND uygulanır; false değerleri filtre yokmuş gibi değerlendirilmez.
- sort: ADDED_AT (varsayılan) veya TITLE.
- direction: ASC veya DESC (varsayılan).
ADDED_AT sıralamasında id aynı yönde ikincil anahtardır. TITLE, filtrelenmiş bütün
küme batch ile zenginleştirildikten sonra, sayfalama öncesinde sıralanır; yalnız sayfa sıralanmaz.
Adlar Unicode NFKC + Locale.ROOT küçük harf anahtarıyla karşılaştırılır; eşit adlarda id ASC.
Eksik adlar her iki yönde en sondadır, kendi aralarında id ASC. Ad sıralamasında herhangi
bir özet eksikse metadataPartial tüm filtrelenmiş küme üzerinden true olur.
LIB-17: Son bilinen snapshot adı varsa TITLE sırasına bu ad katılır; metadataSource
LAST_KNOWN olarak işaretlenir. Hiç bilinen adı olmayanlar en sonda kalır.
Sonuç dışı sayfa boş items ve doğru totalElements ile 200 döner; metadata HTTP çağrısı
yapılmaz, metadataPartial=false olur. page hesabı long olduğundan integer çarpım taşması yoktur.
Liste/toplam aynı yerel snapshot'tandır; ayrı HTTP sayfa istekleri arasında veri değişirse
sonuç kümesi de değişebilir. Faz 2 favori/bitirildi listelerinin düz DTO sözleşmesi korunur.

#### Request Body
Yok.

#### Response — 200
```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0, "metadataPartial": false }
```
items[].entry mevcut LibraryEntryResponse'tur; koleksiyon/favori/bitirildi korunur.
items[].game: gameId, title, coverUrl, origin, metadataCompleteness, gameType, status,
metadataSource, metadataRefreshedAt.
status: AVAILABLE, UNAVAILABLE veya TEMPORARILY_UNAVAILABLE. Eksik ad/görsel null;
arşivlenmiş/MERGED/olmayan oyun ayırt edilmez. Koleksiyon kaydı silinmez.
metadataSource: LIVE (bu istekte doğrulanan kart), LAST_KNOWN (son bilinen public
snapshot) veya NONE (snapshot da yok). metadataRefreshedAt, LIVE için bu batch'in
başarılı gözlem zamanı; LAST_KNOWN için snapshot'ın özgün zamanı; NONE için null'dır.
Zaman Game sağlayıcısının güncelleme zamanı değildir. LAST_KNOWN metadata güncel katalog
durumu veya tekrar ekleme izni sayılmaz; status güncel batch sonucunu anlatır.
Game erişilebilir olsa da title eksikse mevcut snapshot kullanılır; status AVAILABLE,
metadataSource LAST_KNOWN ve metadataPartial true döner. Snapshot da yoksa alanlar null'dır.
metadataPartial, bilinmeyen ad, kullanılamayan özet veya LAST_KNOWN kullanımı varsa true'dur;
TITLE için tüm filtrelenmiş küme, ADDED_AT için dönen sayfa değerlendirilir.

#### Hata Durumları
- 400: Geçersiz page/size, sınır aşımı, boolean filtre, sort veya direction.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Kanonik kullanıcı rolü yok.
- 500: Beklenmeyen yerel hata; ProblemDetail.
Game hatası listeyi düşürmez: 200 ve açık metadataPartial/status fallback'i kullanılır.

#### Bağlantı
Frontend Gateway üzerinden. Library DB liste/toplam snapshot'ı kapandıktan sonra
mevcut Game public batch API'si çağrılır. ADDED_AT sıralamasında yalnız dönen sayfa
zenginleştirilir: en fazla 50 oyun için tek batch. TITLE sıralamasında filtrelenmiş K
kaydın tamamı gerekir: her istekte en fazla 50 farklı kimlik, en fazla ceil(K/50) batch.
İstekler sıralıdır; ilk geçici hatadan sonra kalan batch'ler çağrılmaz, önceki başarılı
özetler korunur. N+1 yoktur. TITLE bellek maliyeti O(K), sıralama maliyeti O(K log K)'dır.
Yerel snapshot ile ayrı Game batch yanıtları arasında dağıtık snapshot garantisi yoktur.
Boş/256 karakterden uzun ad, geçersiz/HTTPS olmayan/2048 karakterden uzun görsel URL'si
ve tanınmayan opsiyonel enum alanları null döner; sahte metadata üretilmez.
429/timeout/bozuk yanıt otomatik yeniden denenmez; kişisel token dış servise aktarılmaz.
V42__create_game_snapshots.sql yalnız library_db'ye public metadata tablosunu ekler;
V41 değişmez. Kişisel satırlara veya başka servis DB'sine FK yoktur. Game HTTP çağrısı
yerel transaction dışında kalır; snapshot okuma/yazma ayrı, kısa yerel transaction'lardır.
Başarılı ve geçerli title içeren kartlar snapshot'ı yeniler; eksik title, unavailable,
429/timeout/bozuk yanıt son bilinen kaydı ezmez. Daha eski/eşit gözlem snapshot'ı geri alamaz.
Snapshot aktif Game doğrulamasını atlatmaz; yeni ekleme/favori/bitirildi PUT hâlâ Game'i
doğrular. DELETE/işaret geri alma dış katalog gerektirmez. Koleksiyon satırı id/bayrak/
tarih/version alanları okumadan etkilenmez. Snapshot kullanıcıdan bağımsız public veridir;
hesap/koleksiyon silinince başka kullanıcıların da yararlanabileceği snapshot silinmez.
Katalog event tüketimi veya otomatik MERGED kimlik yönlendirmesi eklenmedi; mevcut batch
sözleşmesi yeni kanonik kimliği/ayrıntılı kullanılamama nedenini sağlamaz.

#### Test Durumu
UNIT + INTEGRATION — LibraryApiTest.CollectionTests, GameServiceClientTest,
LibraryGameSummariesTest: owner izolasyonu, boolean AND/false filtreleri, global ad sırası,
kararlı sayfalama, eşzamanlı liste/toplam snapshot'ı, 50/121 oyun batch sınırları,
bozuk/eksik/çelişkili yanıtlar, timeout/429 fallback ve kayıtların korunması.
Faz 3 clean verify: 78 test PASS, LINE %98,84; Checkstyle/PMD 0 ihlal.
ltz-dev Library/Gateway anonim ve geçersiz kimlik HTTP kontrolleri PASS.
Pozitif canlı kullanıcı E2E NOT VERIFIED; başka serviste test verisi oluşturulmadı.
LIB-17 — CatalogResilienceTests gerçek PostgreSQL ve GameServiceClient ile, simüle Game
HTTP yanıtlarında available→unavailable→timeout→eksik title→yeniden available geçişini;
snapshot yokluğunu, bozuk batch'i, güvenli mutasyonları, fallback global sırasını,
eşzamanlı yenilemeyi ve V41→V42 veri korumalı yükseltmesini sınar. Gerçek Game arşivleme
E2E'si değildir. LibraryGameSummariesTest sonraki atlanan batch'lerin snapshot fallback'ini sınar.
Faz 5 clean verify: 100 PASS, LINE %99,09; Checkstyle/PMD 0 ihlal. ltz-dev V42
uygulaması ve 34 HTTP sağlık/güvenlik/public Game batch kontrolü PASS; pozitif canlı
snapshot/arşivleme akışı NOT VERIFIED.

### LIBRARY — Kütüphane istatistikleri (LIB-09)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/library/entries/statistics

#### Yetkilendirme
Authenticated + Owner. Aynı kullanıcı JWT/kanonik rol sözleşmesi; yalnız JWT sub.
userId query/header başka kullanıcı seçemez. Profil/Recommendation erişimi bu uca eklenmez.

#### Path/Query Parameters
Yok. Liste filtreleri istatistiğe uygulanmaz; bütün kişisel koleksiyon sayılır.

#### Request Body
Yok.

#### Response — 200
```json
{ "totalGames": 0, "favoriteGames": 0, "completedGames": 0 }
```
Tek SQL aggregate aynı snapshot'ta hesaplar. Aynı oyun iki bayrağı da true ise toplamda
bir kez, favori ve bitirildi sayılarında ayrı ayrı bir kez sayılır. İdempotent tekrar
sayıları artırmaz; iki bayrak false olsa da koleksiyon toplamına dahildir.

#### Hata Durumları
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Kanonik kullanıcı rolü yok.
- 500: Beklenmeyen yerel hata; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden; yalnız library_db aggregate sorgusu. Game HTTP çağrısı yoktur.

#### Test Durumu
INTEGRATION — boş koleksiyon, çakışan bayraklar, idempotent tekrar, geri alma/silme,
başka kullanıcı izolasyonu ve 401/403; LibraryApiTest.

### LIBRARY — Koleksiyona oyun ekleme (LIB-01, LIB-12, LIB-13)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/library/entries

#### Yetkilendirme
RS256/Auth JWKS ile `typ=at+jwt`, issuer, audience, zamanlar ve UUID `sub` doğrulanır.
Kanonik rollerden biri gerekir: PLAYER, CONTENT_CREATOR, GAME_DEVELOPER, MODERATOR, ADMIN.
Kullanıcı yalnız doğrulanmış `sub` üzerinden belirlenir; `userId` gövde alanı reddedilir.
Servis yalnız Bearer kabul eder; cookie→Bearer ve cookie CSRF/Origin kontrolü Gateway'dedir.

#### Path/Query Parameters
Yok. Query veya kimlik başlıkları kullanıcı kimliğini belirlemez.

#### Request Body
```json
{ "gameId": "00000000-0000-4000-8000-000000000001" }
```
Zorunlu UUID; bilinmeyen gövde alanları reddedilir.

#### Response — 200
İlk ekleme ve tekrar aynı HTTP durumunu kullanır. `id`, `gameId`, `inCollection`,
`favorite`, `completed`, `addedAt`, `updatedAt`, `version` döner.
Yeni kayıt: `inCollection=true`, `favorite=false`, `completed=false`, `version=0`.
Tekrar ekleme mevcut kimliği, tarihleri ve bayrakları korur; oyun sahipliği kanıtı değildir.
DB `uq_library_entries_user_game` gerçek tekillik garantisidir; atomik PostgreSQL upsert kullanılır.

#### Hata Durumları
- 400: Geçersiz/eksik UUID, bozuk JSON veya bilinmeyen alan.
- 401: Kimlik yok veya token geçersiz (servis token'ı dahil).
- 403: Geçerli token'da izin verilen rol yok.
- 404: Game batch sözleşmesinde oyun `unavailable` (olmayan/arşivlenmiş/birleştirilmiş).
- 503: Game Service timeout/kesinti/429/hatalı veya tutarsız yanıt; kayıt oluşturulmaz.
- 500: Beklenmeyen sunucu hatası. Tüm hatalar ProblemDetail biçimindedir.

#### Bağlantı
Frontend Gateway üzerinden aynı path'i çağırır. Library, transaction dışında mevcut
`GAME_SERVICE_URL` üzerinden public `POST /api/v1/game/games/batch` sözleşmesini
tek `gameId` ile tüketir; token aktarımı ve otomatik retry yoktur.
Migration: `V41__create_library_entries.sql`; yalnız library_db. Yeni ENV yoktur.

#### Test Durumu
UNIT + INTEGRATION — LibraryApiTest: gerçek PostgreSQL/Flyway/JPA, RSA/JWKS,
16 eşzamanlı ekleme ve doğrudan SQL tekillik testi. GameServiceClientTest:
MockRestServiceServer ile sözleşme, kesinti, timeout, 429 ve tutarsız yanıtlar.
Gerçek Auth issuer/Gateway filtre sözleşmesi sınandı. 30 Ekim 2026 son kontrolünde
iki sentetik hesabın gerçek kayıt/doğrulama/login oturumu ile Auth→Gateway→Library→Game→DB
E2E akışı 62/62 PASS: ekleme/tekrar, iki kullanıcı izolasyonu, otomatik bayraklar,
atomik silme, geçersiz oyun/JWT/CSRF ve gerçek Game kesintisinde 503/no-write.
Kanıt: `docs-library/LTZ-HAM-LIB-01-E2E-Sonuc.md`; tekrar: `node ops/dev.mjs e2e library`.
Kullanıcı JWT doğrulayıcısı ayrıca UserTokenDecoderConfigurationTest ile gerçek RS256/JWKS üzerinde
(bozuk imza, alg=none, HS256 karışıklığı, bilinmeyen/eksik kid, anahtar rotasyonu örtüşmesi, süre, issuer/audience, rol)
sınanır. Auth→Library kullanıcı JWT entegrasyonunun canlı negatif/sahiplik doğrulaması:
`docs-library/LTZ-HAM-LIB-06-Auth-Entegrasyonu-Sonuc.md`.
Maven clean verify 45 test PASS, LINE %98,13. Pre-push/SonarQube kullanıcı tarafından manuel yapılır.
Yeni imaj ltz-dev üzerinde çalıştırıldı; Library/Gateway gerçek HTTP health ve
anonim/geçersiz Bearer/sahte kimlik/CSRF kontrolleri 15/15 başarılı. Library
konteynerinden Auth JWKS erişimi HTTP 200. Game public batch gerçek HTTP 200.

### LIBRARY — Koleksiyondan oyun kaldırma (LIB-02)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/library/entries/{gameId}

#### Yetkilendirme
Koleksiyona ekleme ile aynı kullanıcı JWT/rol sözleşmesi. Silme SQL'i hem doğrulanmış
`sub=user_id` hem `game_id` ile sınırlıdır; başka kullanıcı adına silme yolu yoktur.

#### Path/Query Parameters
- gameId: zorunlu UUID. Query kimlik kaynağı değildir.

#### Request Body
Yok.

#### Response — 204
Gövde yok. Kayıt yoksa veya tekrar silinirse de 204. Koleksiyon/favori/bitirildi tek
satırda tutulur ve tek transaction'da fiziksel silinir. Başkasındaki aynı oyun korunur.
Game Service çağrısı gerekmez; katalog kesintisi veya arşivleme kaldırmayı engellemez.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz JWT.
- 403: Gerekli kullanıcı rolü yok.
- 500: Beklenmeyen sunucu hatası; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden aynı path; yalnız library_db transaction'ı.

#### Test Durumu
INTEGRATION — LibraryApiTest: gerçek PostgreSQL üzerinde iki kullanıcı izolasyonu,
iki bayrakla birlikte silme, tekrar, anonim erişim ve geçersiz UUID.

### LIBRARY — Tek oyunun kendi durumu (oyun sayfası favori yıldızı)

Durum: IMPLEMENTED (17 Aralık 2026)
Sorumlu: Hamza
Tüketici servisler: Frontend (oyun detay sayfasındaki favori yıldızı)

#### Endpoint
GET /api/v1/library/entries/{gameId}/state

#### Yetkilendirme
Korumalı; kullanıcı JWT'si ve izinli kullanıcı rolü. Kullanıcı yalnız `sub`'dan alınır; başkasının durumu okunamaz (IDOR yok).

#### Path/Query Parameters
- gameId: zorunlu kanonik UUID. Query/body yoktur.

#### Response — 200
`{gameId, inCollection, favorite, completed}`. Kullanıcının bu oyun için kaydı yoksa 404 değil, hepsi `false` olan durum döner ("kayıt yok" ≠ hata). Yanıt `Cache-Control: no-store, private`. Game Service çağrılmaz.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: İzin verilen kullanıcı rolü yok.
- 500: Beklenmeyen hata. Yanıtlar ProblemDetail.

#### Bağlantı
`LibraryController → LibraryService.state → LibraryEntryReader → LibraryEntryRepository.find` (yalnız `library_db`). Frontend yıldıza basınca mevcut `PUT/DELETE /entries/{gameId}/favorite` uçlarını kullanır; oyuna sahip olmak gerekmez, favori işareti kaydı otomatik oluşturur (LIB-15).

#### Test Durumu
INTEGRATION — `LibraryApiTest.gameStateReportsOnlyOwnFlagsWithoutCatalogCallAndRequiresUserJwt` (kayıt yok → hepsi false, yalnız kendi bayrakları, katalog çağrısı yok, JWT zorunlu); gerçek PostgreSQL.

### LIBRARY — Favori işaretiyle otomatik koleksiyon kaydı (LIB-03, LIB-15)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/library/entries/{gameId}/favorite

#### Yetkilendirme
Koleksiyona ekleme ile aynı JWT/rol/sahiplik sözleşmesi; kullanıcı yalnız `sub`'dan.

#### Path/Query Parameters
- gameId: zorunlu UUID. Query parametresi kullanılmaz.

#### Request Body
Yok. Bu uç yalnız işareti açar; `false` kabul eden bir durum güncelleme API'si değildir.

#### Response — 200
Koleksiyona ekleme ile aynı LibraryEntryResponse. Eksik kayıt oluşturulurken
`inCollection=true`, `favorite=true`, `completed=false`. Var olan kaydın completed
alanı korunur. Tekrar aynı id/tarih/version değerlerini korur. Gerçek değişiklikte
updatedAt ve version ilerler. Benzersiz upsert, ekleme/bitirildi yarışında işaret kaybetmez.
Favoriden çıkarma ve favori listesi aşağıdaki LIB-03 uçlarıyla sunulur.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: İzin verilen kullanıcı rolü yok.
- 404: Game Service oyunu kullanılabilir olarak doğrulamadı.
- 503: Oyun doğrulaması kesinti/timeout/429/tutarsız yanıt nedeniyle tamamlanamadı.
- 500: Beklenmeyen hata. Yanıtlar ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden. Game batch doğrulaması transaction dışında; yalnız
library_db upsert'i atomiktir. HTTP çağrısı dağıtık transaction değildir.
Silme ile eşzamanlı işaretlemede DB işlem sırası geçerlidir: silmeden sonraki
başarılı işaretleme yeniden kayıt oluşturabilir; silmeden önceki işaretler silinir.

#### Test Durumu
INTEGRATION — hedef bayrak, tekrar, 24 karma eşzamanlı istek, geçersiz oyun,
katalog kesintisi, 401/403; gerçek PostgreSQL/JWT. Game adaptörü ayrıca mock HTTP ile sınandı.

### LIBRARY — Favoriden çıkarma (LIB-03)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/library/entries/{gameId}/favorite

#### Yetkilendirme
Authenticated + Owner. Mevcut kullanıcı JWT/rol sözleşmesi geçerlidir; user_id yalnız
doğrulanmış sub'dan alınır. ADMIN dahil hiçbir rol başka kullanıcı adına işlem yapamaz.

#### Path/Query Parameters
- gameId: zorunlu UUID. Query/kimlik başlıkları sahip belirlemez.

#### Request Body
Yok.

#### Response — 204
Gövdesiz. Yalnız favorite=false yapılır; koleksiyon, completed, id ve addedAt korunur.
Gerçek değişiklikte updatedAt/version ilerler. Zaten false/olmayan kayıt ve tekrarda 204;
satır oluşturulmaz, timestamp/version değiştirilmez. Game doğrulaması gerekmez.
Tek atomik UPDATE, aynı kayıttaki eşzamanlı işlemlerle DB kilidi altında sıralanır.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Geçerli kullanıcı token'ında kanonik rol yok.
- 500: Beklenmeyen hata; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden aynı path. Yalnız library_db; dış servis çağrısı yoktur.

#### Test Durumu
INTEGRATION — LibraryApiTest: gerçek PostgreSQL/JWT ile korunan bayrak/koleksiyon,
tekrar, olmayan kayıt, kullanıcı izolasyonu, 401/403/400 ve 16 eşzamanlı aç/kapat.

### LIBRARY — Kendi favorilerini listeleme (LIB-03)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/library/entries/favorites

#### Yetkilendirme
Authenticated + Owner; yalnız JWT sub sahibinin favorite=true kayıtları.
İstemcinin userId query/header değeri başka koleksiyona erişim vermez.

#### Path/Query Parameters
- page: integer, varsayılan 0, minimum 0; sıfır tabanlı.
- size: integer, varsayılan 20, 1–50.
Sabit sıra addedAt DESC, id DESC. Büyük page değeri taşma üretmez; boş sayfada da toplam döner.

#### Request Body
Yok.

#### Response — 200
```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0 }
```
items, mevcut LibraryEntryResponse kayıtlarıdır; gameId, koleksiyon ve iki bayrak,
id, addedAt, updatedAt ve version içerir. Kişisel userId veya oyun metadata'sı dönmez.
Liste/toplam aynı REPEATABLE_READ snapshot'ında iki sınırlı SQL sorgusuyla okunur.
Bu uç düz favori listesidir; filtre/sıralama ve oyun özetleri GET /api/v1/library/entries ucundadır.

#### Hata Durumları
- 400: Geçersiz page/size veya size sınırının aşılması.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Kanonik kullanıcı rolü yok.
- 500: Beklenmeyen hata; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden. Yalnız library_db okunur; Game HTTP çağrısı/N+1 yoktur.
Katalog kesintisi mevcut kayıtların listelenmesini veya favoriden çıkarılmasını engellemez.

#### Test Durumu
INTEGRATION — LibraryApiTest: yalnız owner/favorite, aynı tarihli kayıtlarda stabil sıra,
boş ve sınır dışı sayfa, size limiti, yüksek offset, 401/403/400 ve katalogdan bağımsızlık.
Faz 2 canlı pozitif E2E NOT VERIFIED. ltz-dev üzerinde doğrudan servis/Gateway
sağlık, 401/403, sahte kimlik, geçersiz Bearer/cookie ve CSRF kontrolleri 32/32 PASS.
Tam modül Maven clean verify: 58 test, 0 failure/error/skipped, LINE %98,40;
gerçek Auth issuer/Gateway cookie-CSRF filtreleri yeni GET/DELETE uçlarıyla testlidir.

### LIBRARY — Bitirildi işaretiyle otomatik koleksiyon kaydı (LIB-04, LIB-15)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/library/entries/{gameId}/completed

#### Yetkilendirme
Koleksiyona ekleme ile aynı JWT/rol/sahiplik sözleşmesi; kullanıcı yalnız `sub`'dan.

#### Path/Query Parameters
- gameId: zorunlu UUID. Query parametresi kullanılmaz.

#### Request Body
Yok. Yalnız bitirildi işaretini açar.

#### Response — 200
LibraryEntryResponse. Yeni kayıtta `inCollection=true`, `favorite=false`,
`completed=true`. Mevcut favorite korunur. Tekrar kimlik/tarih/version değiştirmez.
Gerçek değişiklik updatedAt/version ilerletir. Aynı benzersiz upsert mekanizması.
Bitirildi durumunu geri alma ve listeleme aşağıdaki LIB-04 uçlarıyla sunulur.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: İzin verilen kullanıcı rolü yok.
- 404: Kullanılabilir oyun bulunamadı.
- 503: Game Service doğrulaması tamamlanamadı; yeni kayıt yok.
- 500: Beklenmeyen hata. Yanıtlar ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden. Game batch doğrulaması ve yerel transaction sınırı,
silme ile yarış davranışı favori otomatik kayıt ucuyla aynıdır.

#### Test Durumu
INTEGRATION — hedef bayrak/diğer bayrağın korunması, tekrar, eşzamanlılık,
geçersiz oyun/kesinti ve 401/403; gerçek PostgreSQL/JWT.

### LIBRARY — Bitirildi durumunu geri alma (LIB-04)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/library/entries/{gameId}/completed

#### Yetkilendirme
Authenticated + Owner; yalnız doğrulanmış kullanıcı JWT sub'ına ait satır.
Mevcut beş kanonik rol sözleşmesi geçerlidir; başka kullanıcıya müdahale yolu yoktur.

#### Path/Query Parameters
- gameId: zorunlu UUID. Query/header kimliği kullanılmaz.

#### Request Body
Yok.

#### Response — 204
Gövdesiz. Yalnız completed=false yapılır; favorite, koleksiyon, id ve addedAt korunur.
Gerçek değişiklikte updatedAt/version ilerler. Zaten false/olmayan kayıt ve tekrar 204;
yeni kayıt oluşmaz, tarih/version değişmez. İki bayrak false olsa da koleksiyon kaydı kalır.
Tek atomik UPDATE kullanılır; eşzamanlı işlemler DB satır kilidi altında sıralanır.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Kanonik kullanıcı rolü yok.
- 500: Beklenmeyen hata; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden. Yalnız library_db; Game HTTP çağrısı yapılmaz.
Katalog kesintisi/arşivleme kullanıcının kendi işaretini kaldırmasını engellemez.

#### Test Durumu
INTEGRATION — LibraryApiTest: koleksiyon/favori korunması, tekrar, olmayan kayıt,
yeniden işaretleme, kullanıcı izolasyonu, 401/403/400 ve 16 eşzamanlı aç/kapat isteği.

### LIBRARY — Kendi bitirilen oyunlarını listeleme (LIB-04)

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/library/entries/completed

#### Yetkilendirme
Authenticated + Owner; yalnız JWT sub sahibinin completed=true kayıtları.
Bir oyun iki bayrağı da true ise hem favori hem bitirilen listesinde bulunur.

#### Path/Query Parameters
- page: integer, varsayılan 0, minimum 0; sıfır tabanlı.
- size: integer, varsayılan 20, 1–50.
Sabit sıra addedAt DESC, id DESC. Büyük offset taşma üretmez.

#### Request Body
Yok.

#### Response — 200
```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0 }
```
items mevcut LibraryEntryResponse biçimindedir. Liste ve toplam aynı REPEATABLE_READ
snapshot'ından gelir; boş/sonraki sayfada da gerçek toplam korunur. userId veya oyun
adı/görseli dönmez. Filtre/sıralama ve toplu oyun özetleri GET /api/v1/library/entries ucundadır.

#### Hata Durumları
- 400: Geçersiz page/size veya size sınırının aşılması.
- 401: Kimlik yok/geçersiz kullanıcı token'ı.
- 403: Kanonik kullanıcı rolü yok.
- 500: Beklenmeyen hata; ProblemDetail.

#### Bağlantı
Frontend Gateway üzerinden. Yalnız library_db; dış HTTP çağrısı ve N+1 yoktur.

#### Test Durumu
INTEGRATION — LibraryApiTest: yalnız owner/completed, favorite'den bağımsızlık,
aynı tarihte stabil sıra, boş/sınır dışı sayfa, sayfa sınırları ve JWT/rol doğrulaması.
Ortak reader için eşzamanlı yazma sırasında liste/toplam snapshot tutarlılığı testlidir.
Faz 2 canlı pozitif E2E NOT VERIFIED; başka servis kalıcı verisi üretilmedi.
Yeni Library imajı ltz-dev'de çalışır; gerçek HTTP sağlık/401/403/CSRF kontrolleri
32/32 PASS. Modül clean verify 58 test PASS, LINE %98,40. Pre-push/SonarQube manueldir.

### LIBRARY — Hesap verisi silme iç ucu

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal; Gateway'e yönlendirilmez. RS256/Auth JWKS, tam `typ=svc+jwt`,
`iss=ltz-auth` (JWT_ISSUER), tek `aud=library-service`, dolu `kid/jti`,
ham `iat`, `nbf/exp`, pozitif ve en çok 60 saniye ömür, en çok 30 saniye saat toleransı.
Yalnız `SCOPE_account:erase`; tam `sub=svc:auth-service` ve
`account_id` = yol UUID'si zorunlu. Kullanıcı token'ı (ADMIN dahil) iç uçta,
servis token'ı kullanıcı namespace'inde reddedilir. Servis rollerinden yetki türetilmez.

#### Path Parameters
- accountId: UUID, zorunlu; token'ın account_id claim'iyle eşleşmeli.

#### Request Body
Yok.

#### Response — 204
Gövde yok. Yalnız hedef hesabın `library_entries` satırları, favori ve bitirildi
alanlarıyla birlikte tek transaction'da fiziksel silinir. Veri yok/tekrar çağrıda 204.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok, kullanıcı token'ı, geçersiz imza/issuer/audience/tür/süre veya eksik token claim'i.
- 403: Silme kapsamı yok, çağıran Auth değil veya account_id eksik/yoldaki hesaptan farklı.
- 500: Beklenmeyen sunucu hatası; silme onayı değildir.

#### Bağlantı
Frontend: Yok. Gateway route'u eklenmedi.
Diğer mikroservisler: Auth mevcut LIBRARY_SERVICE_URL üzerinden RestClient ile doğrudan çağırır.
Auth yalnız 200/204'ü onaylar; bu uç gövdesiz 204 kullanır. Yeni ENV yok.
Karar raporu: `docs-Game Service/LTZ-HAM-GAME-04-Auth-Entegrasyonu.md` §13.

#### Test Durumu
UNIT + INTEGRATION — AccountErasureTest, ServiceTokenDecoderConfigurationTest.
Geçici RSA/JWKS ile gerçek filtre/controller/servis sınanır.
ProductionServiceTokenSupport gerçek Auth ServiceTokenIssuer kaynağını test dizinine derler.
LibraryApiTest gerçek PostgreSQL üzerinde hedef hesabın silinmesi, tekrar ve diğer
hesabın korunmasını sınar. AuthErasureAdapterIntegrationTest, Auth'un gerçek
HttpAccountDataEraser + ServiceTokenIssuer kaynaklarını (test dizinine derlenir, geçici anahtarla)
Library'nin gerçek HTTP sunucusuna (RANDOM_PORT, gerçek güvenlik zinciri/JWKS/PostgreSQL) karşı çalıştırır:
204 onayı, tekrarda idempotentlik, yalnız bağlı hesabın silinmesi ve başka `aud` token'ının 401 ile
onaylanmaması doğrulanır. Gerçek Auth servisinin canlı silme akışı (14 günlük bekleme süresi nedeniyle)
ve DEV Auth görevinin CONFIRMED olması NOT VERIFIED.

### LIBRARY — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır. Game koordinatörü varsayılan **KAPALI** olduğundan (`ltz.game.identity.coordination.enabled=false`) bu uçlar canlı akışta çağrılmaz; gerçek Auth + Game + katılımcılar ortak kabulü ve dağıtım **NOT VERIFIED**.
Sorumlu: Hamza
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=library-service` (tek hedef), `jti`, `iat`, ömür ≤ 60 sn, `sub=svc:game-service` (tam eşleşme). Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`; bir uç başka ucun kapsamını kabul etmez. Kullanıcı JWT'si, `ADMIN` rolü, başka servis token'ı, `scp` yedeği ve `game-references:read` erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir; tüm denemelerde aynıdır).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }` (kaynak ≠ hedef; bilinmeyen alan reddedilir).
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "library-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`. Aynı operationId + aynı gövde aynı sonucu verir.
finalize: `{ ..., "state": "COMMITTED | ABORTED" }`; aynı karar tekrarında 200 (idempotent). ABORTED, prepare hiç gelmemiş olsa da kabul edilir ve terminal kayıt (tombstone) yazar; gecikmiş prepare sonradan engel koyamaz.
status: operasyon durumu, karar sürümü ve kaydedilmiş referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION` (UUID/gövde/contractVersion/kind geçersiz)
- 401: eksik, geçersiz ya da süresi geçmiş token
- 403: yanlış subject/audience/type/kapsam
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST` (REJECTED kaydı saklanır, engel bırakılmaz), `GAME_IDENTITY_OPERATION_IN_PROGRESS` (başka açık operasyon aynı oyunlara dokunuyor), `GAME_IDENTITY_OPERATION_CONFLICT` (aynı operationId, farklı gövde), `GAME_IDENTITY_DECISION_CONFLICT` (karşıt/uygunsuz karar; COMMITTED yalnız PREPARED katılımcıda)
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (DB/kilit zaman aşımı)
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → library-service (doğrudan RestClient). Karar kaybolursa Library, zamanlanmış işçiyle Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular (`game-identity:decision:read`, `aud=game-service`). PENDING, 404, erişilemeyen Game ya da uyuşmayan gövde/katılımcı listesi engeli KALDIRMAZ.
Sayılan ilişkiler: `library_entries` (tüm durumlar). `game_snapshots` türetilmiş önbellektir, sayılmaz; COMMITTED kararında silinir.
Yazma engeli: `LibraryEntryWriter` yazımı aynı transaction içinde, oyun başına PostgreSQL advisory kilidiyle (prepare özel, yazma paylaşımlı) denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. Referans azaltan yollar (silme, hesap silme) engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V44).
ENV: yeni değişken yok (mevcut `AUTH_LIBRARY_SERVICE_CLIENT_SECRET` ve Game URL'i). Çözücü işçi: `ltz.library.game-identity.resolver.*`.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest` (17; gerçek PostgreSQL/Flyway ve güvenlik zinciri), `GameIdentityDecisionClientTest` (3). Modül `-Pci verify` izole PostgreSQL ile geçti (169 test, Checkstyle/PMD yeni ihlal 0, kapsam kapısı). Gerçek Auth + Game + katılımcı ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.

## REVIEW

Sorumlu: Hamza · Gateway: `/api/v1/review/**` · Görevler: REV-

### REVIEW — Ortak güvenlik, kota ve doğrulama notları

**Yazar kimliği (12 Kasım 2026, Hamza + User kararı):** `ReviewResponse` (oluşturma/okuma/düzenleme yanıtları, öne çıkanlar öğesinin `review`'ü, `reviews/mine` ve `games/{gameId}/reviews/mine`) yazarın `authorUserId` (UUID) alanını taşır; `ownedByActor` profil kimliği değildir ve ayrı kalır. Kimliği doğrulanmış her kullanıcı bu UUID'yi görür ve aynı yazarın incelemelerini birbirine bağlayabilir (kabul edilen bedel). Yazarın adı/avatarı Review'dan **gelmez**: istemci User Service'in toplu kart ucunu (`POST /api/v1/user/profiles/batch`) çağırır; kart hesap durumu ve engele bakar, profil gizlilik ayarına bakmaz (`REVIEW_AUTHOR` UGC kuralı). `authorUserId` moderatör uçlarında, rapor yanıtlarında ve denetim kayıtlarında **yoktur**; oy veren kimlikleri hiçbir yanıtta dönmez.

İş uçları korumalıdır; `Authorization: Bearer` ile Auth RS256/JWKS `at+jwt` token'ı gerekir. `iss=JWT_ISSUER` (varsayılan `ltz-auth`), `aud` içinde `JWT_AUDIENCE` (varsayılan `ltz-api`), kanonik UUID `sub`, `kid`, ham `iat/nbf/exp` ve 30 saniye zaman toleransı doğrulanır. Auth'un PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rollerinden biri gerekir. Rol sahipliğin yerine geçmez. Yetki yalnız `roles` **listesindeki** bu beş kanonik rolden gelir; liste olmayan, bilinmeyen veya metin dışı `roles` hiçbir yetki vermez, `MODERATOR`/`ADMIN` Review'da ek yetki taşımaz. `aud` claim'i eksik imzalı token 401'dir. Silinmiş hesabın eski token'ı yazma işlemlerinde 403 alır (kota sayacı da yazılmaz). Ayrıntı: [Auth entegrasyon raporu](../docs-review/REVIEW_AUTH_INTEGRATION_REPORT.md). Cookie veya `X-User-Id` kimlik kaynağı değildir. Başka kullanıcı adına yazma alanı yoktur; bilinmeyen JSON alanları reddedilir.

Kullanıcı token'ı en fazla 15 dakika ömürlü olabilir (Auth JwtProperties sınırı). JSON gövdesi 64 KiB ile sınırlıdır; Content-Length olmadan gelen chunked istekler de sınırlanır. Korunan iş yanıtları `Cache-Control: private, no-store` taşır. Sayısal/boolean alanlara metin değeri verilmesi kabul edilmez.

401: kimlik yok/geçersiz; 403: rol/sahiplik yetersiz veya hesap silme engeli; 404: kaynak veya kullanılabilir oyun yok; 409: tekillik/sürüm çakışması; 400: geçersiz UUID/gövde/alan; 413: gövde sınırı aşıldı; 429: kullanıcı kotası aşıldı (`Retry-After` saniye; yalnız inceleme oluşturma ve beğenme/kaldırma, bkz. REV-13); 503: Game Service kesintisi veya bozuk sözleşme; 500: beklenmeyen hata. Hatalar `application/problem+json` (`ProblemDetail`); SQL/token/iç adresler dönmez.

**Güncel doğrulama (31 Ekim 2026):** Review modülü 153 test, 0 failure/error/skipped;
Maven clean verify, merkezi coverage ve Checkstyle/PMD yeni ihlal kapısı PASS.
Satır kapsamı %98,03; değişen satır kapsamı %98,04. Son başarılı kayıtlı kalite
koşusunda Review pre-push PASS, Sonar Quality Gate OK (A/A/A, kapsam %95,2,
açık issue 0) ve Trivy HIGH/CRITICAL bağımlılık kapısı PASS'tır. Bunlar ilgili
çalıştırmaların kayıtlarıdır; canlı karşı servis E2E veya tüm-repo Sonar kanıtı değildir.
Ayrıntı: [Auth ve kalite raporu](../docs-review/REVIEW_AUTH_INTEGRATION_REPORT.md),
[ilerleme](../docs-review/REVIEW_SERVICE_PROGRESS.md).

Endpointlerin aşağıdaki Test Durumu alanlarında bulunan faz bazlı test sayıları
tarihsel kanıttır; son 153 testlik doğrulama ilgili endpoint testlerini de içerir.
REV-07 ve REV-13 (rapor) ile REV-15 Review tarafında tamamlandı (moderatör uçları); açık kalanlar: `MODERATOR` 2FA kararı, Admin paneli ekranları, yazara bildirim (Notification) ve canlı doğrulama.
Game servis okuma ucu Review'da uygulandı ("Game → Review toplu puan özeti iç ucu" kaydı); Auth tarafındaki `game-service → review-service` / `rating-summaries:read` tanımı ve Game tüketicisi uygulanmış değildir.

### REVIEW — REV-01 — Puan yazma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway üzerinden); Faz 3 toplu özet tüketicileri bu fazda uygulanmaz.
#### Endpoint
`PUT /api/v1/review/games/{gameId}/rating`.
#### Yetkilendirme
Owner — Korumalı; yalnız kendi puanı, `userId=sub`.
#### Path/Query Parameters
`gameId` zorunlu kanonik LTZ UUID; query yok.
#### Request Body
`{"rating":7.5}`; zorunlu, 0,5–10 arası ve **0,5 adımlı** sayı (örn. 0.5, 7, 7.5, 10). 0,5 adımına uymayan (7.3), aralık dışı (0, 10.5), metin ve null reddedilir (17 Aralık 2026: yarım yıldız desteği; eskiden yalnız 1–10 tam sayı).
#### Response
200; `gameId`, `rating` (ondalık sayı, örn. `7.5`), `version`, `createdAt`, `updatedAt` (UTC ISO-8601).
#### Hata Durumları
ortak 400/401/403/404/503/500.
#### Bağlantı
`RatingController → RatingService → GameCatalogPort`, ardından transaction içinde `RatingWriter → RatingRepository`. Game çağrısı DB transaction'ı dışında, mevcut batch API ile bir kez yapılır.
#### Test Durumu
UNIT + INTEGRATION — PostgreSQL/Flyway; sınırlar, aynı/farklı kullanıcı, tekrar, eşzamanlılık; gerçek imza/JWKS HTTP güvenlik doğrulaması.

Metin/tavsiye gerekmez. `(user_id,game_id)` UNIQUE V51'de; puan kolonu **V199** ile `numeric(3,1)` olup `rating BETWEEN 0.5 AND 10 AND rating*2 = trunc(rating*2)` CHECK'i korur (eski tam sayı puanlar aynen geçerlidir). Aynı değer tekrarında sürüm ve zamanlar aynı kalır. Farklı değerler PostgreSQL satır kilidiyle sıralanır; son başarılı yazma geçerlidir. Bir kullanıcının tekrar isteği yeni puan satırı üretmez.

### REVIEW — REV-01 — Kendi puanını okuma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`GET /api/v1/review/games/{gameId}/rating`.
#### Yetkilendirme
Owner — Korumalı; yalnız token sahibinin puanı.
#### Path/Query Parameters
`gameId` zorunlu UUID; query/body yok.
#### Response
200; puan yazma yanıtıyla aynı DTO.
#### Hata Durumları
400/401/403/404/500. Kayıt yoksa 404; başka kullanıcının puanı dönmez.
#### Bağlantı
Yerel Review verisi okunur; geçmiş puan Game kesintisinde de okunabilir.
#### Test Durumu
INTEGRATION — kullanıcı izolasyonu, bulunamayan puan ve gerçek HTTP okuması.

### REVIEW — REV-01/10 — Kullanıcının kendi puan geçmişi (REC-03)

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Recommendation Service (Alper).

#### Endpoint
`GET /api/v1/review/ratings/mine?after=<opaqueCursor>&size=50`.

#### Yetkilendirme
Korumalı ve kullanıcıya özel. Review mevcut kullanıcı JWT doğrulaması ve rol kurallarını uygular. Hesap kimliği doğrulanmış `at+jwt` token'ının `sub` alanından alınır. `svc+jwt` ve kimlik header'ları kullanıcı kimliği sağlamaz. Yönetici rolleri de yalnız kendi puanlarını okur.

#### Path/Query Parameters
`size` isteğe bağlı, 1–50 tam sayı (varsayılan 50). `after` yalnız önceki yanıtın `nextCursor` değeriyle gönderilir. İlk istekte `after` yoktur. İmleç hesapla ilişkilidir ve en çok 200 karakterdir. Boş, tekrarlı veya tanınmayan parametreler reddedilir. İstek gövdesi yoktur.

#### Response
200 `{items:[{gameId,rating,score,updatedAt}],nextCursor,truncated}` ve `Cache-Control: no-store, private`. `gameId` kanonik LTZ UUID, `rating` **geriye uyumlu tam sayı kovasıdır** (1–10; kesin puanın yukarı yuvarlanmışı, örn. 7.5 → 8, 0.5 → 1) ve Recommendation'ın `isIntegralNumber` 1–10 doğrulamasını bozmaz; `score` kesin 0,5 adımlı puandır (örn. `7.5`, 17 Aralık 2026'da eklendi; Recommendation isterse ağırlıkta bunu kullanabilir). `updatedAt` ISO-8601 UTC'dir. Yalnız hesaba ait mevcut bağımsız puan satırları döner.

- Oyun UUID'sine göre artan keyset sırası kullanılır. İlk sayfa, hesap yazmalarıyla eşgüdümlü olarak pencerenin başlangıç anını belirler. İzleyen sayfalar bu andan önce oluşturulmuş kayıtları okur. Güncellemeler sırayı değiştirmez. Sonraki okumalar güncel puanı kullanır ve silinmiş satırı atlar.
- Puan yoksa `items:[]`, `nextCursor:null` ve `truncated:false` döner. Hesap silme sonrasında eski erişim token'ı hâlâ geçerliyse okuma boş döner.
- Bir gezinme en çok 10 sayfa/500 puandır. Daha fazla kayıt varsa son izin verilen sayfada `truncated:true` ve `nextCursor:null` döner. Küçük sayfa boyutu seçilirse on sayfalık pencereye daha az puan sığar.
- Metin incelemesi, profil ve toplam puan özeti yanıta dahil edilmez. İnceleme moderasyonu, bağımsız puan kaydını mevcut Review politikası gereği etkilemez.

#### Hata Durumları
400 geçersiz imleç veya parametre. 401 eksik/geçersiz kullanıcı token'ı. 403 izinli Review rolü yok. 503 geçici veritabanı erişim hatası veya zaman aşımı (`PERSONAL_RATINGS_UNAVAILABLE`). 500 beklenmeyen hata. Hatalar ProblemDetail biçimindedir.

#### Bağlantı
Recommendation → Review (RestClient). Kullanıcının Bearer token'ı yalnız mevcut istek kapsamında iletilir. Tüketici 3000 ms bağlantı ve 5000 ms okuma zaman aşımı uygular. Otomatik yönlendirme ve retry kapalıdır. Review yalnız kendi veritabanını okur ve mevcut `(user_id, game_id)` benzersiz indeksini kullanır. Tüketici 503'ü başarılı boş puan listesi olarak ele almaz. Sıralamaya puan ağırlığının katılması Recommendation kapsamındadır.

#### Test Durumu
INTEGRATION — Geçici PostgreSQL ile Review testleri 238/238 PASS. MockMvc hesap izolasyonunu, imleç sınırlarını ve 503'ü doğruladı. Auth üretim token koduyla yapılan HTTP testinde kullanıcı token'ı kabul edildi ve servis token'ı reddedildi. Recommendation sıralamasının uçtan uca kabulü NOT VERIFIED.

### REVIEW — REV-02 — Metin oluşturma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway).
#### Endpoint
`POST /api/v1/review/games/{gameId}/reviews`.
#### Yetkilendirme
Owner — Korumalı; yazar token `sub` alanından alınır.
#### Path/Query Parameters
`gameId` zorunlu UUID; query yok.
#### Request Body
`{"body":"Oyun deneyimim"}`. 1–5000 UTF-16 karakter; baş/son whitespace temizlenir. Unicode yalnız boşluk içeriği ve newline/tab dışındaki kontrol karakterleri reddedilir. HTML etkinleştirilmez; içerik düz metindir, istemci metin olarak render etmelidir.
#### Response
201 ve `Location: /api/v1/review/reviews/{id}`; `id`, `gameId`, `body`, `ownedByActor`, `version`, `createdAt`, `updatedAt`.
#### Hata Durumları
400/401/403/404/409/429/503/500. 429 için REV-13 bölümüne bakın. Aynı kullanıcı/oyun için ikinci aktif metin her zaman 409; POST tekrarında önceki metin değiştirilmez.
#### Bağlantı
Game batch doğrulaması transaction dışında; ReviewWriter içinde JPA save/flush. V52 partial UNIQUE aktif kullanıcı/oyun metnini korur.
#### Test Durumu
INTEGRATION — 45 testlik koşu PASS; sınırlar, bağımsız puan, kimlik, Game kesintisi ve eşzamanlı oluşturma.

### REVIEW — REV-02 — Tek inceleme okuma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`GET /api/v1/review/reviews/{reviewId}`.
#### Yetkilendirme
Authenticated — Korumalı; görünür içerik diğer kayıtlı kullanıcılarca okunabilir. `ownedByActor` token sahibiyle hesaplanır.
#### Path/Query Parameters
`reviewId` zorunlu UUID; body/query yok.
#### Response
200; oluşturma yanıtıyla aynı DTO (`status` dahil). Görünür inceleme herkese, **gizli/arşivli inceleme yalnız sahibine** okunur (diğerleri ve silinmiş: 404). Yazar kimliği `authorUserId` (UUID) olarak döner (aşağıdaki not); oy veren kimlikleri dönmez.
#### Hata Durumları
400/401/403/404/500.
#### Bağlantı
Yerel JPA okuması; Game kesintisi okumayı durdurmaz.
#### Test Durumu
INTEGRATION — oluşturma, başka aktör okuması ve bulunamayan kimlik PASS.

### REVIEW — REV-02 — Oyundaki kendi incelemem

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Review yazma/oyun/detay ekranları).
#### Endpoint
`GET /api/v1/review/games/{gameId}/reviews/mine`.
#### Yetkilendirme
Authenticated — Korumalı kullanıcı JWT/rol politikası (PLAYER, CONTENT_CREATOR, GAME_DEVELOPER, MODERATOR, ADMIN); aktör yalnız doğrulanmış `sub`. Başkasının incelemesi dönmez.
#### Path/Query Parameters
`gameId` zorunlu UUID; query/body yok.
#### Request Body
Yok.
#### Response
200 `ReviewResponse` (`ownedByActor=true`, gerçek `version`). Kullanıcının bu oyunda silinmemiş (VISIBLE/HIDDEN/ARCHIVED; durum `status` alanında) incelemesi yoksa — hiç yazmadıysa ya da sildiyse — 404. Yazar kimliği `authorUserId` (UUID) olarak döner (aşağıdaki not); oy veren kimlikleri dönmez. `Cache-Control: private, no-store`.
#### Hata Durumları
400 geçersiz UUID; 401 kimlik yok/geçersiz; 403 rol; 404 görünür inceleme yok; 500.
#### Bağlantı
ReviewController → ReviewService.mine → ReviewRepository.findByUserIdAndGameIdAndStatus. Mevcut `uq_reviews_active_user_game` kısmi tekilliği tek satırı garanti eder. Game çağrısı ve migration yoktur.
#### Test Durumu
INTEGRATION — `MyReviewsApiTest` (PostgreSQL 17): sahip/başka kullanıcı ayrımı, silinmiş kayıt, sil–yeniden oluştur yaşam döngüsü, 400/401, Game çağrısı yok. Review modülü 185/185 Maven testi PASS (12 Kasım 2026). Frontend `e2e/review.spec.ts` fixture ile doğrular; canlı Auth/Game/Gateway E2E iddiası yoktur.

### REVIEW — REV-02 — Kendi incelemelerim (tüm oyunlar)

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend ("İncelemelerim" ekranı).
#### Endpoint
`GET /api/v1/review/reviews/mine?page=0&size=20`. Sabit `mine` yolu `/reviews/{reviewId}` şablonundan önce eşleşir.
#### Yetkilendirme
Authenticated — Korumalı kullanıcı JWT/rol politikası; yalnız token sahibinin görünür incelemeleri.
#### Path/Query Parameters
`page` tamsayı 0–10000, varsayılan 0; `size` tamsayı 1–50, varsayılan 20.
#### Request Body
Yok.
#### Response
200 `{items: ReviewResponse[], page, size, totalElements (long), totalPages (long)}`. Sıra: `createdAt DESC, id ASC`. Silinmiş incelemeler yoktur; hiç inceleme yoksa boş liste (404 değil). Her öğede `gameId` vardır; oyun adı/kapağı Game Service toplu kartlarından alınır (Review Game'i çağırmaz). Son sayfa dışına taşan geçerli sayfa 200/boş items döndürür. `Cache-Control: private, no-store`.
#### Hata Durumları
400 geçersiz page/size (ProblemDetail); 401; 403 rol; 500.
#### Bağlantı
ReviewController → ReviewService.mine → ReviewRepository.findByUserIdAndStatus (Spring Data sayfalama; mevcut `ix_reviews_user_id` indeksi). Migration yoktur. Sayfalar ayrı okumalardır; araya giren yazma sonuçları kaydırabilir.
#### Test Durumu
INTEGRATION — `MyReviewsApiTest`: yalnız kendi görünür incelemeleri, sıra, sayfalama/toplam, boş sonuç, aralık dışı 400, sabit yolun UUID sanılmaması. Review modülü 185/185 PASS (12 Kasım 2026). Canlı Auth/Game/Gateway E2E iddiası yoktur.

### REVIEW — REV-07 — İnceleme raporlama (Review tarafı)

Durum: IMPLEMENTED. Raporlar Review'da kalır ve moderatörler tarafından Review'ın moderatör uçlarıyla (REV-15 girişi) incelenir; Admin Service'e teslim yoktur ve gerekmez.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway üzerinden); moderatör görünümü Admin paneli (REV-15 girişi).
#### Endpoint
`POST /api/v1/review/reviews/{reviewId}/reports` (201, `Location: /api/v1/review/reviews/{reviewId}/reports/mine`)
`GET /api/v1/review/reviews/{reviewId}/reports/mine`
#### Yetkilendirme
Authenticated — korumalı kullanıcı JWT/rol politikası; aktör yalnız doğrulanmış `sub`. Raportör kimliği gövdeden alınmaz; bilinmeyen alanlar reddedilir. Silinen hesabın eski token'ı 403 alır (hesap silme engeli). POST, REV-13 rapor kotasına tabidir.
#### Path/Query Parameters
`reviewId` zorunlu UUID; query yok.
#### Request Body
POST: `{"reason":"SPAM","detail":"isteğe bağlı açıklama"}`. `reason` kapalı liste: `SPAM, HARASSMENT, HATE_SPEECH, PERSONAL_INFO, SPOILER, OFF_TOPIC, OTHER` (**geçici sözlük**; Admin'in nihai sözlüğüyle güncellenir). `detail` isteğe bağlı, en çok 500 karakter düz metin (satır sonu/sekme dışında denetim karakteri yok), baş/son boşluk temizlenir, boşsa saklanmaz. Sayı/bilinmeyen gerekçe 400. GET'te gövde yok.
#### Response
POST 201 / GET 200: `{id, reviewId, reason, detail, status, createdAt}`. `status`: `RECEIVED` (kaydedildi) veya `CLOSED` (moderatör kapattı); kapanış sonucu (işlem yapıldı/reddedildi) raportöre **gösterilmez**. Raportör ve inceleme yazarı kimliği, moderasyon notu veya karar dönmez. Raporlar inceleme yanıtlarında (`ReviewResponse`, öne çıkanlar, `reviews/mine`) görünmez. GET: kullanıcının bu incelemeye yaptığı kendi raporu; yoksa 404 (başkasının/yazara yapılan rapor dönmez).
#### Hata Durumları
400 geçersiz UUID/gövde/gerekçe/açıklama; 401; 403 kendi incelemesi (`code=REPORT_OWN_REVIEW`) veya hesap silme engeli/rol; 404 inceleme yok, silinmiş ya da görünür değil (POST) / rapor yok (GET); 409 aynı raportör aynı incelemeyi zaten raporlamış (`code=REPORT_ALREADY_EXISTS`; ilk rapor değişmez); 413; 429 rapor kotası (`Retry-After`); 500. Hata yanıtları `ProblemDetail`; makine-okur `code` alanı yalnız bu iki rapor hatasında vardır. `Cache-Control: private, no-store`.
#### Bağlantı
ReviewReportController → ReviewReportService → ReviewReportRepository. Transaction içinde hesap kilidi (`AccountWriteLock`) ve inceleme satır kilidi; `review_reports` (V58): `(review_id, reporter_id)` benzersiz indeksi (eşzamanlı istekler tek kayıt üretir), moderatör kapatması `status/closed_at/closed_by` ile (V60). FK `reviews` ON DELETE CASCADE: yazar hesabı silinince raporlar kalkar; raportör hesabı silinince kendi raporları silinir. Metin silme (soft delete) raporları saklar; silinmiş incelemeye yeni rapor yapılamaz. Game/Admin çağrısı yoktur.
#### Test Durumu
INTEGRATION — `ReviewReportsApiTest` (oluşturma ve gizlilik, mükerrer 409 + eşzamanlı 8 istekte tek kayıt, kendi incelemesi 403, silinmiş/yok 404, geçersiz gövdeler, 401, yalnız kendi raporunu okuma, hesap silme etkileşimleri) ve `ReportQuotaApiTest` (her deneme sayılır, 429 + `Retry-After`, diğer kullanıcı etkilenmez). Review modülü 213/213 Maven testi PASS (12 Kasım 2026). Frontend `e2e/review.spec.ts` fixture ile doğrular; canlı Auth/Admin/Gateway E2E iddiası yoktur.

### REVIEW — REV-15 — Moderatör uçları (rapor yönetimi ve moderasyon)

Durum: IMPLEMENTED (Review tarafı). Admin paneli ekranları Admin sahibine aittir; uçlar Review'dadır. Canlı Auth/Gateway/panel ile uçtan uca doğrulanmadı. **`MODERATOR` için 2FA zorunluluğu kararı Auth + ürün tarafında açıktır; netleşmeden bu uçlar canlıya açılmamalıdır.**
Sorumlu: Hamza.
Tüketici servisler: Admin paneli (Admin sahibi), Gateway üzerinden aynı yol.
#### Endpoint
- `GET /api/v1/review/admin/reports?status=RECEIVED&page=0&size=20` — raporlanmış incelemeler (inceleme bazında gruplu)
- `GET /api/v1/review/admin/reviews/{reviewId}` — moderatör görünümü (her durum) ve moderasyon geçmişi
- `GET /api/v1/review/admin/reviews/{reviewId}/reports` — incelemenin raporları
- `POST /api/v1/review/admin/reviews/{reviewId}/moderation` — gizle / arşivle / geri al
- `POST /api/v1/review/admin/reviews/{reviewId}/reports/close` — açık raporları kapat
#### Yetkilendirme
Authenticated — kullanıcı `at+jwt` (Gateway çerezi Bearer'a çevirir) ve **yalnız `MODERATOR` veya `ADMIN`** (`roles` listesindeki kanonik değer). Diğer roller 403, anonim 401, servis token'ı kabul edilmez. Aktör yalnız token `sub`'ıdır (gövdede aktör alanı reddedilir). Mutasyonlarda silinmiş hesap engeli (403) uygulanır. POST'lar CSRF'e tabidir.
#### Path/Query Parameters
`reviewId` UUID. Liste: `status` `RECEIVED` (varsayılan, açık) | `REVIEWED` | `DISMISSED`; `page` 0–10000 (varsayılan 0); `size` 1–50 (varsayılan 20).
#### Request Body
- moderation: `{"action":"HIDE|ARCHIVE|RESTORE","reason":"1–500 karakter düz metin","version":<görülen inceleme sürümü>}` — hepsi zorunlu. Geçişler: HIDE yalnız VISIBLE'dan; ARCHIVE VISIBLE/HIDDEN'dan ve **geri alınamaz**; RESTORE yalnız HIDDEN'dan.
- reports/close: `{"outcome":"REVIEWED|DISMISSED","reason":"1–500 karakter"}` (kapanan rapor yeniden açılmaz).
#### Response
- reports: 200 `{items:[{reviewId, gameId, reviewStatus, body, reportCount, totalReportCount, latestReportAt}], page, size, totalElements, totalPages}`; sıra `reportCount DESC, latestReportAt DESC, reviewId ASC`. Silinmiş incelemenin `body`'si null'dır.
- reviews/{id}: 200 `{id, gameId, body, status, version, createdAt, updatedAt, history:[{action, reason, reviewVersion, createdAt}]}` (`status`: VISIBLE/HIDDEN/ARCHIVED/DELETED; silinmişte body yok).
- reviews/{id}/reports: 200 `[{id, reason, detail, status, createdAt, closedAt}]` (`status`: RECEIVED/REVIEWED/DISMISSED), yeniden eskiye.
- moderation: 200 güncel moderatör görünümü (sürüm artar). reports/close: 200 `{closedCount}`.
- **Hiçbir yanıtta yazar, raportör veya moderatör kimliği dönmez.** `Cache-Control: private, no-store`.
#### Hata Durumları
400 geçersiz UUID/gövde/gerekçe/enum/sayfa; 401; 403 rol yetersiz veya hesap silme engeli; 404 inceleme yok veya silinmiş (moderation); 409 `REVIEW_VERSION_CONFLICT` (yazar bu arada düzenledi), `INVALID_MODERATION_TRANSITION`, `REPORT_NOT_OPEN` (kapatılacak açık rapor yok); 413; 500. ProblemDetail; yukarıdaki 409'larda ve rapor hatalarında makine-okur `code` vardır.
#### Bağlantı
AdminReviewController → ReviewModerationService → ReviewRepository (satır kilidi, JPA @Version) ve ModerationRepository (JDBC). Güvenlik: `/api/v1/review/admin/**` kuralı genel kullanıcı kuralından önce. V60: `reviews.status` HIDDEN/ARCHIVED, `review_reports.status` REVIEWED/DISMISSED + `closed_at/closed_by`, `review_moderation_actions` (denetim: aktör hesabı, eylem, gerekçe, inceleme sürümü). **Etkiler:** HIDDEN/ARCHIVED inceleme tek okuma (yazar hariç), öne çıkanlar, beğeni, rapor oluşturma, istatistik `activeCount` ve User profil sayacında yoktur; bağımsız puan/tavsiye ve beğenilerin kendisi etkilenmez (geri alınınca beğeniler döner). Yazarın yolları: kendi HIDDEN/ARCHIVED incelemesini `GET reviews/{id}`, `games/{gameId}/reviews/mine` ve `reviews/mine`'de `status` ile görür; PATCH 403 `REVIEW_MODERATED`; DELETE yalnız HIDDEN'da serbest, ARCHIVED'da 403 `REVIEW_MODERATED`; gizli inceleme tek aktif inceleme hakkını tutar. Moderasyon kararı yazarın User sayaç outbox'ını günceller. Hesap silme: yazar silinince incelemeyle birlikte moderasyon kayıtları gider; moderatör silinince denetim kaydı anonimleşir (`actor_id` NULL, kayıt ve gerekçe kalır).
#### Test Durumu
INTEGRATION — `AdminModerationApiTest` (rol kapısı, görünürlük zinciri, puan/tavsiye bağımsızlığı, yazar yolları, geçişler, sürüm çatışması, geçersiz gövdeler, silinmiş inceleme, outbox, gruplama/sıralama/sayfalama, rapor kapatma ve raportöre sonucun sızmaması, anonimleştirme). Review modülü 229/229 Maven testi PASS (12 Kasım 2026); frontend yazar görünümü birim ve E2E fixture ile doğrulandı. Canlı Auth/Admin/Gateway E2E iddiası yoktur.

### REVIEW — REV-03 — Yalnız metni düzenleme

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`PATCH /api/v1/review/reviews/{reviewId}`.
#### Yetkilendirme
Owner — Korumalı; yalnız gerçek yazar. ADMIN/MODERATOR rolü bu uçta sahibin yerine geçmez.
#### Path/Query Parameters
`reviewId` zorunlu UUID; query yok.
#### Request Body
`{"version":0,"body":"Yeni deneyimim"}`. Her iki alan zorunlu; version >=0. Null/eksik metin silme anlamına gelmez; 400 döner. Puan/tavsiye ayrı uçlardan yönetilir ve PATCH bunları kabul etmez.
#### Response
200; ReviewResponse, değişiklik varsa artan sürüm ve updatedAt; createdAt korunur. Aynı metin/güncel sürüm no-op'tur. Eski sürümle tekrar 409 döner; otomatik retry yapılmaz.
#### Hata Durumları
400/401/403/404/409/503/500.
#### Bağlantı
Sahiplik kontrolü, Game doğrulaması (transaction dışında), ardından yeniden sahiplik/sürüm kontrolüyle pessimistic satır kilidi ve JPA @Version. Çakışan sürüm tek yazmayı kabul eder.
#### Test Durumu
INTEGRATION — sahiplik, createdAt koruma, no-op, eski sürüm 409, eşzamanlı düzenleme ve bağımsız puan/tavsiye. Gerçek HTTP PATCH akışı da sınanır.

### REVIEW — REV-04 — Metin silme

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`DELETE /api/v1/review/reviews/{reviewId}?version=0`.
#### Yetkilendirme
Owner — Korumalı; yalnız gerçek yazar. Yönetici/moderasyon yetkisi bu uca eklenmez.
#### Path/Query Parameters
reviewId UUID; version zorunlu tam sayı >=0.
#### Request Body
Yok.
#### Response
204; içerik NULL, status=DELETED ve deletedAt atanır. Puan ve bağımsız tavsiye korunur. Aynı yazarın silinmiş kayda tekrarı sürümden bağımsız 204'tür; version parametresi yine geçerli olmalıdır.
#### Hata Durumları
400/401/403/404/409/500. Aktif kayıtta eski sürüm 409; silinmiş kayıt GET/PATCH ile 404. Eksik kimlik 404. Başkasının silinmiş kaydı da 403.
#### Bağlantı
ReviewWriter satır kilidi/sürüm kontrolüyle yerel transaction. Game kesintisi silmeyi engellemez. Yeniden POST yeni kimlik oluşturur; önceki kayıt geri getirilmez.
#### Test Durumu
INTEGRATION — sahiplik, eski/geçersiz sürüm, eşzamanlı tekrar, metin temizleme, tekrar oluşturma, Game kesintisi ve puan/tavsiye koruma; gerçek HTTP DELETE akışı.

### REVIEW — REV-05 — Tavsiye yazma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway).
#### Endpoint
`PUT /api/v1/review/games/{gameId}/recommendation`.
#### Yetkilendirme
Owner — Korumalı; yalnız token sahibinin tavsiyesi.
#### Path/Query Parameters
gameId zorunlu UUID; query yok.
#### Request Body
`{"recommended":false}`; gerçek JSON boolean zorunlu. Null, sayı/metin, userId/body/rating alanları reddedilir.
#### Response
200; `gameId`, `recommended`, `version`, `createdAt`, `updatedAt`.
#### Hata Durumları
400/401/403/404/413/503/500.
#### Bağlantı
Game batch doğrulaması transaction dışında, sonra RecommendationWriter/Repository PostgreSQL UPSERT. V53 kullanıcı/oyun tekilliği. Aynı değer tekrarı sürüm/zaman değiştirmez; farklı değerlerde son başarılı DB yazması geçerlidir.
#### Test Durumu
INTEGRATION — metin/puan olmadan yazma; true/false geçişi, tekrar, kullanıcı izolasyonu, kesinti ve eşzamanlı tekillik. Gerçek HTTP akışında da sınanır.

### REVIEW — REV-05 — Kendi tavsiyesini okuma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`GET /api/v1/review/games/{gameId}/recommendation`.
#### Yetkilendirme
Owner — Korumalı; yalnız token sahibi.
#### Path/Query Parameters
gameId zorunlu UUID; query/body yok.
#### Response
200; tavsiye yazma yanıtıyla aynı DTO. Kayıt bulunmaması false anlamına gelmez, 404 döner.
#### Hata Durumları
400/401/403/404/500.
#### Bağlantı
Yalnız Review verisi; sayısal puandan tavsiye türetilmez.
#### Test Durumu
INTEGRATION — eksik kayıt, başka kullanıcı, false değerini ayırma, metin silindikten sonra koruma ve gerçek HTTP.

### REVIEW — REV-06 — İnceleme beğenme

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend, Gateway üzerinden.
#### Endpoint
`PUT /api/v1/review/reviews/{reviewId}/like`.
#### Yetkilendirme
Owner — Ortak korumalı kullanıcı JWT/rol sözleşmesi; aktör yalnız doğrulanmış sub. Kendi incelemesini beğenme 403. Servis token'ı kabul edilmez.
#### Path/Query Parameters
reviewId zorunlu UUID; query yok.
#### Request Body
Yok. Boş/whitespace dışında gövde 400; userId/rol/oy sahibi seçilemez.
#### Response
200 `ReviewLikeResponse`: `reviewId`, `likeCount` (long), `likedByActor` (boolean). Tekrar PUT aynı oy/sayıyı korur. Beğeni yazarın inceleme sürümünü, metnini, puanını veya tavsiyesini değiştirmez.
#### Hata Durumları
400 geçersiz UUID/gövde; 401 kimlik yok/geçersiz; 403 rol, self-vote veya silinen hesap engeli; 404 olmayan/silinmiş inceleme; 429 kullanıcı kotası aşıldı (REV-13); 500 beklenmeyen hata. ProblemDetail ortak sözleşmesi geçerli.
#### Bağlantı
ReviewLikeService → hesap silme guard'ı → inceleme satır kilidi → ReviewLikeRepository atomik INSERT ON CONFLICT DO NOTHING → gerçek DB satırlarından count/aktör durumu. V55 PK `(review_id,user_id)` ve review FK. Dış servis çağrısı yok.
#### Test Durumu
UNIT/INTEGRATION — 75 testlik strict koşuda PASS; PostgreSQL tekillik/yarışlar ve gerçek TCP üzerinden RS256/JWKS kullanıcı token'ı ile beğeni/tekrar/self-vote/servis kimliği reddi.

### REVIEW — REV-06 — Beğeniyi kaldırma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`DELETE /api/v1/review/reviews/{reviewId}/like`.
#### Yetkilendirme
Owner — Korumalı kullanıcı JWT; yalnız aktörün oyunu kaldırır. İnceleme sahibi olmak başkalarının oyunu silme yetkisi vermez.
#### Path/Query Parameters
reviewId zorunlu UUID; query yok.
#### Request Body
Yok; dolu gövde 400.
#### Response
200 `ReviewLikeResponse`. Zaten oy yoksa aynı sıfır/aktör-false sonucu; başka kullanıcıların oyları korunur. Kendi incelemesine oy veremeyen yazarın DELETE'i no-op olabilir.
#### Hata Durumları
400/401/403/404/429/500. 429 REV-13 kotasıdır (PUT ile ortak). Olmayan veya DELETED hedefte 404; silinmiş incelemenin beğenileri metin silme transaction'ında zaten temizlenir.
#### Bağlantı
Aynı hesap guard'ı ve parent review kilidi; yalnız `(reviewId,sub)` satırı silinir. Fiziksel hesap silmesinde verilen oylar ve silinen incelemelerin oyları temizlenir. Karşılıklı oyları olan iki hesabın silmesi kısa erasure advisory lock ile sıralanır.
#### Test Durumu
INTEGRATION — tekrar DELETE, kullanıcı izolasyonu, author no-op, içerik silmesi, hesap silmesi/tekrar engeli, karşılıklı hesap silme ve beğeni/silme yarışı PASS; gerçek HTTP DELETE akışı PASS.

### REVIEW — REV-06 — Beğeni durumunu okuma

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend.
#### Endpoint
`GET /api/v1/review/reviews/{reviewId}/like`.
#### Yetkilendirme
Authenticated — Korumalı kullanıcı JWT/rol. Görünür inceleme için toplam ve yalnız token sahibinin oy durumu; oy veren kullanıcı kimlikleri döndürülmez.
#### Path/Query Parameters
reviewId zorunlu UUID; query/body yok.
#### Response
200 `ReviewLikeResponse`. Oy yoksa `likeCount=0`, `likedByActor=false`. `Cache-Control: private, no-store`.
#### Hata Durumları
400/401/403/404/500. Silinen hedefin varlığı veya oy listesi açılmaz.
#### Bağlantı
REPEATABLE_READ salt okunur transaction ile görünürlük ve count/aktör sorgusu aynı snapshot'ta; N+1 HTTP çağrısı yok.
#### Test Durumu
INTEGRATION — farklı aktör görünümü, toplam, sıfır, anonim/silinmiş hedef ve gerçek JWT/HTTP PASS.

REV-07 rapor API'si, outbox/relay ve REV-10 dış teslimi uygulanmadı. Önerilen hedef sözleşmeler [request/](../docs-review/request/) altında; mevcut endpoint olarak kullanılamaz.

### REVIEW — REV-13 — Kullanıcı kotası ve 429 sözleşmesi

Durum: IMPLEMENTED (inceleme, beğeni ve rapor oluşturma kotaları). Rapor kotasının nihai sayısı Admin ile onaylanana kadar geçicidir.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway üzerinden); yeni endpoint yoktur.
#### Kapsam
Yeni endpoint yok; mevcut üç işleme uygulanan kota:
  - `POST /api/v1/review/games/{gameId}/reviews` → kullanıcı başına **60 saniyede 5** deneme (`REVIEW_CREATE`).
  - `PUT` ve `DELETE /api/v1/review/reviews/{reviewId}/like` → ortak kota, kullanıcı başına **60 saniyede toplam 60** deneme (`REVIEW_LIKE`).
  - `POST /api/v1/review/reviews/{reviewId}/reports` → kullanıcı başına **3600 saniyede 10** deneme (`REPORT_CREATE`; geçici varsayılan, `ltz.review.abuse.report-create.*`). Mükerrer rapor (409), kendi incelemesi (403), geçersiz gövde (400) ve olmayan hedef (404) denemeleri de sayılır.
  - Diğer uçlar (puan/tavsiye PUT, inceleme PATCH/DELETE, tüm GET'ler) sınırsızdır; bunlar için sayısal politika onaylanmadı.
#### Yetkilendirme
Kota yalnız kimliği doğrulanmış ve rolü uygun kullanıcı isteğinde tüketilir. Anonim/geçersiz token 401, rol/servis token'ı 403/401 mevcut davranışını korur ve sayaç yazmaz. Sayaç anahtarı token `sub` alanıdır; istemci seçemez.
- Sayım kuralı: Kimlik doğrulama geçildikten sonra ilgili rotaya gelen her istek bir denemedir; sonucundan bağımsızdır: 201/200, tekrar (409), kendi incelemesini beğenme (403), olmayan hedef (404), gövde/alan doğrulama hatası (400), Game kesintisi (503). Kota iş transaction'ından önce kendi transaction'ında kesinleşir; iş transaction'ı geri alınsa da deneme geri verilmez. 413 (gövde sınırı) güvenlik/filtre katmanında kaldığından sayılmaz.
- Pencere: Epoch'a hizalı sabit pencere (örn. 12:00:00–12:01:00 UTC). Sayaç `limit+1`'de durur. Pencere sınırında art arda iki pencerede toplam `2×limit` işleme izin verilebilir; bu sabit pencere algoritmasının bilinen sınırıdır.
- Response (aşımda): 429, `application/problem+json` (`ProblemDetail`, `status=429`), `Retry-After: <saniye>` (pencere bitimine kalan süre, yukarı yuvarlanmış, en az 1) ve `Cache-Control: private, no-store`. İş mantığı çalıştırılmaz; kayıt oluşturulmaz/değiştirilmez.
#### Hata Durumları
429 yukarıdaki gibi; kota deposu (PostgreSQL) hatasında istek güvenli tarafta 500 ile reddedilir.
#### Bağlantı
`AbuseQuotaInterceptor` (Spring MVC, yalnız eşleşen rota ve metotlarda) → `AbuseQuotaService` → `AbuseQuotaRepository` (REQUIRES_NEW, tek atomik `INSERT … ON CONFLICT DO UPDATE … RETURNING`). Tablo `review_rate_limits` (V57): SHA-256 hesap özeti, eylem, pencere başlangıcı/bitişi, sayaç; ham kullanıcı kimliği yoktur. Süresi dolan satırlar (bitişten 5 dakika sonra) dakikada bir temizlenir. Sınırlar `ltz.review.abuse.*` ayarlarıdır. Dış servis çağrısı yoktur.
#### Test Durumu
UNIT + INTEGRATION — PostgreSQL 17 üzerinde kontrollü saatle: 5/60 ve 60/60 sınırları, `Retry-After`, pencere yenilenmesi, tekrar/geçersiz/self-like/404/503 sayımı, eşzamanlı 16 inceleme ve 75 beğeni isteğinde kesin sayım, ortak beğeni/kaldırma kotası, GET'lerin sınırsızlığı, 401/403'ün sayaç yazmaması, temizlik ve tablo kısıtları; gerçek TCP/RS256/JWKS ile 429 + `Retry-After`. Ayrıntı: [Faz 4 raporu](../docs-review/REVIEW_SERVICE_PHASE_04_REPORT.md).

### REVIEW — REV-09 — Öne çıkan incelemeler

Durum: IMPLEMENTED.
Sorumlu: Hamza.
Tüketici servisler: Frontend (Review frontend'i `likedByActor` ile beğeni durumunu ilk çizimde gösterir), mevcut Gateway yolu üzerinden.
#### Endpoint
`GET /api/v1/review/games/{gameId}/reviews/featured`.
#### Yetkilendirme
Authenticated — Mevcut korumalı kullanıcı JWT/rol sözleşmesi; PLAYER, CONTENT_CREATOR, GAME_DEVELOPER, MODERATOR veya ADMIN. Aktör doğrulanmış `sub`; servis token'ı kabul edilmez. Anonim endpoint değildir.
#### Path/Query Parameters
`gameId` zorunlu kanonik UUID; `page` tamsayı 0–10000, varsayılan 0; `size` tamsayı 1–50, varsayılan 20; `minLikes` tamsayı 0–2147483647, varsayılan 0. Oyun ve minimum beğeni filtreleri birlikte uygulanır. Görünürlük yalnız sunucunun `VISIBLE` koşuludur; istemci silinmiş kayıtları açamaz. Serbest sıralama/rapor/moderasyon filtresi sunulmaz.
#### Request Body
Yok.
#### Response
200 `FeaturedReviewsResponse`: `items` (`FeaturedReviewResponse[]`), `page`, `size`, `totalElements` (long), `totalPages` (long). Her öğe `review` (mevcut ReviewResponse: id/gameId/body/ownedByActor/version/createdAt/updatedAt), `likeCount` (long) ve `likedByActor` (boolean) içerir. `likedByActor` yalnız istek sahibinin oyudur (aynı sorguda `EXISTS` alt sorgusu, N+1 yok); kendi incelemesinde oy veremediğinden `false`'tur. Yazar kimliği `authorUserId` olarak döner; oy veren kullanıcı UUID'leri döndürülmez. `ownedByActor` token sahibine göre hesaplanır.
- Sıralama: `likeCount DESC, createdAt DESC, id ASC`; aynı snapshot/veride deterministiktir. Sıfır beğenili görünür kayıtlar varsayılan filtreye dahildir. İnceleme düzenlenmesi oluşturulma tarihini değiştirmez, sıralamada updatedAt kullanılmaz. Rapor/şikâyet cezası veya moderasyon skoru yoktur.
- Boş durum: İnceleme olmayan/Review'de bilinmeyen oyun UUID'si 200, `items=[]`, `totalElements=0`, `totalPages=0`. Game Service çağrısı yapılmaz; bu yanıt oyunun katalogda varlığını ya da güncel erişilebilirliğini doğrulamaz. Son sayfa dışına taşan geçerli sayfa 200/boş items döndürür; toplamlar filtrelenen kümenin toplamıdır.
#### Hata Durumları
400 geçersiz UUID/tamsayı/aralık (ProblemDetail); 401 eksik/geçersiz kullanıcı kimliği veya servis token'ı; 403 mevcut rol politikası; 500 beklenmeyen sunucu hatası. `Cache-Control: private, no-store`.
#### Bağlantı
FeaturedReviewController → FeaturedReviewService → FeaturedReviewRepository. Parametreli PostgreSQL toplulaştırması; gerçek review_likes satırlarından sayım, sıfır beğeniler için LEFT JOIN. İki set sorgusu (toplam + sayfa) tek REPEATABLE_READ salt okunur, 4 saniye timeout'lu transaction içinde çalışır. N+1 sorgu/HTTP yok. V56 görünür oyun/tarih/UUID kısmi indeksi; V55 review_id önekli PK beğeni JOIN'ini destekler. Beğeniye göre son sıralama hesaplanır; indeksin bütün sıralamayı kaldırdığı iddia edilmez.
- Sayfalama sınırı: Snapshot tek istek içindir. Ayrı sayfa istekleri arasında beğeni, ekleme veya silme değişirse sonuçlar yer değiştirebilir; istekler arası sabit snapshot/cursor garantisi verilmez.
#### Test Durumu
UNIT/INTEGRATION — Review modülünün 85/85 testlik Maven test koşusunda PASS. Yeni 7 PostgreSQL/MockMvc testi + 2 servis birim testi + 1 gerçek TCP/RS256/JWKS testi. Canlı Auth/Game/Gateway E2E iddiası yoktur. Güncel kalite sonuçları için ortak doğrulama notuna bakın.

### REVIEW — REV-08 — Tek oyun LTZ puan özeti

Durum: IMPLEMENTED — Review tarafı.
Sorumlu: Hamza.
Tüketici servisler: Frontend; Game sunucu entegrasyonu ayrıca sözleşme bekliyor.
#### Endpoint
`GET /api/v1/review/games/{gameId}/rating-summary`.
#### Yetkilendirme
Authenticated — Mevcut kullanıcı JWT/rol politikası. Anonim ve servis token erişimi yoktur. Kullanıcı JWT'si servis kimliği yerine kullanılamaz.
#### Path/Query Parameters
gameId zorunlu kanonik LTZ UUID; query yok.
#### Request Body
Yok.
#### Response
200 `{gameId, averageRating, ratingCount}`. averageRating PostgreSQL numeric/Java BigDecimal, iki ondalık basamak, pozitif puanlarda HALF_UP (yarım yıldız nedeniyle 1'den küçük olabilir; alt sınır 0,5); ratingCount long ve benzersiz puan veren kullanıcı sayısıdır. Puan yoksa averageRating=null/ratingCount=0; 404 değildir. 0 puan uydurulmaz. JSON sayısı tüketicide sondaki sıfırları korumayabilir.
#### Hata Durumları
400 geçersiz UUID (ProblemDetail), 401 kimlik yok/geçersiz/servis token'ı, 403 izinli kullanıcı rolü yok, 500 beklenmeyen hata.
#### Bağlantı
RatingSummaryController → RatingSummaryService → RatingSummaryRepository; tek parametreli AVG/count SQL sorgusu. V51 kullanıcı/oyun tekilliği nedeniyle count(*) benzersiz kullanıcı sayısıdır. Yalnız game_ratings kullanılır; inceleme, beğeni, tavsiye ve Steam oranları katılmaz. Mevcut game_id indeksi yeterlidir; migration eklenmedi. Salt okunur transaction, 4 saniye timeout, tek SQL snapshot; dış servis çağrısı yok.
- Silme/boş sonuç: Metin silmek bağımsız puanı etkilemez; hesap silme puanını aynı mevcut transaction içinde kaldırır. Bilinmeyen/puan verilmeyen oyun aynı boş özeti alır; bu Game katalog görünürlüğü/varlık doğrulaması değildir. Cache-Control private,no-store.
#### Test Durumu
INTEGRATION — 6 yeni PostgreSQL/MockMvc ve 1 gerçek TCP/RS256/JWKS testi; REV-08 kapanışında 92/92 Review testi PASS. Güncel kalite sonuçları için ortak doğrulama notuna bakın.

### REVIEW — REV-12 — Toplu LTZ oyun puanı özetleri

Durum: IMPLEMENTED — Review backend kabulü (kullanıcı API'si). Game sunucu okuması için ayrı servis ucu Review'da IMPLEMENTED'tır (aşağıdaki "Game → Review toplu puan özeti iç ucu" kaydı); Auth `game-service → review-service` çifti ve Game tüketicisi bekliyor, canlı E2E NOT VERIFIED.
Sorumlu: Hamza.
Tüketici servisler: Frontend. Game sunucu çağrısı bu uç yerine iç ucu kullanır; kullanıcı JWT'si servis kimliği yerine taşınmaz.
#### Endpoint
`POST /api/v1/review/games/rating-summaries`.
#### Yetkilendirme
Authenticated — Mevcut kullanıcı at+jwt ve PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rol politikası. Anonim veya svc+jwt erişimi açılmadı. Mevcut CSRF/Bearer ayrımı ve Cache-Control private,no-store korunur.
#### Path/Query Parameters
Yok.
#### Request Body
application/json `{gameIds: UUID[]}`; gameIds zorunlu, null olamaz; ham dizi en fazla 50 eleman, her eleman null olmayan UUID. Sınır tekilleştirmeden önce uygulanır. Boş dizi geçerli; tekrarlar ilk görülme sırasıyla tekilleştirilir. Bilinmeyen alanlar/tür dönüşümü reddedilir. Mevcut 64 KiB gövde sınırı geçerlidir.
#### Response
200 `{items:[{gameId,averageRating,ratingCount}]}`; yalnız istenen benzersiz oyunlar, ilk görülme sırasıyla. Puan verilmemiş/bilinmeyen UUID için averageRating=null/ratingCount=0; boş dizi items=[]. Ortalama REV-08 ile aynı iki basamak HALF_UP BigDecimal/numeric hesabıdır. ratingCount benzersiz kullanıcı sayısı; histogram/tavsiye oranı/inceleme adedi/Steam oranı eklenmedi.
#### Hata Durumları
400 eksik/null/51+ dizi, null/geçersiz UUID, yanlış JSON türü/bilinmeyen alan/bozuk gövde (ProblemDetail); 401 kimlik eksik/geçersiz veya servis token'ı; 403 izinli kullanıcı rolü yok; 413 gövde limiti; 415 desteklenmeyen içerik türü; 500 beklenmeyen hata. Sonuç 404 veya kısmi hata listesi değildir; katalog varlığı doğrulanmaz.
#### Bağlantı
RatingSummaryController → RatingSummaryService → RatingSummaryRepository; tek parametreli IN/GROUP BY AVG/count SQL'i, game_ratings dışına JOIN/HTTP yok. En fazla 50 anahtar bellekte sıralanıp eksik oyunlar null/0 tamamlanır; oyun başına SQL yoktur. Boş listede SQL yok. Tek salt okunur transaction/4 saniye; tek statement snapshot'ı bütün gruplar ve ortalama/count için tutarlıdır. Aynı sorgu tekil özette de kullanılır. Yeni tablo/migration/bağımlılık/kalıcı sayaç eklenmedi.
#### Test Durumu
UNIT/INTEGRATION — 102/102 Review testi PASS. 50 oyun/10.000 puanda JdbcClient spy ile tam 1 SQL ve sıfır Game çağrısı doğrulandı; boş/geçersiz listede sıfır SQL. Eşzamanlı okuma/yazma ve gerçek TCP/RS256/JWKS olumlu/olumsuz testleri PASS. Canlı Game/Auth servis tüketimi NOT VERIFIED. Güncel kalite sonuçları için ortak doğrulama notuna bakın.
- Game servis okuması: [Game talebi ve devir notu](../docs-review/request/game-review-integration.md), [Auth talebi](../docs-review/request/auth-review-integration.md). Servis yolu aşağıdaki iç uçtur; bu kullanıcı ucu servis token'ı kabul etmez.

### REVIEW — REV-14 — Oyun inceleme ve puan istatistikleri

Durum: IMPLEMENTED — Review backend kabulü. Endpoint adı (`/statistics`) ve DTO bu görevde mevcut `rating-summary` adlandırmasına uygun seçilmiş yeni sözleşmedir; Frontend/Game tüketimi henüz yoktur (NOT VERIFIED).
Sorumlu: Hamza.
Tüketici servisler: Frontend (Gateway). Game→Review servis erişimi tanımlı değildir; bu uç svc+jwt kabul etmez.
#### Endpoint
`GET /api/v1/review/games/{gameId}/statistics`.
#### Yetkilendirme
Authenticated — Mevcut kullanıcı at+jwt ve PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rolleri. Anonim erişim ve servis token'ı yoktur. Kimlikler yanıtta dönmez.
#### Path/Query Parameters
`gameId` zorunlu kanonik UUID; query/body yok.
#### Response
200.
```json
{
  "gameId": "00000000-0000-4000-8000-000000000001",
  "ratings": {
    "ratingCount": 6,
    "averageRating": 5.5,
    "distribution": [
      {
        "rating": 1,
        "userCount": 2
      },
      {
        "rating": 2,
        "userCount": 0
      },
      {
        "rating": 3,
        "userCount": 0
      },
      {
        "rating": 4,
        "userCount": 0
      },
      {
        "rating": 5,
        "userCount": 0
      },
      {
        "rating": 6,
        "userCount": 0
      },
      {
        "rating": 7,
        "userCount": 3
      },
      {
        "rating": 8,
        "userCount": 0
      },
      {
        "rating": 9,
        "userCount": 0
      },
      {
        "rating": 10,
        "userCount": 1
      }
    ]
  },
  "reviews": {
    "activeCount": 2
  },
  "recommendations": {
    "recommendedCount": 3,
    "notRecommendedCount": 1,
    "totalCount": 4,
    "recommendedPercentage": 75.0,
    "notRecommendedPercentage": 25.0
  }
}
```
  - `ratings`: yalnız sayısal puanlar. `ratingCount` puan veren **benzersiz kullanıcı** sayısıdır (kullanıcı/oyun başına tek puan); REV-08/REV-12 ile aynıdır. `distribution` her zaman 1–10 arası 10 kova içerir; yarım yıldız nedeniyle kova *n*, `(n-1, n]` aralığındaki puanları sayar (örn. 7.5 → kova 8, 0.5 → kova 1); boş kovalar `userCount=0` ile açıkça yazılır; kovaların toplamı `ratingCount`'a eşittir. `averageRating` REV-08/REV-12 ile aynı `round(avg(rating),2)` ifadesidir (iki ondalık, HALF_UP), puan yoksa `null`.
  - `reviews.activeCount`: yalnız `VISIBLE` metin incelemeleri. Silinmişler sayılmaz; puan veren veya tavsiye veren kullanıcı sayısıyla ilgisi yoktur (puan/tavsiye verip metin yazmayan kullanıcı bu sayıya girmez).
  - `recommendations`: yalnız `game_recommendations`. `totalCount = recommendedCount + notRecommendedCount`. Yüzde = `100 × sayı / totalCount`, iki ondalık, HALF_UP, **0–100 ölçeği**; payda `totalCount`'tur (tavsiye vermeyen veya yalnız puan veren kullanıcılar paydaya girmez). `totalCount=0` ise iki yüzde de `null` (0 değil). Her yüzde bağımsız yuvarlandığından tam eşitlik durumlarında toplam 100,01 veya 99,99 olabilir (örn. 1/800 → 0,13 ve 99,88).
  - Boş oyun (bilinmeyen UUID dahil): tüm sayılar 0, `averageRating=null`, 10 sıfırlı kova, yüzdeler `null`; HTTP 200, Game kataloğu çağrılmaz ve oyun varlığı doğrulanmaz (REV-08 ile aynı politika).
#### Hata Durumları
400 geçersiz UUID; 401 kimlik yok/geçersiz veya servis token'ı; 403 izinli rol yok; 405 desteklenmeyen metot; 500 beklenmeyen hata. `Cache-Control: private, no-store`.
#### Bağlantı
`ReviewStatisticsController → ReviewStatisticsService → ReviewStatisticsRepository`. Tek salt okunur transaction/4 saniye ve **tek SQL ifadesi**: bağımsız skaler alt sorgular tek snapshot'tan okur; dağılım `generate_series(1,10)` ile tamamlanır. Oyun başına/kova başına ayrı sorgu (N+1) yoktur; yeni tablo, kalıcı sayaç, materialized view veya migration eklenmedi (V57 yalnız REV-13 kotasıdır). Mevcut `ix_game_ratings_game_id` ve `ix_game_recommendations_game_id` kullanılır (disposable PostgreSQL'de 10.000 puan + 4.000 tavsiye + 2.000 inceleme için ~3,8 ms, sıcak yerel ölçüm; üretim SLA'sı değildir). Dış servis çağrısı yoktur.
- Davranış: Puan PUT güncellemesi kullanıcının kovasını taşır, sayıyı artırmaz; aynı değerin tekrarı değişiklik üretmez. Tavsiye değişikliği iki sayıyı tutarlı kaydırır. Metin silme yalnız `activeCount`'u düşürür; puan/tavsiye korunur. Hesap silme kullanıcının puan, tavsiye ve metnini aynı mevcut transaction'da kaldırdığından sonraki okuma doğru değerleri verir. Gizlenmiş/arşivlenmiş durumlar şemada yoktur; REV-15 politikası kararlaştırılana kadar `activeCount` yalnız `VISIBLE` sayar.
#### Test Durumu
UNIT/INTEGRATION — PostgreSQL 17: boş sonuç, dağılım/kova toplamı, inceleme–puan–tavsiye ayrımı, REV-08 ortalamasıyla eşitlik, yüzde yuvarlama (33,33/66,67 ve 0,13/99,88), puan/tavsiye güncellemesi, metin silme bağımsızlığı, hesap silme, 10.000 puan/tek SQL (JdbcClient spy), eşzamanlı yazıcılarla iç tutarlılık, 401/403/400/405; gerçek TCP/RS256/JWKS ile kullanıcı token'ı 200, svc+jwt ve anonim 401. Güncel kalite sonuçları için ortak doğrulama notuna bakın.

### REVIEW — Hesap verisi silme iç ucu

Durum: IMPLEMENTED
Sorumlu: Hamza
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal; Gateway'e yönlendirilmez. RS256/Auth JWKS, tam `typ=svc+jwt`,
`iss=ltz-auth` (JWT_ISSUER), tek `aud=review-service`, dolu `kid/jti`,
ham `iat`, `nbf/exp`, pozitif ve en çok 60 saniye ömür, en çok 30 saniye saat toleransı.
Yalnız `SCOPE_account:erase`; tam `sub=svc:auth-service` ve
`account_id` = yol UUID'si zorunlu. Kullanıcı token'ı (ADMIN dahil) iç uçta,
servis token'ı kullanıcı namespace'inde reddedilir. Servis rollerinden yetki türetilmez.

#### Path Parameters
- accountId: UUID, zorunlu; token'ın account_id claim'iyle eşleşmeli.

#### Request Body
Yok.

#### Response — 204
Gövde yok; veri yoksa veya tekrar çağrıda da 204. Hedef kullanıcının sayısal puanları,
metinsel incelemeleri, tavsiyeleri, verdiği beğeniler, silinen incelemelerine ait
beğeniler ve kötüye kullanım sayaçları aynı transaction içinde silinir. Başka
kullanıcıların verileri korunur. V54 silme engeli yalnız SHA-256 hesap özetiyle
17 dakika tutulur; süresi dolan kayıtlar dakikalık görevle temizlenir. Hesap kilidi
yazmaları, kota tüketimini ve silmeyi sıralar; eski token ile yeniden veri yazma 403 olur.

#### Hata Durumları
- 400: Geçersiz yol UUID'si.
- 401: Kimlik yok, kullanıcı token'ı, geçersiz imza/issuer/audience/tür/süre veya eksik token claim'i.
- 403: Silme kapsamı yok, çağıran Auth değil veya account_id eksik/yoldaki hesaptan farklı.
- 500: Beklenmeyen sunucu hatası; silme onayı değildir.

#### Bağlantı
Frontend: Yok. Gateway route'u eklenmedi.
Diğer mikroservisler: Auth mevcut REVIEW_SERVICE_URL üzerinden RestClient ile doğrudan çağırır.
Auth yalnız 200/204'ü onaylar; bu uç gövdesiz 204 kullanır. Yeni ENV yok.
Karar ve kanıtlar: [Review Auth entegrasyon raporu](../docs-review/REVIEW_AUTH_INTEGRATION_REPORT.md),
[Review kararları](../docs-review/REVIEW_SERVICE_DECISIONS.md).

#### Test Durumu
UNIT + INTEGRATION — AccountErasureTest, ServiceTokenDecoderConfigurationTest,
AuthIssuedTokenIntegrationTest ve ilgili yarış testleri. Son Review doğrulaması:
153 test, 0 failure/error/skipped; Maven clean verify ve merkezi coverage PASS.
Auth'un gerçek token üreticisi/HTTP silme adaptörü geçici test anahtarıyla gerçek
Review HTTP sunucusuna karşı sınanır. Başka hesap verisi, kota temizliği, tekrar
silme ve eski token ile yeniden yazmanın reddi test edilir. Canlı Auth login ve
14 günlük silme worker'ı E2E: NOT VERIFIED.

### REVIEW — REV-12 — Game → Review toplu puan özeti iç ucu

Durum: IMPLEMENTED — Review tarafı. Auth `game-service → review-service` / `rating-summaries:read` çifti Auth'un `origin/main` dalında MEVCUT (commit bf473ed, LTZ-KER-AUTH-37; bu dalda main birleşince gelir; canlı doğrulama yapılmadı); Game tüketicisi (RestClient adaptörü) NOT IMPLEMENTED; canlı Auth/Game E2E NOT VERIFIED.
Sorumlu: Hamza.
Tüketici servisler: game-service (GAME-04/05/15). Başka servis çağıramaz.

#### Endpoint
`POST /internal/v1/games/rating-summaries`.

#### Yetkilendirme
Internal; Gateway'e yönlendirilmez. RS256/Auth JWKS, tam `typ=svc+jwt`, `iss=ltz-auth` (JWT_ISSUER), tek `aud=review-service`, dolu `kid/jti`, ham `iat`, `nbf/exp`, pozitif ve en çok 60 saniye ömür, en çok 30 saniye saat toleransı (hesap silme ucuyla aynı servis doğrulayıcısı). Yalnız `SCOPE_rating-summaries:read` ve tam `sub=svc:game-service`. Kullanıcı `at+jwt`'si (ADMIN dahil) iç uçta 401; servis token'ı `/api/v1/review/**` kullanıcı namespace'inde 401; `account:erase` token'ı bu uçta, `rating-summaries:read` token'ı silme ucunda 403. `scp` claim'i, roller veya gövdedeki servis adı yetki vermez. Kullanıcı token'ına fallback yoktur.

#### Path/Query Parameters
Yok.

#### Request Body
application/json `{gameIds: UUID[]}` — kullanıcı toplu ucuyla aynı sözleşme: `gameIds` zorunlu; ham dizi en fazla 50 eleman, her eleman null olmayan UUID; sınır tekilleştirmeden önce uygulanır; boş dizi geçerli; tekrarlar ilk görülme sırasıyla tekilleştirilir. Gövde en fazla 64 KiB (chunked dahil).

#### Response
200 `{items:[{gameId,averageRating,ratingCount}]}` — `POST /api/v1/review/games/rating-summaries` ile birebir aynı alanlar, sıra ve hesap: yalnız istenen benzersiz oyunlar, ilk görülme sırasıyla; ortalama iki ondalık HALF_UP; `ratingCount` benzersiz puan veren kullanıcı sayısı. Puan verilmemiş **veya Review'ın hiç bilmediği** oyun için `averageRating=null`, `ratingCount=0` (404 değildir; katalog varlığı doğrulanmaz, sahibi Game'dir). `Cache-Control: private, no-store`.

#### Hata Durumları
400 eksik/null/51+ dizi, null/geçersiz UUID, yanlış JSON türü, bozuk gövde (ProblemDetail); 401 kimlik yok/geçersiz, kullanıcı token'ı, yanlış `aud`/`typ`/imza/süre, `svc:` öneki olmayan `sub`; 403 `rating-summaries:read` kapsamı yok veya `sub` tam `svc:game-service` değil; 405/403 diğer HTTP metotları ve kardeş iç yollar (varsayılan `denyAll`); 413 gövde limiti; 500 beklenmeyen hata. Sonuç 404 veya kısmi hata listesi değildir.

#### Bağlantı
`InternalRatingSummaryController → RatingSummaryService → RatingSummaryRepository` — kullanıcı toplu ucuyla aynı servis ve tek parametreli IN/GROUP BY SQL'i (tek salt okunur transaction, 4 saniye, oyun başına SQL yok, boş listede SQL yok). Yeni tablo, migration, ENV ve bağımlılık yoktur. Güvenlik zinciri `AccountErasureSecurityConfiguration` içinde: `/internal/**` → servis token çözücüsü (`serviceJwtDecoder`), `POST /internal/v1/games/rating-summaries` → `SCOPE_rating-summaries:read`.
- Game tüketimi için gerekenler (Review'ın sağlamadığı kısımlar): (1) Auth'ta `ltz.auth.service-clients.clients.game-service.targets.review-service=rating-summaries:read` çifti Auth `origin/main`'de mevcuttur (bf473ed) — [Auth talebi ve cevabı](../docs-review/request/auth-review-integration.md); Game'in istemci secret'ı (`AUTH_GAME_SERVICE_CLIENT_SECRET`) ve dağıtımı ENV onayı gerektirir; (2) Game'in `POST /internal/v1/service-tokens` ile (`audience=review-service`) kısa ömürlü token alıp bellekte tutması, süresi dolmadan yenilemesi; (3) bounded connect/read timeout ve sınırlı retry (401/403'te retry yok); (4) Review erişilemezken puanı 0 göstermemek — erişilemeyen veri ile doğrulanmış `null/0` ayrılmalı.
- Sınır: Bu uç yalnız en çok 50 oyunluk bir sayfayı puanla zenginleştirir. `minRating` filtresi veya `sort=RATING` sıralaması yalnız getirilmiş sayfaya uygulanırsa yanlıştır; global filtre/sıralama için Game'in puan projeksiyonu ve aynı yoldaki imleçli `GET` dışa aktarma ucu kullanılır (sonraki kayıt, [Game talebi §14.4](../docs-review/request/game-review-integration.md)).
- Güncellik: Sonuç her çağrıda canlı `game_ratings` satırlarından okunur; Review tarafında cache yoktur. Hesap silme puanı aynı transaction'da kaldırdığından sonraki okuma doğru değeri verir. Game cache kullanırsa tazelik gecikmesini kendi belgelemelidir.
#### Test Durumu
UNIT/INTEGRATION — `InternalRatingSummaryTest` (18 test, DB'siz gerçek imza/JWKS/güvenlik zinciri; Auth'un gerçek `ServiceClientTokenIssuer`'ı geçici dizine derlenip `game-service → review-service / rating-summaries:read` token'ı üretilerek sınanır; yanlış istemci/kapsam/audience, kullanıcı token'ı, erişim yayılımı, zaman claim'leri, 413, 400 ve diğer metot/yol reddi) + `ReviewHttpIntegrationTest` (gerçek TCP/RS256/JWKS/PostgreSQL ile olumlu ve olumsuz akış). Review modülü 174/174 test PASS (failure/error/skipped 0/0/0), Maven clean verify + coverage-policy PASS, Checkstyle/PMD yeni ihlal 0. Canlı Auth token'ı ve gerçek Game çağrısı: NOT VERIFIED.

### REVIEW — REV-12 — Game → Review puan dışa aktarma iç ucu (imleçli)

Durum: IMPLEMENTED — Review tarafı. Auth `game-service → review-service` / `rating-summaries:read` çifti Auth'un `origin/main` dalında MEVCUT (commit bf473ed, LTZ-KER-AUTH-37; bu dalda main birleşince gelir; canlı doğrulama yapılmadı); Game projeksiyonu/tüketicisi NOT IMPLEMENTED; canlı E2E NOT VERIFIED.
Sorumlu: Hamza.
Tüketici servisler: game-service (GAME-04/05: LTZ puanına göre filtre ve sıralama için puan projeksiyonu). Başka servis çağıramaz.

#### Endpoint
`GET /internal/v1/games/rating-summaries?after={uuid}&limit={n}`.

#### Yetkilendirme
Toplu iç uçla (`POST` aynı yol) birebir aynı: Internal, Gateway'e yönlendirilmez; `typ=svc+jwt`, `iss=ltz-auth`, tek `aud=review-service`, ≤60 sn ömür, yalnız `SCOPE_rating-summaries:read` ve tam `sub=svc:game-service`. Kullanıcı token'ı 401; başka kapsam/çağıran 403.

#### Path/Query Parameters
`after`: isteğe bağlı kanonik UUID, **dışlayıcı** imleç (yalnız `gameId > after`); yoksa baştan. `limit`: tamsayı 1–500, varsayılan 200. Geçersiz değer 400.

#### Request Body
Yok.

#### Response
200 `{items:[{gameId,averageRating,ratingCount}], nextAfter}`. `items` yalnız **en az bir puanı olan** oyunları `gameId` artan sırada içerir (UUID'nin küçük harf onaltılık metin sırası PostgreSQL `uuid` sırasıyla aynıdır). Alan anlamı ve hesap toplu uçla birebir aynıdır (iki ondalık HALF_UP, benzersiz kullanıcı sayısı). `nextAfter`: sonraki sayfanın `after` değeri; **null ise son sayfadır**. Listede olmayan oyun = puansız (`null/0`). `Cache-Control: private, no-store`.
- **Tarama protokolü (Game için):** `nextAfter` null olana kadar sayfaları sırayla çek; satırları upsert et. Tarama **hatasız tamamlanırsa** görülmeyen projeksiyon satırlarını puansız (`null/0`) yap — son puanı hesap silmeyle kalkan oyun listede görünmez. Tarama yarıda kesilirse hiçbir satırı sıfırlama.
- **Tutarlılık:** Her sayfa kendi tek-SQL snapshot'ıdır; bir oyunun ortalaması ve sayısı daima aynı snapshot'tandır. Sayfalar arasında puan eklenir/silinirse imlecin gerisindeki değişiklik bir sonraki taramaya kalır; gerçek zamanlı tazelik garantisi yoktur, tazelik sınırı Game'in tarama periyodudur.

#### Hata Durumları
400 geçersiz `after`/`limit`; 401 kimlik yok/geçersiz, kullanıcı token'ı, yanlış aud/typ/imza/süre; 403 kapsam yok veya sub `svc:game-service` değil; 500 beklenmeyen hata. Diğer metotlar/yollar varsayılan `denyAll` (403).

#### Bağlantı
`InternalRatingSummaryController → RatingSummaryService.page → RatingSummaryRepository.findPage`. Tek parametreli `GROUP BY game_id ORDER BY game_id LIMIT limit+1` SQL'i (fazladan satır `nextAfter` kararı içindir), tek salt okunur transaction/4 sn; `game_ratings.game_id` indeksi mevcut, migration/ENV/bağımlılık yok. Sorgu planı bu çalışmada ölçülmedi (EXPLAIN yok); sayfa başı en çok 500 grup okunur.

#### Test Durumu
UNIT/INTEGRATION — InternalRatingSummaryTest (imleç/limit varsayılanı, 400 sınırları, kimlik/kapsam/sub reddi), RatingSummaryServiceTest (nextAfter yalnız fazla satır varsa) ve ReviewHttpIntegrationTest (gerçek TCP/RS256/JWKS/PostgreSQL: tüm tabloyu limit=2 ile sayfalar, sıra/tekillik/değer/POST ile eşitlik, uç dışı imleç, 400/401/403). Review modülü 174/174 PASS; Maven clean verify + coverage-policy PASS; Checkstyle/PMD yeni ihlal 0. Canlı Auth/Game: NOT VERIFIED.

### REVIEW — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır. Game koordinatörü varsayılan **KAPALI** olduğundan (`ltz.game.identity.coordination.enabled=false`) bu uçlar canlı akışta çağrılmaz; gerçek Auth + Game + katılımcılar ortak kabulü ve dağıtım **NOT VERIFIED**.
Sorumlu: Hamza
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=review-service` (tek hedef), `jti`, `iat`, ömür ≤ 60 sn, `sub=svc:game-service` (tam eşleşme). Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`; bir uç başka ucun kapsamını kabul etmez. Kullanıcı JWT'si, `ADMIN` rolü, başka servis token'ı ve `game-references:read` erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir; tüm denemelerde aynıdır).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }` (kaynak ≠ hedef; bilinmeyen alan reddedilir).
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "review-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`. Aynı operationId + aynı gövde aynı sonucu verir.
finalize: `{ ..., "state": "COMMITTED | ABORTED" }`; aynı karar tekrarında 200 (idempotent). ABORTED, prepare hiç gelmemiş olsa da kabul edilir ve terminal kayıt (tombstone) yazar.
status: operasyon durumu, karar sürümü ve kaydedilmiş referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION`
- 401: eksik, geçersiz ya da süresi geçmiş token
- 403: yanlış subject/audience/type/kapsam
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST` (REJECTED kaydı saklanır, engel bırakılmaz), `GAME_IDENTITY_OPERATION_IN_PROGRESS`, `GAME_IDENTITY_OPERATION_CONFLICT`, `GAME_IDENTITY_DECISION_CONFLICT`
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE`
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → review-service (doğrudan RestClient). Karar kaybolursa Review, zamanlanmış işçiyle Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular (`game-identity:decision:read`, `aud=game-service`); karar doğrulanmadan engel kalkmaz.
Sayılan ilişkiler: `game_ratings`, `reviews` (soft-DELETED dahil), `game_recommendations` (tüm durumlar).
Yazma engeli: `RatingWriter`, `RecommendationWriter`, `ReviewWriter` yazımı aynı transaction içinde advisory kilidiyle denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. Silme/hesap silme yolları engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V197; kullanıcı onaylı numara).
ENV: yeni değişken yok (mevcut `AUTH_REVIEW_SERVICE_CLIENT_SECRET`). Çözücü işçi: `ltz.review.game-identity.resolver.*`.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest` (17), `GameIdentityDecisionClientTest` (3). Modül `-Pci verify` izole PostgreSQL ile geçti (258 test, Checkstyle yeni ihlal 0, kapsam kapısı). Gerçek Auth + Game + katılımcı ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.

## SOCIAL

Sorumlu: Umut · Gateway: `/api/v1/social/**` · Görevler: SOC-

Ortak kurallar (aşağıdaki altı uç için, görev LTZ-UMT-SOC-01 / SOC-01..SOC-06):
- `/api/v1/social/**` uçları `Authorization: Bearer <access token>` (kullanıcı token'ı, `typ=at+jwt`) ister (Gateway tarayıcı çerezini Bearer'a çevirir). `/internal/**` uçları ise yalnız Auth'un imzaladığı servis token'ını (`typ=svc+jwt`) kabul eder; iki token türü birbirinin yerine geçmez. Token servis tarafında Auth'un JWKS anahtarıyla yeniden doğrulanır (RS256, `iss`, `aud`, `typ=at+jwt`, `exp`). `userId` yalnız token'ın `sub` alanından alınır; gövde/başlıktaki kimlik (`senderId`, `X-User-Id` vb.) güvenilmez: gövdedeki bilinmeyen alan `400`, başlıklar yok sayılır.
- Kimliksiz veya geçersiz token `401 UNAUTHENTICATED`; tanımsız yol `401/403`. Hata gövdesi `ProblemDetail` + `code` alanıdır; doğrulama hatalarında `errors: [{field, code}]` döner, gönderilen değer geri yansıtılmaz.
- İstek gövdesi en fazla 8 KB'tır; aşan istek `413 PAYLOAD_TOO_LARGE`.
- İstek kaynağı (`FriendRequest`) tek tip yanıt döner:
  ```json
  {
    "id": "UUID",
    "senderId": "UUID",
    "receiverId": "UUID",
    "status": "PENDING | ACCEPTED | REJECTED | CANCELLED",
    "createdAt": "ISO-8601 (UTC)",
    "respondedAt": "ISO-8601 (UTC) veya null"
  }
  ```
- Durum makinesi: `PENDING → ACCEPTED | REJECTED | CANCELLED`; yanıtlanmış istek değişmez (`409 FRIEND_REQUEST_NOT_PENDING`). Bir isteğe yalnız tarafları dokunabilir; isteğin var olup olmadığı ve kime ait olduğu sızdırılmasın diye "yok" ve "senin değil" aynı `404 FRIEND_REQUEST_NOT_FOUND` ile döner.
- Liste uçları keyset sayfalama kullanır: `limit` (1–50, varsayılan 20), `cursor` (opak; önceki yanıttaki `nextCursor` aynen gönderilir). Sıralama `createdAt` azalan, eşitlikte `id` azalan. Yanıt: `{ "items": [FriendRequest], "nextCursor": "string veya null" }`.
- Kullanıcıların varlığı bu serviste doğrulanmaz (user-service ucu henüz yok — **PENDING**); `receiverId` yalnız UUID olarak saklanır. Aralarında engel olan kullanıcılara istek gönderilemez (SOC-09): engelleyen `409 USER_BLOCKED`, engellenen `403 FRIEND_REQUEST_NOT_ALLOWED` alır (engelin varlığı ayrıca belirtilmez).

### SOCIAL — Arkadaşlık isteği gönder (SOC-01)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/friend-requests

#### Yetkilendirme
Authenticated (gönderen = token sahibi)

#### Request Body
```json
{
  "receiverId": "UUID, zorunlu"
}
```

#### Response — 201
`FriendRequest` (`status: PENDING`, `respondedAt: null`).

#### Hata Durumları
- 400: `receiverId` eksik/biçimsiz (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); kendine istek (`CANNOT_REQUEST_SELF`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 403: Alıcı sizi engellemiş (`FRIEND_REQUEST_NOT_ALLOWED`; engelin varlığı ayrıca belirtilmez)
- 409: Siz o kullanıcıyı engellediniz (`USER_BLOCKED`, önce engeli kaldırın); Zaten arkadaş (`ALREADY_FRIENDS`); aynı kişiye bekleyen istek var (`FRIEND_REQUEST_ALREADY_PENDING`); karşı taraf zaten istek göndermiş (`INCOMING_FRIEND_REQUEST_PENDING`, önce o isteği yanıtlayın)
- 413: İstek gövdesi çok büyük
- 429: Bekleyen giden istek sınırı doldu (`TOO_MANY_PENDING_REQUESTS`; varsayılan 100)
- 500: Beklenmeyen sunucu hatası

Aynı kullanıcı çifti arasında yönden bağımsız en fazla bir bekleyen istek olabilir; bu kural veritabanında kısmi tekil indeksle de zorlanır (eşzamanlı istekte kaybeden `409` alır). Reddedilen/iptal edilen istekten sonra yeniden istek gönderilebilir.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Arkadaşlık isteğini kabul et (SOC-02)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/friend-requests/{requestId}/accept

#### Yetkilendirme
Owner (yalnız isteğin alıcısı)

#### Path Parameters
- requestId: UUID, zorunlu

#### Response — 200
`FriendRequest` (`status: ACCEPTED`, `respondedAt` dolu). Aynı işlemde karşılıklı arkadaşlık kaydı oluşur (çift başına tek satır).

#### Hata Durumları
- 400: Geçersiz `requestId` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: İstek yok veya çağıran alıcı değil (`FRIEND_REQUEST_NOT_FOUND`)
- 409: İstek zaten yanıtlanmış/iptal edilmiş (`FRIEND_REQUEST_NOT_PENDING`); eşzamanlı değişiklik (`CONCURRENT_MODIFICATION`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/{requestId}/accept

Diğer mikroservisler:
`FriendshipChanged` (`change: ADDED`) olayı outbox'a yazılır ve user-service'e iletilir (bkz. "Giden olay sözleşmeleri"). Bildirim (SOC-13) — **PENDING** (notification-service alıcı ucu yok).

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Arkadaşlık isteğini reddet (SOC-03)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/friend-requests/{requestId}/reject

#### Yetkilendirme
Owner (yalnız isteğin alıcısı)

#### Path Parameters
- requestId: UUID, zorunlu

#### Response — 200
`FriendRequest` (`status: REJECTED`, `respondedAt` dolu). Arkadaşlık oluşmaz.

#### Hata Durumları
- 400: Geçersiz `requestId`
- 401: Kimlik yok/geçersiz
- 404: İstek yok veya çağıran alıcı değil (`FRIEND_REQUEST_NOT_FOUND`)
- 409: `FRIEND_REQUEST_NOT_PENDING`; `CONCURRENT_MODIFICATION`
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/{requestId}/reject

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Arkadaşlık isteğini iptal et (SOC-04)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/friend-requests/{requestId}/cancel

#### Yetkilendirme
Owner (yalnız isteği gönderen)

#### Path Parameters
- requestId: UUID, zorunlu

#### Response — 200
`FriendRequest` (`status: CANCELLED`, `respondedAt` dolu). Yalnız henüz yanıtlanmamış istek iptal edilebilir.

#### Hata Durumları
- 400: Geçersiz `requestId`
- 401: Kimlik yok/geçersiz
- 404: İstek yok veya çağıran gönderen değil (`FRIEND_REQUEST_NOT_FOUND`)
- 409: İstek zaten kabul/red edilmiş ya da iptal edilmiş (`FRIEND_REQUEST_NOT_PENDING`); `CONCURRENT_MODIFICATION`
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/{requestId}/cancel

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Gelen bekleyen istekler (SOC-05)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/friend-requests/incoming

#### Yetkilendirme
Authenticated (yalnız token sahibine gelen istekler döner)

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor`

#### Response — 200
`{ "items": [FriendRequest], "nextCursor": "string | null" }` — yalnız `PENDING` istekler, en yeniden eskiye.

#### Hata Durumları
- 400: Sınır dışı `limit` (`INVALID_PAGE_SIZE`), bozuk `cursor` (`INVALID_CURSOR`)
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/incoming

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Gönderilen bekleyen istekler (SOC-06)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/friend-requests/outgoing

#### Yetkilendirme
Authenticated (yalnız token sahibinin gönderdiği istekler döner)

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor`

#### Response — 200
`{ "items": [FriendRequest], "nextCursor": "string | null" }` — yalnız `PENDING` istekler, en yeniden eskiye.

#### Hata Durumları
- 400: Sınır dışı `limit` (`INVALID_PAGE_SIZE`), bozuk `cursor` (`INVALID_CURSOR`)
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/outgoing

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL ile; social-service 218 test PASS)

### SOCIAL — Bir kullanıcıyla ilişki durumu

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
```text
GET /api/v1/social/relationships/{userId}
```

#### Yetkilendirme
Authenticated (yalnız token sahibinin ilişkisi döner; başkaları arasındaki ilişki sorulamaz)

#### Path Parameters
- userId: UUID

#### Response — 200
```json
{
  "userId": "UUID",
  "status": "SELF | FRIEND | REQUEST_SENT | REQUEST_RECEIVED | BLOCKED | NONE",
  "requestId": "UUID veya null"
}
```
`requestId` yalnız bekleyen istek varsa doludur. `BLOCKED` yalnız token sahibinin koyduğu engelde döner; karşı tarafın
engeli sızdırılmaz (`NONE` görünür). Kullanıcının varlığı doğrulanmaz: bilinmeyen kimlik `NONE` döner.

#### Hata Durumları
- 400: `userId` UUID değil
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/relationships/{userId} (oyuncu profili sayfası)

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; RelationshipControllerTest 5 test PASS)

### SOCIAL — Arkadaş listesi (SOC-07)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/friends

#### Yetkilendirme
Authenticated (yalnız token sahibinin kendi arkadaşları döner)

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor`

#### Response — 200
```json
{
  "items": [
    { "friendId": "UUID", "since": "ISO-8601 (UTC) — arkadaşlığın başlangıcı" }
  ],
  "nextCursor": "string veya null"
}
```
En yeni arkadaşlıktan eskiye sıralıdır. Yalnız kimlik döner; ad/avatar gibi profil bilgisi user-service'tedir. Başkasının listesi için `GET /api/v1/social/users/{userId}/friends` (SOC-12) kullanılır.

#### Hata Durumları
- 400: Sınır dışı `limit` (`INVALID_PAGE_SIZE`), bozuk `cursor` (`INVALID_CURSOR`)
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friends

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Arkadaşlıktan çıkar (SOC-08)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/social/friends/{friendId}

#### Yetkilendirme
Owner (yalnız arkadaşlığın iki tarafından biri; işlem token sahibi ile `friendId` çiftine bağlıdır)

#### Path Parameters
- friendId: UUID, zorunlu

#### Response — 204
Gövde yok. Arkadaşlık kaydı silinir; iki tarafın listesinden de düşer. İstek geçmişi korunur; sonrasında yeniden istek gönderilebilir.

#### Hata Durumları
- 400: Geçersiz `friendId` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: Kullanıcıyla arkadaş değil, ya da kendisi (`FRIENDSHIP_NOT_FOUND`). Başkalarının arkadaşlığı bu uçla etkilenemez.
- 500: Beklenmeyen sunucu hatası

Eşzamanlı iki çıkarma isteğinden yalnız biri `204`, diğeri `404` alır.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friends/{friendId}

Diğer mikroservisler:
`FriendshipChanged` (`change: REMOVED`) olayı outbox'a yazılır ve user-service'e iletilir, bkz. "Giden olay sözleşmeleri".

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Davet kodumu getir (SOC-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/invite-code

#### Yetkilendirme
Authenticated (yalnız token sahibinin kendi kodu)

#### Response — 200
```json
{
  "code": "10 karakter, Crockford base32 (0-9 A-Z, I L O U yok)",
  "createdAt": "ISO-8601 (UTC)",
  "expiresAt": "ISO-8601 (UTC)",
  "maxUses": "int — bu kodla en fazla kaç istek oluşturulabilir",
  "usedCount": "int"
}
```

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: Etkin ve kullanılabilir kod yok (hiç yok, iptal edilmiş, süresi dolmuş ya da kullanım hakkı bitmiş) (`INVITE_CODE_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/invite-code

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Davet kodu üret (SOC-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/invite-code

#### Yetkilendirme
Authenticated

#### Response — 201 / 200
Yanıt gövdesi "Davet kodumu getir" ile aynıdır. Etkin ve kullanılabilir kod varsa **200** ile o döner (idempotent); yoksa (hiç yok, süresi dolmuş, kullanım hakkı bitmiş) eski kod iptal edilip yenisi üretilir ve **201** döner. Kullanıcının aynı anda en fazla bir etkin kodu vardır; eşzamanlı çağrılar aynı kodu görür.

Kod `SecureRandom` ile üretilir (50 bit), varsayılan geçerlilik 30 gün ve en fazla 50 kullanım (`ltz.social.invite-codes.*`).

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/invite-code

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Davet kodumu iptal et (SOC-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/social/invite-code

#### Yetkilendirme
Authenticated (yalnız token sahibinin kendi kodu)

#### Response — 204
Gövde yok. Etkin kod iptal edilir; kod yoksa da `204` döner (idempotent). İptal edilen kod bir daha kullanılamaz; yeni kod için `POST` çağrılır.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 409: Aynı anda yapılan bir kullanımla çakıştı (`CONCURRENT_MODIFICATION`); istek tekrarlanabilir
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/invite-code

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Davet koduyla arkadaşlık isteği gönder (SOC-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/friend-requests/by-code

#### Yetkilendirme
Authenticated (gönderen = token sahibi; alıcı = kodun sahibi)

#### Request Body
```json
{
  "code": "string, zorunlu, en fazla 32 karakter; büyük/küçük harf, boşluk ve tire fark etmez"
}
```

#### Response — 201
`FriendRequest` (`status: PENDING`) — "Arkadaşlık isteği gönder" ile aynı kayıt ve aynı kurallar. Kullanım sayacı yalnız istek gerçekten oluştuğunda artar; istek reddedilirse (ör. zaten arkadaş) işlem geri alınır.

#### Hata Durumları
- 400: `code` boş/çok uzun (`VALIDATION_FAILED`); kendi kodu (`CANNOT_REQUEST_SELF`)
- 401: Kimlik yok/geçersiz
- 404: Kod bilinmiyor, biçimsiz, iptal edilmiş, süresi dolmuş veya kullanım hakkı bitmiş — **hepsi aynı yanıt** (`INVITE_CODE_NOT_FOUND`, kodun varlığı sızdırılmaz)
- 403: Kod sahibi sizi engellemiş (`FRIEND_REQUEST_NOT_ALLOWED`)
- 409: Siz kod sahibini engellediniz (`USER_BLOCKED`); Zaten arkadaş (`ALREADY_FRIENDS`); bekleyen istek var (`FRIEND_REQUEST_ALREADY_PENDING`, `INCOMING_FRIEND_REQUEST_PENDING`)
- 413: İstek gövdesi çok büyük
- 429: Bekleyen giden istek sınırı doldu (`TOO_MANY_PENDING_REQUESTS`)
- 500: Beklenmeyen sunucu hatası

Engelleme kuralı (SOC-09) normal istek ucuyla aynı yerde (`FriendRequestService.send`) uygulandığı için bu akışı da kapsar; engel varsa kullanım sayacı artmaz.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/friend-requests/by-code

Diğer mikroservisler:
`FriendRequestSent` olayı outbox'a yazılır — teslim **PENDING**.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Kullanıcıyı engelle (SOC-09)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/social/blocks

#### Yetkilendirme
Authenticated (engelleyen = token sahibi)

#### Request Body
```json
{
  "blockedUserId": "UUID, zorunlu"
}
```

#### Response — 201 / 200
```json
{ "blockedUserId": "UUID", "createdAt": "ISO-8601 (UTC)" }
```
Yeni engelde **201**, zaten engelliyse **200** (idempotent; yan etki ve olay tekrarlanmaz).

Engel yönlüdür ama kısıtlama **iki yönde** uygulanır. Engellenince aynı işlemde:
- Aralarındaki bekleyen istekler kapanır: engelleyenin gönderdiği `CANCELLED`, engellenenden gelen `REJECTED` olur.
- Arkadaşlık varsa biter (`FriendshipChanged` `REMOVED` olayı yazılır).
- `UserBlocked` olayı yazılır. Engellenen kullanıcıya bildirim gitmez.

Sonrasında: engelleyen o kişiye istek gönderemez (`409 USER_BLOCKED`, önce engeli kaldırmalı); engellenen, engelleyene istek gönderemez (`403 FRIEND_REQUEST_NOT_ALLOWED` — engelin varlığı ayrıca belirtilmez); aynı kurallar davet koduyla istek akışı için de geçerlidir. Engellenen, engelleyenin arkadaş listesini göremez (SOC-12). Engel ile eşzamanlı istek/kabul işlemleri çift kilidiyle sıralanır; engel konduktan sonra aralarında bekleyen istek ya da arkadaşlık kalamaz.

#### Hata Durumları
- 400: `blockedUserId` eksik/biçimsiz (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); kendini engelleme (`CANNOT_BLOCK_SELF`)
- 401: Kimlik yok/geçersiz
- 413: İstek gövdesi çok büyük
- 500: Beklenmeyen sunucu hatası

Kullanıcının varlığı doğrulanmaz (user-service ucu yok — **PENDING**).

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/blocks

Diğer mikroservisler:
`UserBlocked` olayı outbox'a yazılır ve community-service ile user-service'e iletilir (bkz. "Giden olay sözleşmeleri"); notification teslimi **PENDING**. messaging/lfp engeli olayla değil sorguyla öğrenir: bkz. "Engel sorgusu".

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Engeli kaldır (SOC-10)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/social/blocks/{blockedUserId}

#### Yetkilendirme
Owner (yalnız engeli koyan; yön önemlidir — engellenen kişi kendisini engelleyenin engelini kaldıramaz)

#### Path Parameters
- blockedUserId: UUID, zorunlu

#### Response — 204
Gövde yok. Engel silinir ve `UserUnblocked` olayı yazılır. Karşı tarafın kendi koyduğu engel (varsa) sürer. Biten arkadaşlık ve kapanan istekler geri gelmez; yeniden istek gönderilebilir.

#### Hata Durumları
- 400: Geçersiz `blockedUserId` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: Bu kullanıcıyı engellememişsiniz (`BLOCK_NOT_FOUND`); ikinci kaldırma da `404`
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/blocks/{blockedUserId}

Diğer mikroservisler:
`UserUnblocked` olayı outbox'a yazılır ve community-service ile user-service'e iletilir.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Engellenen kullanıcılar (SOC-11)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/blocks

#### Yetkilendirme
Authenticated (yalnız token sahibinin kendi koyduğu engeller; kimin kimi engellediği başkasına gösterilmez)

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor`

#### Response — 200
```json
{
  "items": [ { "blockedUserId": "UUID", "createdAt": "ISO-8601 (UTC)" } ],
  "nextCursor": "string veya null"
}
```
En yeni engelden eskiye sıralıdır. Yalnız kimlik döner; ad/avatar user-service'tedir.

#### Hata Durumları
- 400: Sınır dışı `limit` (`INVALID_PAGE_SIZE`), bozuk `cursor` (`INVALID_CURSOR`)
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/blocks

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 218 test PASS)

### SOCIAL — Başka kullanıcının arkadaş listesi (SOC-12)

Durum: IMPLEMENTED (gizlilik tercihi user-service'ten okunur; gerçek servislerle doğrulandı 2026-11-09)
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/social/users/{userId}/friends

#### Yetkilendirme
Authenticated + görünürlük kuralı (aşağıda). `userId` token sahibi ise kendi listesidir ve her zaman görünür.

#### Path Parameters
- userId: UUID, zorunlu — listesi istenen kullanıcı

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel

#### Response — 200
`GET /friends` ile aynı gövde (`items: [{ friendId, since }]`, `nextCursor`).

Görünürlük user-service'in `privacy_settings.friends_visibility` tercihiyle belirlenir (Social bu tercihi saklamaz):
- **Kendi listesi:** her zaman görünür, tercih sorulmaz.
- **Aralarında (herhangi bir yönde) engel varsa:** görünmez.
- Aksi halde tercih: `PUBLIC` → giriş yapmış herkes; `FRIENDS` → yalnız arkadaşlar; `PRIVATE` → kimse.
- Tercih okunamazsa (user-service ulaşılamaz / uç yok): **fail-closed**, `PRIVATE` sayılır.

#### Hata Durumları
- 400: Geçersiz `userId`, sınır dışı `limit`, bozuk `cursor`
- 401: Kimlik yok/geçersiz
- 403: Liste bu kullanıcıya görünür değil (`FRIENDS_LIST_NOT_VISIBLE`). Engel, gizlilik tercihi ve olmayan kullanıcı **aynı yanıtı** verir (hiçbiri sızdırılmaz).
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/social/users/{userId}/friends

Diğer mikroservisler:
Tercih user-service'in iç gizlilik kararı ucundan okunur (`UserPrivacyClient`, `ltz.social.privacy.adapter=user`, varsayılan): `POST ${USER_SERVICE_URL}/internal/v1/privacy/decisions` gövdesi `{ "field": "FRIENDS_LIST", "ownerIds": [userId] }`, Auth'tan alınan `aud=user-service`, `scope=privacy:read` servis token'ıyla. Yalnız sahibin `setting` değeri kullanılır; `viewerId` gönderilmez, arkadaşlık ve engel kararı Social'ın kendi verisiyle verilir (user-service yansıması olay gecikmesiyle geride kalabilir). Servis kimliği yoksa (`AUTH_SOCIAL_SERVICE_CLIENT_SECRET` boş), token alınamazsa, hata yanıtında ya da karar eksik/tanımsızsa fail-closed `PRIVATE`. `unavailable` adaptörü (her zaman gizli) yapılandırmayla seçilebilir.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 238 test PASS; `UserPrivacyClientTest` 11 test). Gerçek user-service ve Auth token'ıyla canlı: PUBLIC/PRIVATE/FRIENDS, arkadaş olunca ve arkadaşlık bitince görünürlük **PASS** (2026-11-09, `docs-social/TASK-06.md`).

### SOCIAL — Engel sorgusu (Internal, messaging/lfp → Social) (SOC-15)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: messaging-service (MSG-15), lfp-service (LFP-17)

Social, engelleme verisinin tek sahibidir; diğer servisler Social veritabanına erişmez. Messaging ve LFP, bir kullanıcı ile bir grup kullanıcı arasında engel olup olmadığını bu uçla sorar (N+1 çağrı yerine toplu).

#### Endpoint
POST /internal/v1/blocks/check

#### Yetkilendirme
Internal. Gateway'e açık **değildir** (`/internal/**` Gateway'de route edilmez). Yalnız Auth'un imzaladığı **servis token'ı** kabul edilir (`docs-auth/entegrasyon/README.md` bölüm 3):
- JWT başlığı `typ=svc+jwt`; RS256, Auth'un JWKS anahtarıyla doğrulanır.
- `iss=ltz-auth`, `aud` içinde `social-service`, `jti` zorunlu, ömür en fazla 60 sn.
- `scope` içinde `blocks:check` (eksik/farklı kapsam `403`). Silme token'ının `account:erase` kapsamı bu uca yetmez.
- `sub` **tam olarak** `svc:messaging-service` ya da `svc:lfp-service` olmalı; kapsam doğru olsa bile başka bir servis kimliği `403` alır.
- Kullanıcı token'ı (`at+jwt`) bu uçta **kabul edilmez**; servis token'ı da kullanıcı uçlarında geçmez.
- Auth tarafında iki istemci `audience: "social-service"` ile bu token'ı alabilir; gizli anahtar değişkenleri `AUTH_MESSAGING_SERVICE_CLIENT_SECRET` ve `AUTH_LFP_SERVICE_CLIENT_SECRET`.

#### Request Body
```json
{
  "userId": "UUID (zorunlu)",
  "otherUserIds": ["UUID", "... en az 1, en fazla 100"]
}
```
Tanımsız alan reddedilir.

#### Response — 200
```json
{
  "results": [
    { "userId": "UUID", "blocked": true }
  ]
}
```
- `results[].userId`, sorgulanan **diğer** kullanıcıdır; `blocked`, istekteki `userId` ile arasında **herhangi bir yönde** engel varsa `true`.
- Yinelenen kimlikler tek sonuç verir; sonuçlar ilk görülme sırasıyla döner. `userId` kendi listesinde yer alırsa `blocked=false` olur.
- Engelin yönü ve zamanı yanıtta yoktur (sızdırılmaz).

#### Hata Durumları
- 400: Eksik/boş `otherUserIds`, 100'den fazla kimlik, UUID olmayan değer, tanımsız alan (`VALIDATION_FAILED` / `MALFORMED_REQUEST`)
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `iss`/`aud`/`typ`; süresi dolmuş veya 60 sn'den uzun ömürlü; bozuk imza
- 403: Geçerli servis token'ı ama `blocks:check` kapsamı yok ya da çağıran messaging/lfp değil; bu yolda başka yöntem (GET)
- 413: Gövde 8KB sınırını aşıyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
messaging-service ve lfp-service Auth'tan `POST /internal/v1/service-tokens` ile (`audience: "social-service"`) 60 sn'lik token alıp bu ucu `${SOCIAL_SERVICE_URL}/internal/v1/blocks/check` adresinde çağırır. messaging-service istemcisi (`SocialBlockCheckClient`, LTZ-UMT-MSG-01) yazıldı ve MockRestServiceServer ile testli; lfp-service istemcisi (`SocialBlockCheckClient`, LTZ-UMT-LFP-03) aynı sözleşmeyle yazıldı (ilan listesi/detayı/iletişim). LFP için gerçek Auth token'ıyla uçtan uca çağrı **NOT VERIFIED**.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `BlocksCheckTest` 13 test: iki yön, engel kaldırma, başkasının engeli, yinelenen kimlik, 100/101 sınırı, geçersiz gövde, kimlik/kapsam/çağıran/`aud`/`iss`/`typ` ihlalleri). Gerçek Auth token'ıyla messaging-service üzerinden uçtan uca: **PASS** (2026-11-09; engel varken iki yönde `403 MESSAGING_NOT_ALLOWED`, kalkınca sohbet açılır). lfp-service istemcisi yazıldı (`SocialBlockCheckClientTest`, MockRestServiceServer); uçtan uca NOT VERIFIED.

### SOCIAL — Hesap verisi silme (Internal, Auth → Social)

Durum: IMPLEMENTED (alıcı taraf)
Sorumlu: Umut
Tüketici servisler: auth-service (hesap silme koordinasyonu, `ltz.auth.deletion.targets` içinde `social` var)

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. Gateway'e açık **değildir** (Gateway yalnız `/api/v1/**` route eder; `/internal/**` 404). Yalnız Auth'un imzaladığı **servis token'ı** kabul edilir (`docs-auth/servis-sozlesmeleri.md` §3.1):
- JWT başlığı `typ=svc+jwt`; RS256, Auth'un JWKS anahtarıyla doğrulanır.
- `iss=ltz-auth`, `aud` içinde `social-service`, `jti` zorunlu.
- `scope` içinde `account:erase` (eksik/farklı kapsam `403`).
- `sub` **tam olarak** `svc:auth-service` olmalı: silme yetkisi yalnız Auth'tadır, `svc:admin-service` gibi başka bir servis kimliği `403` alır.
- `account_id` claim'i yoldaki `{accountId}` ile **aynı** olmalı (yol UUID olarak çözülüp küçük harfle karşılaştırılır); eksik ya da başka hesap `403` verir, çalınan/yeniden oynatılan bir token başka hesabı silemez.
- Ömür en fazla 60 sn: `exp - iat ≤ 60 sn` ve `exp`, şimdiden en fazla 60 sn (+30 sn saat sapması) ileride.
- Kullanıcı token'ı (`at+jwt`) bu uçta **kabul edilmez**, servis token'ı da kullanıcı uçlarında geçmez (`typ` ve yol bazlı doğrulayıcı ayrımı).

#### Path Parameters
- accountId: UUID, zorunlu — silinecek hesap

#### Response — 204
Gövde yok. Hesaba ait tüm Social verisi tek transaction'da kalıcı olarak silinir: gönderdiği ve aldığı arkadaşlık istekleri (her durumda), arkadaşlıkları, koyduğu ve kendisine konan engeller, davet kodları ve yükünde hesabın kimliği geçen outbox olayları. **İdempotenttir:** veri yoksa, ikinci çağrıda ya da bilinmeyen hesapta da `204` döner (Auth yalnız 2xx'i "silindi" sayar). Başka kullanıcıların kendi verisi (ör. arkadaşın kendi istekleri/kodu) korunur.

#### Hata Durumları
- 400: Geçersiz `accountId` (`MALFORMED_REQUEST`)
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `iss`/`aud`/`typ`; süresi dolmuş veya 60 sn'den uzun ömürlü; `sub` `svc:` ile başlamıyor; `jti` yok; bozuk/yanlış anahtarlı imza; `alg=none`/HS256
- 403: Geçerli servis token'ı ama `account:erase` kapsamı yok; `sub` `svc:auth-service` değil; `account_id` yok ya da yoldaki hesapla aynı değil (hiçbir şey silinmez); bu yolda başka yöntem (GET/POST) ya da başka iç yol
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth, silme onaylandığında bu ucu `${SOCIAL_SERVICE_URL}/internal/v1/accounts/{accountId}` adresine RestClient ile çağırır. Auth tarafı (üretici ve adaptör) main'e alındı; gerçek Auth token'ıyla canlı silme **PASS** (2026-11-09: bekleme süresi sonunda `social` görevi `CONFIRMED`, hesaba ait tüm Social satırları silindi).

Not: Silme, "silinen hesaba sonradan istek gönderilmesi" ihtimalini ortadan kaldırmaz; kullanıcı varlık doğrulaması (user-service ucu) hâlâ **PENDING**. Social, silinen hesabın arkadaşlarına `FriendshipChanged REMOVED` olayı yazmaz (olay yükü silinen kimliği taşıyacağından); messaging gibi servisler kendi silme çağrısını Auth'tan alır.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `AccountErasureTest` 17 test, `sub` tam eşleşme ve `account_id` denetimi dahil). Gerçek Auth servis token'ıyla uçtan uca: **PASS** (2026-11-09, `docs-social/TASK-06.md`).

### SOCIAL — Arkadaş sorgusu (iç uç)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: messaging-service

#### Endpoint
POST /internal/v1/friends/check (Gateway'e kapalı)

#### Yetkilendirme
Auth servis token'ı: `aud=social-service`, `scope=blocks:check` (ilişki sorgusu kapsamı), `sub=svc:messaging-service`. Başka servis 403 alır.

#### Request Body
```json
{ "userId": "UUID", "otherUserIds": ["UUID"] }
```
`otherUserIds`: 1–100.

#### Response
**200**
```json
{ "friendIds": ["UUID"] }
```

#### Hata Durumları

- 400: Geçersiz gövde
- 401 / 403: Token yok, kapsam ya da çağıran uygun değil

#### Bağlantı
Diğer mikroservisler: `POST {SOCIAL_SERVICE_URL}/internal/v1/friends/check`

#### Test Durumu
INTEGRATION (`FriendsCheckTest`).

### SOCIAL — Giden olay sözleşmeleri (SOC-13, teslim kısmen)

Durum: IMPLEMENTED (engel → community ve user, arkadaşlık değişikliği → user, istek ve kabul → notification; relay varsayılan kapalı)
Sorumlu: Umut
Tüketici servisler: notification-service, recommendation-service, community-service, user-service (messaging ve lfp olay tüketmez; engeli `blocks/check` ile senkron sorar)

Bunlar Social'in **yayımladığı** olay sözleşmeleridir; tüketici servislerin kaydı kendi başlıkları altında açılır. Olaylar iş verisiyle aynı transaction'da `outbox_events` tablosuna yazılır (olay kaybı ve hayalet olay yoktur) ve en az bir kez teslim edilir; tüketici `eventId` ile tekilleştirir.

Zarf (docs/architecture.md §6.2): `eventId`, `eventType`, `eventVersion`, `occurredAt` (UTC), `producer: "social-service"`, `aggregateId`, `payload`. Yük yalnız kimlik/enum taşır; ad, e-posta, mesaj gibi kişisel veri yoktur.

| Olay | Ne zaman | `payload` | Tüketici |
| --- | --- | --- | --- |
| `FriendRequestSent` v1 | Yeni istek oluştu (normal ya da kodla) | `requestId`, `senderId`, `receiverId` | notification (alıcıya bildirim) |
| `FriendRequestAccepted` v1 | İstek kabul edildi | `requestId`, `senderId`, `receiverId` | notification (isteği gönderene bildirim) |
| `FriendshipChanged` v1 | Arkadaşlık kuruldu / bitti | `userLowId`, `userHighId`, `change` (`ADDED` \| `REMOVED`) | recommendation (arkadaş önerisi), user (yansıma); messaging tüketmez (sohbet için arkadaşlık şartı yok) |
| `UserBlocked` v1 | Kullanıcı bir hesabı engelledi | `blockerId`, `blockedId` | community, user (yansıma), notification (engellenenden bildirim üretmez); messaging ve lfp tüketmez, her etkileşimde `blocks/check` sorar (gecikmesiz, fail-closed) |
| `UserUnblocked` v1 | Engel kaldırıldı | `blockerId`, `blockedId` | community, user, notification |

Red ve iptal olay üretmez (reddedilen kişiye bildirim gitmez). Engellenen kullanıcıya hiçbir bildirim/olay gönderilmez; engel olayları yalnız etkileşimi durduracak servisler içindir.

Teslim durumu:
- **`UserBlocked`, `UserUnblocked` → community-service ve user-service; `FriendshipChanged` → user-service:** Gerçek adaptör `FanOutEventPublisher` (`ltz.social.outbox.adapter=services`, varsayılan; `community` yalnız community'ye iletir). Olay, türünü işleyen her hedefe Auth'tan `POST /internal/v1/service-tokens` ile (`clientId: "social-service"`, `audience: "<hedef>"`) alınan 60 sn'lik token'la `POST {COMMUNITY_SERVICE_URL|USER_SERVICE_URL}/internal/events` ucuna iletilir (`scope=events:ingest`, `sub=svc:social-service`). Hedeflerden biri alamazsa olay teslim edilmemiş sayılır ve tamamı yeniden denenir; alıcılar `eventId` ile tekilleştirdiğinden önceden alan hedef olayı ikinci kez uygulamaz. Gizli anahtar `AUTH_SOCIAL_SERVICE_CLIENT_SECRET` ortam değişkeninden gelir; boşsa relay hiç olay denemez ve deneme hakkı yanmaz. 2xx dışındaki her yanıt (3xx dahil) teslim sayılmaz ve olay üstel geri çekilmeyle yeniden denenir.
- **`FriendRequestSent`, `FriendRequestAccepted` → notification-service:** `NotificationEventPublisher` (`services` adaptöründe), `POST {NOTIFICATION_SERVICE_URL}/internal/events`, token `audience: "notification-service"`, `scope=events:ingest`. Relay kapalıyken `PENDING` bekler.
- **Saklama:** `SENT` kayıtlar ile 7 günden eski iki bildirim olayı silinir (`ltz.social.outbox.retention=P7D`, 10 dk'da bir). Engel ve arkadaşlık olayları teslim edilene kadar silinmez.
- Relay (`ltz.social.outbox.relay-enabled`, ENV `SOCIAL_OUTBOX_RELAY_ENABLED`) varsayılan **kapalı**. community ve user alıcı uçları gerçek token'la doğrulandı (2026-11-09); varsayılanın açılması ekip kararıdır (yerel dev'de `.env.dev` ile açılır). Relay mantığı (üstel geri çekilme, en fazla 10 deneme sonrası `FAILED`, `SKIP LOCKED` ile çift teslim önleme) testlidir.

Not: Messaging bu olaylara ihtiyaç duymaz (LTZ-UMT-MSG-08 kararı, `docs-messaging/TASK-08.md` §3).

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; social-service 238 test PASS; `FanOutEventPublisherTest`, `UserEventPublisherTest`, `CommunityEventPublisherTest` ve `AuthServiceTokenClientTest` giden çağrıyı MockRestServiceServer ile doğrular). Community ve user-service ile gerçek Auth token'ıyla canlı teslim: **PASS** (2026-11-09; `user_db.social_friendships/social_blocks` ve `community_db.user_blocks` güncellendi, outbox `SENT`, `docs-social/TASK-06.md`).

## MESSAGING

Sorumlu: Umut · Gateway: `/api/v1/messaging/**` · Görevler: MSG-

Ortak kurallar (aşağıdaki tüm MESSAGING uçları için; görevler LTZ-UMT-MSG-01 (MSG-01..05, MSG-14, MSG-15), LTZ-UMT-MSG-02 (MSG-06..10, MSG-13, MSG-16, MSG-27), LTZ-UMT-MSG-03 (MSG-11, MSG-12), LTZ-UMT-MSG-04 (MSG-17, MSG-18, MSG-22), LTZ-UMT-MSG-05 (MSG-19, MSG-20, MSG-23..26), LTZ-UMT-MSG-06 (MSG-21) LTZ-UMT-MSG-07 (hesap silme, yayına hazırlık) ve LTZ-UMT-MSG-08 (servisler arası entegrasyon)):
- Tüm uçlar `Authorization: Bearer <access token>` (kullanıcı token'ı, `typ=at+jwt`) ister; Gateway tarayıcı çerezini Bearer'a çevirir. Token servis tarafında Auth'un JWKS anahtarıyla yeniden doğrulanır (RS256, `iss`, `aud`, `typ=at+jwt`, `exp`/`nbf`/`iat`/`sub` zorunlu, 30 sn saat payı). Servis token'ı (`svc+jwt`) bu uçlarda geçmez. Messaging'in tek iç ucu hesap verisi silmedir (`DELETE /internal/v1/accounts/{accountId}`, yalnız Auth servis token'ı); diğer `/internal/**` yolları kapalıdır ve Gateway `/internal/**`'u route etmez (canlı doğrulandı, LTZ-UMT-MSG-08).
- `userId` yalnız token'ın `sub` alanından alınır; gövde/başlıktaki kimlik (`senderId`, `ownerId`, `X-User-Id` vb.) güvenilmez: gövdedeki bilinmeyen alan `400`, başlıklar yok sayılır.
- Kimliksiz/geçersiz token `401 UNAUTHENTICATED`. Hata gövdesi `ProblemDetail` + `code`; doğrulama hatalarında `errors: [{field, code}]` döner, gönderilen değer geri yansıtılmaz. İstek gövdesi en fazla 32 KB (`413 PAYLOAD_TOO_LARGE`); yalnız görsel yükleme ucunda 1 MB.
- **Erişim (MSG-14):** Sohbete yalnız **aktif üyesi** erişir. Hiç üye olmamış, ayrılmış ya da çıkarılmış kullanıcı ile var olmayan sohbet **aynı** `404 CONVERSATION_NOT_FOUND` alır (sohbetin varlığı ve türü sızdırılmaz). Yazma (mesaj uçları MSG-02 görevinde) ayrıca birebir sohbette iki taraf arasında engel olmamasını ister.
- **Engel (MSG-15):** Engel verisi social-service'tedir; Messaging saklamaz, her etkileşimde `POST /internal/v1/blocks/check` ile sorar. İki kullanıcı arasında **herhangi bir yönde** engel varsa: birebir sohbet açılamaz (yeni ya da mevcut), engelli kişi gruba eklenemez (grup kurarken de) → `403 MESSAGING_NOT_ALLOWED` (engelin yönü ve hangi kişide olduğu söylenmez). Grupta yalnız **ekleyen ↔ eklenen** çifti denetlenir; mevcut grup üyeliği engelden etkilenmez. Engel durumu öğrenilemezse (Auth gizli anahtarı yok, Auth/Social ulaşılamaz ya da yanıt eksik) işlem **fail-closed** `503 BLOCK_CHECK_UNAVAILABLE` ile reddedilir.
- **Roller:** Birebir sohbette iki taraf da `MEMBER`'dır. Grupta tek `OWNER` (oluşturan) vardır; `OWNER` ve `ADMIN` üye ekler, `OWNER` herkesi, `ADMIN` yalnız `MEMBER`'ı çıkarır; rolü yalnız `OWNER` değiştirir. Grup işlemleri birebir sohbette `409 GROUP_CONVERSATION_REQUIRED`.
- Grup en fazla **100 üye** (sahip dahil, `ltz.messaging.groups.max-members`). Kullanıcıların varlığı doğrulanmaz (Messaging'e açık bir user-service ucu yok — **PENDING**, talep `docs-messaging/TASK-08.md` §6); kimlikler yalnız UUID (REF) olarak saklanır.
- Sohbet kaynağı (`Conversation`) tek tip yanıt döner:
  ```json
  {
    "id": "UUID",
    "type": "DIRECT | GROUP",
    "title": "string (yalnız GROUP) veya null",
    "createdBy": "UUID",
    "createdAt": "ISO-8601 (UTC)",
    "myRole": "OWNER | ADMIN | MEMBER (isteyen kullanıcının rolü)",
    "members": [ { "userId": "UUID", "role": "OWNER | ADMIN | MEMBER", "joinedAt": "ISO-8601 (UTC)" } ]
  }
  ```
  `members` yalnız aktif üyelerdir, katılma sırasıyla. Ad/avatar user-service'tedir.
- **Okundu durumu (MSG-11, MSG-12):** Durum iki değerlidir: `SENT` (sunucuya kaydedildi) ve `READ` (okundu). "Okumak", istemcinin `POST .../read` ile işaretçiyi ilerletmesidir; "görüldü" ile "okundu" aynı olaydır. Bir mesaj, **o anda aktif olan ve mesajı görebilen herkes** (gönderen hariç) okuyunca `READ` olur; mesajdan sonra katılanlar ile ayrılan/çıkarılanlar hesaba katılmaz. Bu kural gönderenin su seviyesi (`min` over aktif diğer üyeler `max(last_read_seq, visible_from_seq - 1)`) ile tek yerde hesaplanır; geçmiş, liste, `.../reads` ve `read` olayı aynı sonucu verir. `readStatus` **yalnız isteyenin kendi mesajında** doludur; başkasının mesajında `null` döner. Kimin okuduğunu yalnız mesajın göndereni görebilir (`GET .../reads`). Okundu bilgisini kapatma ayarı yoktur.
- **Mesajı görebilmek (MSG-19..26):** Bir mesaja yapılan her işlemin (yanıt, iletme, tepki, silme, okuyanlar, görsel indirme) ön koşulu: mesaj bu sohbette, isteyenin görünürlük sınırının (`visible_from_seq`) içinde ve isteyen onu **benden sil** ile kaldırmamış olmalı. Aksi her durum aynı `404 MESSAGE_NOT_FOUND`'dur (başka sohbetin mesajı dahil; varlığı sızdırılmaz).
- **Benden sil / herkesten sil (MSG-25/26):** Benden silinen mesaj yalnız o kullanıcının geçmişinden, sohbet listesindeki `lastMessage`'ından, okunmamış sayısından ve alıntılarından kalkar; diğer üyeler ve okundu bilgisi etkilenmez. Herkesten silinen mesajın satırı kalır (`seq`, okunmamış ve okundu bilgisi bozulmaz) ama `deleted: true` döner; `body`, `attachment`, `gif`, `replyTo` boş, tepki özeti boştur. Herkesten silinmiş mesaja yanıt, iletme ve tepki `422 MESSAGE_DELETED`.
- **Frontend (2026-11-23):** Mesajlar sayfası `/{locale}/mesajlar` (`/messages`), `frontend/src/features/messaging`; tüm kullanıcı uçlarını tüketir (ayrıntı `docs/service-docs/docs-messaging/TASK-09.md`). Sesli mesaj yalnız oynatılır, kayıt arayüzü yok.
- **Mesaj menüsü (MSG-24):** Menü frontend'dedir; backend her mesajda menünün ihtiyacını verir (`deletableForEveryoneUntil`, `reactions.mine`, `forwarded`) ve her işlemin yetkisini ayrıca uygular.
- **Silinmiş hesap (LTZ-UMT-MSG-07):** Hesabı silinen kullanıcının mesajları `deleted: true` ve `senderId: "00000000-0000-0000-0000-000000000000"` döner; arayüz "Silinmiş hesap" gösterir. Bkz. "Hesap verisi silme".
- **Entegrasyon (LTZ-UMT-MSG-08, 2026-11-13):** Auth (JWKS, servis token'ı, hesap silme), Social (engel sorgusu), LFP (ilan sahibiyle iletişim → birebir sohbet) ve Gateway (REST, SSE, 1 MB yükleme) gerçek DEV yığınında uçtan uca doğrulandı: 44/44 PASS, ayrıca iki gerçek örnek arasında canlı akış PASS. notification-service ve admin-service iskelet olduğundan bu bağlantılar bekler. Ayrıntı: `docs-messaging/TASK-08.md`.
- **Yoğunluk (LTZ-UMT-MSG-07):** Veritabanı bağlantısı 5 sn içinde alınamazsa her uç `503 SERVICE_BUSY` ve `Retry-After: 1` döner (istek uzun süre bekletilmez).

### MESSAGING — Hesap verisi silme (Internal, Auth → Messaging)

Durum: IMPLEMENTED (gerçek Auth ile uçtan uca PASS, 2026-11-13)
Sorumlu: Umut
Tüketici servisler: auth-service (hesap silme koordinasyonu, `ltz.auth.deletion.targets` içinde `messaging` var)

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. Gateway'e açık **değildir**. Yalnız Auth'un imzaladığı **servis token'ı** (`docs-auth/servis-sozlesmeleri.md` §3, `docs-auth/d4-ekip-notlari/01_ORTAK_SILME_UCU_UYGULAMA_REHBERI.md`):
- JWT başlığı `typ=svc+jwt`; RS256, Auth'un JWKS anahtarıyla doğrulanır.
- `iss=ltz-auth`, `aud` içinde `messaging-service` (`ltz.messaging.auth.service-audience`, yeni ENV değil), `jti` zorunlu.
- `scope` içinde `account:erase` (eksik/farklı kapsam `403`).
- `sub` **tam olarak** `svc:auth-service` (başka servis kimliği `403`).
- `account_id` claim'i yoldaki `{accountId}` ile **aynı** (UUID olarak karşılaştırılır); eksik ya da başka hesap `403`.
- Ömür en çok 60 sn (`exp - iat ≤ 60 sn` ve `exp` şimdiden en çok 60 sn + 30 sn sapma ileride; `iat` yoksa ret).
- Kullanıcı token'ı bu uçta, servis token'ı kullanıcı uçlarında (`/api/v1/messaging/**`) `401`.

#### Path Parameters
- accountId: UUID, zorunlu — silinecek hesap

#### Response — 204
Gövde yok. Tek transaction'da (set tabanlı SQL; başka servise çağrı yok):
- Hesabın gönderdiği mesajların **satırı kalır** (sohbetin `seq` sırası, okunmamış ve okundu bilgisi bozulmasın) ama içerikleri herkesten silinmiş gibi temizlenir: gövde, GIF, ek bağlantısı (başka bağlantısı kalmayan içerik baytları dahil) ve mesajın tepkileri silinir; `deleted: true` döner. `senderId` ve silen kimliği **anonim hesap** `00000000-0000-0000-0000-000000000000` olur (arayüz "Silinmiş hesap" gösterir); istemci kimliği mesaj kimliğine çevrilir.
- Hesabın tepkileri, benden sil kayıtları, okuma aralıkları, gönderilmemiş yüklemeleri, oran sayaçları ve kısa ömürlü canlı akış aktarım kayıtları silinir. Bekleyen `MessageSent` outbox olaylarından göndereni hesap olanlar silinir, alıcı listelerinden hesap çıkarılır.
- Hesabın tüm üyelik satırları silinir; başkalarının satırlarındaki izler (`createdBy`, `removedBy`, herkesten silenin kimliği) anonimleşir. Hesap bir grubun aktif sahibiyse ayrılma kuralıyla yeni sahip atanır (önce ADMIN, sonra en eski üye); aktif üyesi kalmayan grup tümüyle silinir.
- Birebir sohbet karşı taraf için kalır (geçmişi okunur); sohbet anahtarı hesabın kimliğini içermeyecek biçimde değişir. Karşı tarafı kalmayan birebir sohbete yazmak `403 MESSAGING_NOT_ALLOWED`.
- Commit sonrası hesabın tüm örneklerdeki açık canlı akışları kapanır.

**İdempotenttir:** veri yoksa, ikinci çağrıda ya da bilinmeyen hesapta da `204`. Saklama istisnası yoktur (`204` = kişisel veri kalmadı).

#### Hata Durumları
- 400: Geçersiz `accountId`
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `iss`/`aud`/`typ`; süresi dolmuş ya da 60 sn'den uzun ömürlü; `sub` `svc:` ile başlamıyor; `jti` yok; bozuk/yanlış anahtarlı imza; `alg=none`/HS256
- 403: `account:erase` kapsamı yok; `sub` `svc:auth-service` değil; `account_id` yok ya da yoldaki hesapla aynı değil (hiçbir şey silinmez); bu yolda başka yöntem ya da başka iç yol
- 503: Veritabanı bağlantısı alınamadı (`SERVICE_BUSY`; Auth yeniden dener)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth, silme onaylandığında `${MESSAGING_SERVICE_URL}/internal/v1/accounts/{accountId}` adresini çağırır.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `AccountErasureTest` 16 test: rehberin 17 senaryosu ve veri senaryoları). Gerçek Auth servis token'ıyla uçtan uca: **PASS** (2026-11-13, DEV): test hesabı Gateway'den silme isteyip e-posta token'ıyla onayladı → bekleme süresi bitince Auth'taki `messaging` görevi ilk denemede `CONFIRMED`; `messaging_db`'de hesabın üyeliği, gönderen satırı ve outbox izi 0; karşı tarafın geçmişinde mesaj `deleted: true` + anonim gönderen; karşı tarafı silinen birebir sohbete yazmak `403` (`docs-messaging/TASK-08.md` §4).

### MESSAGING — Birebir sohbet aç (MSG-01)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend (LFP-16 "ilan sahibiyle iletişim": LFP'nin döndüğü `recipientId` bu uca `userId` olarak verilir)

#### Endpoint
POST /api/v1/messaging/conversations/direct

#### Yetkilendirme
Authenticated (açan = token sahibi)

#### Request Body
```json
{
  "userId": "UUID, zorunlu — karşı taraf"
}
```

#### Response — 201 / 200
`Conversation` (`type: DIRECT`, `title: null`, iki üye). İki kullanıcı arasında sohbet yoksa oluşturulur (**201**), varsa aynı sohbet döner (**200**); yön önemli değildir (A→B ve B→A aynı sohbet). Eşzamanlı açılışlar tek sohbette buluşur (çift advisory kilidi + `uq_conversations_direct_key`). Arkadaşlık şartı yoktur; yalnız engel denetlenir.

#### Hata Durumları
- 400: `userId` eksik/biçimsiz, tanımsız alan (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); kendisiyle sohbet (`CANNOT_MESSAGE_SELF`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 403: Aralarında herhangi bir yönde engel var (`MESSAGING_NOT_ALLOWED`; mevcut sohbet de açılmaz)
- 413: İstek gövdesi çok büyük
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`); sohbet oluşturulmaz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/direct

Diğer mikroservisler:
social-service `POST /internal/v1/blocks/check` (RestClient). Token: Auth `POST /internal/v1/service-tokens` (`clientId: "messaging-service"`, `audience: "social-service"`, `scope=blocks:check`, 60 sn); gizli anahtar `AUTH_MESSAGING_SERVICE_CLIENT_SECRET`.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 427 test PASS; engel Social yerine test adaptörüyle, gerçek Social istemcisi MockRestServiceServer ile). Gerçek Auth + Social ile Gateway üzerinden uçtan uca: **PASS** (2026-11-13): iki yönde engel `403 MESSAGING_NOT_ALLOWED`, engel kalkınca `201`, ters yönde aynı sohbet `200`; LFP `contact` → `recipientId` ile mevcut sohbet `200`.

### MESSAGING — Grup sohbeti oluştur (MSG-02)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/groups

#### Yetkilendirme
Authenticated (oluşturan = token sahibi, `OWNER` olur)

#### Request Body
```json
{
  "title": "string, zorunlu, 1–100 karakter, kontrol karakteri yok (baş/son boşluk kırpılır)",
  "memberIds": ["UUID", "... en az 1, en fazla 99; oluşturan dışındaki ilk üyeler"]
}
```
Yinelenen kimlikler tek sayılır.

#### Response — 201
`Conversation` (`type: GROUP`, `myRole: OWNER`, diğer üyeler `MEMBER`).

#### Hata Durumları
- 400: Boş/uzun/kontrol karakterli başlık, boş ya da 99'dan uzun liste, `null`/biçimsiz kimlik, tanımsız alan (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); oluşturan listede (`CANNOT_ADD_SELF`)
- 401: Kimlik yok/geçersiz
- 403: Oluşturan ile listedeki biri arasında engel var (`MESSAGING_NOT_ALLOWED`; hiçbir kayıt oluşmaz)
- 409: Üye sınırı aşılıyor (`GROUP_MEMBER_LIMIT_REACHED`; sınır 100'den küçük yapılandırılırsa)
- 413: İstek gövdesi çok büyük
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/groups

Diğer mikroservisler:
social-service engel sorgusu (oluşturan ↔ tüm ilk üyeler, tek toplu çağrı).

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 427 test PASS). Gerçek Social ile uçtan uca: **PASS** (2026-11-13): engelleyen kurucu engellediği kişiyle grup kuramaz (`403`), engelsiz kurucu ikisini aynı gruba ekler (`201`; yalnız ekleyen ↔ eklenen denetlenir).

### MESSAGING — Sohbet detayı (MSG-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi

#### Path Parameters
- conversationId: UUID, zorunlu

#### Response — 200
`Conversation` (isteyenin rolü `myRole`'de, sessize alma durumu `muted`'da).

#### Hata Durumları
- 400: Geçersiz `conversationId` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok **ya da** aktif üyesi değilsiniz (ayrıldınız/çıkarıldınız) — aynı yanıt (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

Engel sorgusu yapılmaz (Social'a bağımlı değildir).

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Gruba üye ekle (MSG-03)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/members

#### Yetkilendirme
Authenticated + grubun aktif `OWNER` ya da `ADMIN`'i

#### Path Parameters
- conversationId: UUID, zorunlu

#### Request Body
```json
{
  "userIds": ["UUID", "... en az 1, en fazla 99"]
}
```

#### Response — 200
Güncel `Conversation`. Yeni üyeler `MEMBER` olur. Daha önce ayrılmış/çıkarılmış kullanıcı yeniden eklenebilir; eski rolü geri gelmez (`MEMBER`), katılma zamanı yenilenir. İstek hep-ya-hiç işlenir.

Sıra: yetki önce denetlenir (üye olmayan ya da yetkisiz kişi engel sorgusu tetikleyemez) → engel sorgusu (ekleyen ↔ eklenenler) → sohbet satırı kilitlenip yetki, mevcut üyelik ve sınır yeniden denetlenir → kayıt.

#### Hata Durumları
- 400: Liste boş/99'dan uzun, biçimsiz kimlik (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); kendinizi eklemek (`CANNOT_ADD_SELF`)
- 401: Kimlik yok/geçersiz
- 403: Rolünüz `MEMBER` (`INSUFFICIENT_GROUP_ROLE`); siz ile eklenen biri arasında engel var (`MESSAGING_NOT_ALLOWED`)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 409: Birebir sohbet (`GROUP_CONVERSATION_REQUIRED`); listedeki biri zaten aktif üye (`ALREADY_MEMBER`, hiçbiri eklenmez); 100 üye sınırı aşılıyor (`GROUP_MEMBER_LIMIT_REACHED`)
- 413: İstek gövdesi çok büyük
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/members

Diğer mikroservisler:
social-service engel sorgusu (tek toplu çağrı).

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS). Gerçek Social ile uçtan uca: NOT VERIFIED.

### MESSAGING — Gruptan üye çıkar (MSG-05)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/messaging/conversations/{conversationId}/members/{userId}

#### Yetkilendirme
Authenticated + yetkili grup yöneticisi: `OWNER` herkesi (kendisi hariç), `ADMIN` yalnız `MEMBER`'ı çıkarır.

#### Path Parameters
- conversationId: UUID, zorunlu
- userId: UUID, zorunlu — çıkarılacak üye

#### Response — 204
Gövde yok. Üyelik satırı silinmez; `left_at` ve `removed_by` dolar, çıkarılanın sohbete erişimi hemen biter (sonraki isteklerinde `404`).

#### Hata Durumları
- 400: Geçersiz kimlik (`MALFORMED_REQUEST`); kendinizi çıkarmak (`CANNOT_REMOVE_SELF` — ayrılma ucunu kullanın)
- 401: Kimlik yok/geçersiz
- 403: Rolünüz bu üyeyi çıkarmaya yetmiyor (`INSUFFICIENT_GROUP_ROLE`: `MEMBER` kimseyi, `ADMIN` `ADMIN`/`OWNER`'ı çıkaramaz)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); hedef aktif üye değil (`MEMBER_NOT_FOUND`)
- 409: Birebir sohbet (`GROUP_CONVERSATION_REQUIRED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/members/{userId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Üye rolünü değiştir (MSG-03)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/members/{userId}/role

#### Yetkilendirme
Authenticated + grubun `OWNER`'ı

#### Path Parameters
- conversationId: UUID, zorunlu
- userId: UUID, zorunlu — rolü değişecek üye

#### Request Body
```json
{
  "role": "ADMIN | MEMBER, zorunlu"
}
```
`OWNER` bu uçla atanamaz (sahiplik yalnız sahip ayrılınca devredilir).

#### Response — 200
Güncel `Conversation`. Aynı rolü yeniden göndermek yan etkisizdir.

#### Hata Durumları
- 400: Eksik/bilinmeyen rol (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); `OWNER` istendi (`ROLE_NOT_ASSIGNABLE`); kendi rolünüz (`CANNOT_CHANGE_OWN_ROLE`)
- 401: Kimlik yok/geçersiz
- 403: Sahip değilsiniz (`INSUFFICIENT_GROUP_ROLE`)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); hedef aktif üye değil (`MEMBER_NOT_FOUND`)
- 409: Birebir sohbet (`GROUP_CONVERSATION_REQUIRED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/members/{userId}/role

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Gruptan ayrıl (MSG-04)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/leave

#### Yetkilendirme
Authenticated + grubun aktif üyesi

#### Path Parameters
- conversationId: UUID, zorunlu

#### Response — 204
Gövde yok. Ayrılanın erişimi biter (`left_at` dolar). **Sahip ayrılırsa** sahiplik aynı işlemde en eski `ADMIN`'e, `ADMIN` yoksa en eski üyeye geçer (katılma zamanı, eşitlikte kullanıcı kimliği). Son üye de ayrılırsa grup boş kalır ve kimse erişemez.

#### Hata Durumları
- 400: Geçersiz `conversationId` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz — ikinci ayrılma da `404` (`CONVERSATION_NOT_FOUND`)
- 409: Birebir sohbetten ayrılınmaz (`GROUP_CONVERSATION_REQUIRED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/leave

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Toplam okunmamış sayısı

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici: web (kenar menüsündeki "Mesajlar" rozeti, MSG-13)

#### Endpoint
GET /api/v1/messaging/unread-count

#### Yetkilendirme
Authenticated (yalnız token sahibinin aktif üyesi olduğu sohbetler sayılır)

#### Response — 200
```json
{ "unreadCount": 3 }
```
Sayım kuralları sohbet listesindeki `unreadCount` ile aynıdır; toplam **100'de durur** (`100` = "100 ya da daha fazla").

#### Hatalar
- 401 `UNAUTHENTICATED`

### MESSAGING — Sohbet listesi (MSG-08, MSG-13, MSG-11)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations

#### Yetkilendirme
Authenticated (yalnız token sahibinin **aktif** üyesi olduğu sohbetler; ayrıldığı/çıkarıldığı sohbet listede yoktur)

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor` (opak)

#### Response — 200
```json
{
  "items": [
    {
      "id": "UUID",
      "type": "DIRECT | GROUP",
      "title": "string (yalnız GROUP) veya null",
      "peerUserId": "UUID (yalnız DIRECT: karşı taraf) veya null",
      "memberCount": 2,
      "myRole": "OWNER | ADMIN | MEMBER",
      "lastActivityAt": "ISO-8601 (UTC)",
      "lastMessage": "Message veya null",
      "unreadCount": 0,
      "pinned": false,
      "muted": false
    }
  ],
  "nextCursor": "string veya null"
}
```
- **Sabit sohbetler:** isteyenin sabitlediği sohbetler (en fazla 3, `pinned: true`) yalnız **ilk sayfanın** (`cursor` yok) başında, `limit`'e **ek olarak** döner; sonraki sayfalarda tekrar etmez.
- Sıra: `lastActivityAt` azalan (son mesaj; mesaj yoksa oluşturulma), eşitlikte `id` azalan. Keyset sayfalama: sayfalar arasında tekrar ya da atlama olmaz.
- `lastMessage`, kullanıcının görebildiği ve **benden sil** ile kaldırmadığı son mesajdır (MSG-25); hepsini kaldırdıysa ya da yalnız katılmadan önceki mesajlar varsa `null` döner. Herkesten silinmişse `deleted: true` ile döner (MSG-26). Görsel/GIF mesajında `attachment`/`gif` alanları da doludur (MSG-17/22; sayfa başına tek ek sorgu). `lastMessage.readStatus` (MSG-11) son mesaj isteyene aitse `SENT | READ`, değilse `null` olur.
- `unreadCount` (MSG-13): okuma işaretçisinden sonraki, kullanıcının görebildiği, benden silmediği ve **başkasının** gönderdiği mesaj sayısı. Mesaj gönderen, sohbeti o mesaja kadar okumuş sayılır. Sayım sohbet başına **100'de durur**: `100` "100 ya da daha fazla" demektir, arayüz `99+` gösterir (çok okunmamışı olan sohbette maliyet sabit).
- Bir sayfa sabit sayıda sorguyla kurulur (N+1 yok).

#### Hata Durumları
- 400: Sınır dışı `limit` (`INVALID_PAGE_SIZE`), bozuk `cursor` (`INVALID_CURSOR`)
- 401: Kimlik yok/geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Mesaj gönder (metin MSG-06, görsel MSG-17, emoji MSG-18, GIF MSG-22, yanıt MSG-19, sesli mesaj MSG-21; MSG-10, MSG-11)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/messages

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi; birebir sohbette iki taraf arasında herhangi bir yönde engel olmamalı (MSG-15). Gönderen = token sahibi.

#### Path Parameters
- conversationId: UUID, zorunlu

#### Request Body
```json
{
  "clientMessageId": "string, zorunlu, 1–64 karakter [A-Za-z0-9_-] (istemcinin ürettiği tekil kimlik, ör. UUID)",
  "body": "string; metin mesajında zorunlu, görsel/GIF mesajında isteğe bağlı açıklama, sesli mesajda verilemez; en fazla 4000 UTF-16 birimi",
  "attachmentId": "UUID, opsiyonel (yüklenmiş görsel MSG-17 ya da ses MSG-21)",
  "gif": { "provider": "GIPHY", "id": "string [A-Za-z0-9]{1,64}" },
  "replyToMessageId": "UUID, opsiyonel (yanıt, MSG-19)"
}
```
- Tür içerikten belirlenir: `attachmentId` → `IMAGE`, `gif` → `GIF`, ikisi de yoksa `TEXT`. `attachmentId` ile `gif` birlikte verilemez.
- `body` olduğu gibi saklanır (MSG-18: emoji, ZWJ dizileri, ten rengi, bayraklar ve satır sonu serbest). Boşluktan ibaret olamaz; satır sonu/sekme dışında kontrol karakteri ve **eşlenmemiş UTF-16 vekil** (bozuk emoji) içeremez. Uzunluk UTF-16 birimiyle sayılır (JavaScript `string.length` ile aynı; çoğu emoji 2 birim). Sunucu HTML yorumlamaz; istemci **düz metin** olarak gösterir (`dangerouslySetInnerHTML` yok). Emoji seçici istemcidedir; sunucu emoji listesi tutmaz.
- **Görsel (MSG-17):** `attachmentId`, aynı sohbete daha önce yüklenmiş ve henüz gönderilmemiş **kendi** görselinizdir (bkz. "Mesaj görseli yükle"). Görsel mesajla aynı transaction'da bağlanır; bağlanamazsa mesaj da kaydedilmez ve `seq` tüketilmez.
- **Yanıt (MSG-19):** `replyToMessageId` aynı sohbette görebildiğiniz, herkesten silinmemiş bir mesaj olmalıdır (her türde; görsel/GIF mesajı da yanıt olabilir). Yanıt hedefe kalıcı referans tutar; yeniden denemede hedef de aynı olmalıdır.
- **GIF (MSG-22):** yalnız sağlayıcı ve kimlik gönderilir; adresler, boyutlar ve derece sunucuda platformdan çözülür (istemcinin verdiği adres kabul edilmez: `gif.url` gibi tanımsız alan `400`). Çözme, yazma yetkisinden (engel) sonra ve transaction dışında yapılır; mesajda platform yanıtının anlık kaydı saklanır, dosya saklanmaz.

#### Response — 201 / 200
`Message`:
```json
{
  "id": "UUID",
  "conversationId": "UUID",
  "seq": 7,
  "senderId": "UUID",
  "type": "TEXT",
  "body": "string",
  "clientMessageId": "string",
  "createdAt": "ISO-8601 (UTC)",
  "readStatus": "SENT | READ | null",
  "attachment": "Attachment (yalnız IMAGE) veya null",
  "gif": {
    "provider": "GIPHY",
    "id": "string",
    "url": "https://media*.giphy.com/...",
    "previewUrl": "https://media*.giphy.com/...",
    "width": 267,
    "height": 200
  },
  "replyTo": {
    "messageId": "UUID",
    "seq": 3,
    "senderId": "UUID",
    "type": "TEXT | IMAGE | GIF",
    "snippet": "string (ilk 100 UTF-16 birimi) veya null",
    "deleted": false,
    "unavailable": false
  },
  "forwarded": false,
  "forwardedManyTimes": false,
  "deleted": false,
  "reactions": { "summary": [ { "emoji": "❤️", "count": 2 } ], "mine": "❤️ | null" },
  "deletableForEveryoneUntil": "ISO-8601 (UTC) veya null"
}
```
- `type`: `TEXT | IMAGE | GIF | VOICE`. Tür istemciden alınmaz: `attachmentId` ile gönderilen dosya ses ise `VOICE` (MSG-21), görsel ise `IMAGE`. `gif` yalnız `GIF` türünde, `attachment` (bkz. "Mesaj eki yükle" yanıtı) yalnız `IMAGE` ve `VOICE` türünde doludur, diğerlerinde `null`. `VOICE` mesajında `body` her zaman `null`'dır. Görsel/GIF mesajında `body` açıklama yoksa `null`'dır. Aynı alanlar geçmişte, sohbet listesindeki `lastMessage`'ta ve akıştaki `message` olayında da döner.
- `readStatus` (MSG-11): isteyen mesajın göndereniyse dolu, değilse `null`. Yeni gönderilen mesaj `SENT` döner; yeniden denemede (200) durum o anki su seviyesinden hesaplanır.
- `replyTo` (MSG-19): yalnız yanıtta dolu; **isteyene göre** hesaplanır. Hedefi görebiliyorsa gönderen, tür ve `snippet` (gövdenin ilk 100 UTF-16 birimi, emoji ortadan bölünmez; görsel/GIF'te açıklama ya da `null`, seste `null`). Hedef herkesten silinmişse `deleted: true`, `snippet` yok. Hedefi göremiyorsa (katılımından önceki ya da benden silinmiş mesaj) `unavailable: true` ve yalnız `messageId`; gönderen ve içerik dönmez.
- `forwarded` / `forwardedManyTimes` (MSG-20): mesaj en az bir kez / en az 5 kez iletilmiş. Orijinal gönderen kopyada tutulmaz ve dönmez.
- `deleted` (MSG-26): herkesten silindi; bkz. ortak kurallar.
- `reactions` (MSG-23): emoji başına sayı (çoktan aza, eşitlikte ilk tepki önce) ve isteyenin kendi tepkisi (`mine`). Silinmiş mesajda boş.
- `deletableForEveryoneUntil` (MSG-24/26): isteyen bu mesajı herkesten silebiliyorsa son an (gönderim + 48 saat), silemiyorsa `null`. Hak: mesajın göndereni ya da grupta `OWNER`/`ADMIN`.
- **201** yeni mesaj. **200** aynı `clientMessageId` ve aynı içerikle (görselde aynı `attachmentId`, GIF'te aynı kimlik; platform yeniden çağrılmaz) yapılmış yeniden deneme (seste aynı `attachmentId`): kayıtlı mesaj döner, yeni mesaj/olay üretilmez (ağ yeniden denemesi çift mesaj oluşturmaz). Tekillik veritabanında da zorlanır: `(senderId, clientMessageId)`.
- `seq` sohbet içinde boşluksuz ve artandır; sohbet satırı kilitlenerek verilir, böylece sıra commit sırasıyla aynıdır (eşzamanlı gönderim testli).
- Aynı transaction'da: gönderenin okuma işaretçisi bu mesaja ilerler (ilerlediyse okuma aralığı da yazılır, MSG-11) ve `MessageSent` olayı outbox'a yazılır (bkz. "Giden olay sözleşmeleri"). Commit sonrası mesaj, gönderim anındaki aktif üyelerin açık akışlarına iletilir (MSG-09); işaretçi ilerlediği için, ilerleyen aralıkta başka bir aktif üyenin mesajı varsa `read` olayı da gider (bkz. "Gerçek zamanlı mesaj akışı").
- Oran sınırı: kullanıcı başına son 60 sn'de en fazla 30 mesaj (`ltz.messaging.messages.max-per-minute`).

#### Hata Durumları
- 400: Metin mesajında eksik `body`; boş/uzun `body`, kontrol karakteri, eşlenmemiş vekil, geçersiz `clientMessageId`, geçersiz `gif.id`/`gif.provider`, tanımsız alan (ör. `senderId`, `gif.url`) (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); içerik yok (`MESSAGE_CONTENT_REQUIRED`); dosya ile GIF birlikte (`CONFLICTING_MESSAGE_CONTENT`); sesli mesajda `body` (`VOICE_CAPTION_NOT_ALLOWED`; mesaj kaydedilmez, ses bağlanmamış kalır)
- 401: Kimlik yok/geçersiz
- 403: Birebir sohbette aralarında engel var (`MESSAGING_NOT_ALLOWED`; GIF platformu çağrılmaz)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); yanıt hedefi bu sohbette değil ya da göremiyorsunuz (`MESSAGE_NOT_FOUND`)
- 409: `clientMessageId` başka bir içerik, yanıt hedefi ya da sohbet için kullanılmış (`CLIENT_MESSAGE_ID_REUSED`)
- 413: İstek gövdesi 32 KB'ı aşıyor
- 422: Dosya (görsel/ses) yok, başkasının, başka sohbetin, süresi dolmuş ya da zaten gönderilmiş (`ATTACHMENT_NOT_AVAILABLE`); GIF platformda yok ya da izinli değil (`GIF_NOT_AVAILABLE`); yanıt hedefi herkesten silinmiş (`MESSAGE_DELETED`)
- 429: Gönderim oranı aşıldı (`TOO_MANY_MESSAGES`)
- 503: Birebir sohbette engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`); GIF platformu kapalı/ulaşılamıyor (`GIF_PROVIDER_UNAVAILABLE`); mesaj kaydedilmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages

Diğer mikroservisler:
Birebir sohbette social-service engel sorgusu. GIF mesajında GIPHY `GET /v1/gifs/{id}` (bkz. "GIF ara"). `MessageSent` olayı outbox üzerinden notification-service'e (bkz. "Giden olay sözleşmeleri"); olay içerik/görsel taşımaz.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 427 test PASS). Gateway + gerçek Auth ile uçtan uca **PASS** (2026-11-13): metin ve görsel mesajı `201`, aynı `clientMessageId` ile yeniden deneme aynı mesajı `200` döner (mükerrer yok), outbox'ta tek `MessageSent`. Engel varken mevcut sohbete gönderim canlı denenmedi (servis içi testli). Gerçek GIPHY ile: NOT VERIFIED (DEV'de anahtar yok; fail-closed `503` canlı doğrulandı).

### MESSAGING — Mesaj eki yükle: görsel (MSG-17) / sesli mesaj (MSG-21)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/attachments

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Yükleyen = token sahibi.

#### Path Parameters
- conversationId: UUID, zorunlu

#### Request Body
Gövde **dosyanın kendisidir** (çok parçalı form değil). `Content-Type`: görselde `image/png`, `image/jpeg` ya da `image/gif`; seste `audio/webm` ya da `audio/ogg` (parametreler, ör. `;codecs=opus`, yok sayılır). Gövde en çok **1 MB** (1 048 576 bayt); bu uç için genel 32 KB sınırı yerine 1 MB uygulanır.

#### Query Parameters
- waveform: string, opsiyonel, **yalnız seste**: dalga formu; virgülle ayrılmış tam **64** tam sayı, her biri **0–100** (ör. `0,12,55,...`). Boşluk, baştaki sıfır ve fazla/eksik değer `400 INVALID_WAVEFORM`; görsel yüklemede verilirse de `400`. İstemcinin kayıt sırasında ürettiği beyandır (sunucu sesi çözmez); yalnız çizim içindir.

Sunucu doğrulaması — görsel (SECURITY.md §13):
- Biçim ilk baytlardan (magic byte) belirlenir ve `Content-Type` ile aynı olmalıdır; SVG, HTML, WebP ve tanınmayan her şey reddedilir. Dosya adı alınmaz, kimlik sunucuda üretilir.
- PNG/JPEG: en çok 4096 px kenar ve 12 582 912 piksel (başlıktan, çözmeden önce denetlenir). Görsel çözülür, JPEG'in EXIF yönü uygulanır ve **aynı biçimde yeniden kodlanır**: EXIF/konum ve gömülü veri atılır. Sonuç 1 MB'ı aşarsa orantılı küçültülür, yine aşarsa `422 IMAGE_TOO_LARGE`.
- GIF yeniden kodlanmaz (animasyon korunur); blok yapısı doğrulanır, yorum/metin/uygulama blokları ve kapanıştan sonraki her bayt atılır. En çok 2048 px kenar, 300 kare ve kenar × kenar × kare ≤ 150 milyon.
- Aynı anda en çok 2 görsel işlenir; sıra 2 sn'den uzun beklerse `503 MEDIA_BUSY`.

Sunucu doğrulaması — ses (MSG-21, SECURITY.md §13):
- Yalnız **Opus**; biçim ilk baytlardan belirlenir (Ogg `OggS`, WebM EBML `1A45DFA3`) ve `Content-Type` ile aynı olmalıdır. Ogg: tek mantıksal akış, art arda gelen ve CRC'si doğru sayfalar, `OpusHead` + `OpusTags`. WebM: `DocType` `webm`, tek iz (`A_OPUS`); tarayıcı `MediaRecorder`'ının boyutu bilinmeyen `Segment`/`Cluster` öğeleri desteklenir, laced blok desteklenmez. `OpusHead`: 1–2 kanal, eşleme ailesi 0.
- Her Opus paketi RFC 6716'ya göre yapısal olarak doğrulanır. **Süre paketlerden hesaplanır** (Σ örnek − pre-skip, 48 kHz); kapsayıcının süresine ve zaman damgalarına bakılmaz. Süre **0,5 sn – 2 dk** (2:00'de durdurulan kaydın birkaç ms fazlası için 1 sn tolerans; `ltz.messaging.voice.*`).
- **Yeniden paketleme:** dosya olduğu gibi saklanmaz. Yalnız Opus paketleri alınır (paket dolgu baytları atılır) ve **sıfırdan yeni bir WebM** yazılır: başlık standart değerlerle kurulur (kazanç 0), süre (`Duration`) dolu, ileri sarma için `Cues` var. Etiketler (`OpusTags`, WebM `Tags`), ek iz/akış, bilinmeyen öğeler ve sondaki baytlar çıktıya geçmez. Saklanan tür her zaman `audio/webm`. Çıktı 1 MB'ı aşarsa `422 AUDIO_TOO_LARGE`. Ses verisinin içine gömülü bilgi (steganografi) yeniden kodlama olmadan kaldırılamaz (SECURITY.md §13).
- Aynı anda en çok 2 ses işlenir (görselle aynı ayar, ayrı sıra); sıra 2 sn'den uzun beklerse `503 MEDIA_BUSY`.
- İstemci notu: tarayıcının varsayılan bit hızıyla 2 dakikalık kayıt 1 MB'ı aşar; `MediaRecorder` için `audioBitsPerSecond` ≈ 32000 kullanılmalıdır.

#### Response — 201
`Attachment` (`Cache-Control: no-store`):
```json
{
  "id": "UUID",
  "mimeType": "image/png | image/jpeg | image/gif | audio/webm",
  "sizeBytes": 12345,
  "width": "640 (görselde) | null (seste)",
  "height": "480 (görselde) | null (seste)",
  "frameCount": "1 (görselde) | null (seste)",
  "durationMs": "null (görselde) | 42350 (seste)",
  "waveform": "null | [64 tam sayı, 0–100] (yalnız seste, verildiyse)",
  "url": "/api/v1/messaging/conversations/{conversationId}/attachments/{id}"
}
```
- `width`/`height` saklanan (yön uygulanmış) görselindir; `frameCount` GIF'te kare sayısı, diğerlerinde 1. Seste bu üç alan `null`'dır.
- `durationMs` sunucunun paketlerden hesapladığı çalınma süresidir; `sizeBytes` yeniden paketlenmiş dosyanındır.
- Dosya henüz bir mesaja bağlı değildir: `attachmentId` ile mesaj gönderilince bağlanır (bkz. "Mesaj gönder"). **1 saat** içinde gönderilmezse silinir (temizlik 10 dakikada bir).
- Oran sınırı (görsel ve ses **ortak**): kullanıcı başına dakikada 10 yükleme (`TOO_MANY_UPLOADS`) ve gönderilmeyi bekleyen en çok 10 dosya (`TOO_MANY_PENDING_ATTACHMENTS`).

#### Hata Durumları
- 400: Boş gövde; geçersiz ya da görselde verilmiş `waveform` (`INVALID_WAVEFORM`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 413: Gövde 1 MB'ı aşıyor (`PAYLOAD_TOO_LARGE`)
- 415: Desteklenmeyen `Content-Type` (`UNSUPPORTED_MEDIA_TYPE`; gönderilen tür yansıtılmaz)
- 422: İçerik `Content-Type` ile uyuşmuyor ya da görsel değil (`INVALID_IMAGE`); boyut/kare sınırı (`IMAGE_DIMENSIONS_EXCEEDED`); işlem sonrası 1 MB'ı aşıyor (`IMAGE_TOO_LARGE`); ses Opus değil, bozuk ya da `Content-Type` ile uyuşmuyor (`INVALID_AUDIO`; ayrıntı yansıtılmaz); süre 0,5 sn – 2 dk dışında (`AUDIO_DURATION_OUT_OF_RANGE`); yeniden paketlenmiş ses 1 MB'ı aşıyor (`AUDIO_TOO_LARGE`)
- 429: `TOO_MANY_UPLOADS`, `TOO_MANY_PENDING_ATTACHMENTS`
- 503: Görsel ya da ses işleme meşgul (`MEDIA_BUSY`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/attachments

Diğer mikroservisler:
- (Ayrı medya servisi yoktur; içerik `messaging_db`'de `bytea`.)

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 427 test PASS). Gateway üzerinden canlı (2026-11-13): PNG yükleme `201`, 1 MB üstü gövde Gateway'den geçip `413 PAYLOAD_TOO_LARGE`. Ses yükleme Gateway üzerinden canlı denenmedi.

### MESSAGING — Mesaj ekini indir / sesi dinle (MSG-17, MSG-21)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend (`<img src>`, `<audio src>`; Gateway çerezi Bearer'a çevirir)

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/attachments/{attachmentId}

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Mesaja bağlı dosyayı (görsel/ses) yalnız **o mesajı görebilen** üye (katıldıktan sonraki, benden silmediği mesaj) indirir; henüz gönderilmemiş dosyayı yalnız yükleyen indirir. Ayrılan/çıkarılan üye indiremez. Yetki her istekte (bayt aralığı istekleri dahil) aralık hesaplanmadan önce denetlenir.

#### Path Parameters
- conversationId: UUID, zorunlu
- attachmentId: UUID, zorunlu

#### Response — 200
Dosyanın baytları. Başlıklar: `Content-Type` (saklanan tür; seste `audio/webm`), `Content-Disposition: inline`, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`, `Cache-Control: no-store, private` (her istekte yetki yeniden denetlenir), `Accept-Ranges: bytes`.

#### Response — 206 (MSG-21)
`Range: bytes=...` isteğinde istenen aralık ve `Content-Range` başlığı (tarayıcı oynatıcısı, özellikle Safari, sesi parça parça ister); güvenlik başlıkları aynı. Karşılanamayan aralık `416`.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); dosya yok, başka sohbetin, göremediğiniz bir mesajın ya da başkasının gönderilmemiş dosyası (`ATTACHMENT_NOT_FOUND`; hepsi aynı yanıt)
- 416: Karşılanamayan bayt aralığı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/attachments/{attachmentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 427 test PASS). Gateway üzerinden canlı (2026-11-13): alıcı `200 image/png`, sohbet üyesi olmayan `404`.

### MESSAGING — GIF ara (MSG-22)

Durum: IMPLEMENTED (gerçek GIPHY anahtarıyla canlı çağrı NOT VERIFIED)
Sorumlu: Umut
Tüketici servisler: Frontend (GIF seçici)

#### Endpoint
GET /api/v1/messaging/gifs/search

#### Yetkilendirme
Authenticated (sohbetten bağımsız). Platform anahtarı istemciye hiç gitmez; arama backend üzerinden geçer.

#### Query Parameters
- q: string, zorunlu, 1–50 karakter (kod noktası; emoji dahil), kontrol karakteri yok
- limit: int, opsiyonel, varsayılan 24, 1–50
- offset: int, opsiyonel, varsayılan 0, 0–499
- lang: string, opsiyonel, `tr` (varsayılan) | `en`

#### Response — 200
`Cache-Control: no-store`
```json
{
  "items": [
    {
      "provider": "GIPHY",
      "id": "string [A-Za-z0-9]{1,64}",
      "title": "string veya null (platform başlığı; düz metin gösterilir)",
      "url": "https://media*.giphy.com/... (mesajda gösterilen, 200 px yükseklik)",
      "previewUrl": "https://media*.giphy.com/... (seçicide, 100 px)",
      "width": 267,
      "height": 200
    }
  ],
  "nextOffset": 24
}
```
- `nextOffset` sonraki sayfa yoksa `null`.
- İçerik derecesi `pg-13` ve altı; derecesi bilinmeyen GIF listelenmez. Adresler yalnız GIPHY medya sunucularındaki HTTPS adresleridir; izleme sorgu dizgesi atılır, adresi geçersiz öğe listeden çıkarılır.
- Platforma kullanıcı kimliği gönderilmez; yalnız arama metni gider.
- Oran sınırı: kullanıcı başına dakikada 30 arama (öne çıkanlar dahil; bellekte, örnek başına).

#### Hata Durumları
- 400: Eksik/boş/uzun `q`, kontrol karakteri, geçersiz `lang`/`offset` (`INVALID_GIF_QUERY`); sınır dışı `limit` (`INVALID_PAGE_SIZE`)
- 401: Kimlik yok/geçersiz
- 429: `TOO_MANY_GIF_SEARCHES`
- 503: Platform kapalı (`GIPHY_API_KEY` boş) ya da yanıt vermiyor (`GIF_PROVIDER_UNAVAILABLE`); diğer mesajlaşma etkilenmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/gifs/search

Diğer mikroservisler:
Dış sağlayıcı: GIPHY API v1 `GET /v1/gifs/search` (anahtar `GIPHY_API_KEY`, yalnız sunucuda; istek adresi hiçbir hataya/loga yazılmaz). İstek otomatik tekrarlanmaz.

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; GIPHY istemcisi MockRestServiceServer ile; messaging-service 411 test PASS). Gerçek GIPHY ile: NOT VERIFIED (anahtar yok).

### MESSAGING — Öne çıkan GIF'ler (MSG-22)

Durum: IMPLEMENTED (gerçek GIPHY anahtarıyla canlı çağrı NOT VERIFIED)
Sorumlu: Umut
Tüketici servisler: Frontend (GIF seçicinin ilk ekranı)

#### Endpoint
GET /api/v1/messaging/gifs/trending

#### Yetkilendirme
Authenticated.

#### Query Parameters
- limit: int, opsiyonel, varsayılan 24, 1–50
- offset: int, opsiyonel, varsayılan 0, 0–499

#### Response — 200
"GIF ara" ile aynı yanıt ve kurallar (derece, adres, `no-store`, aynı dakikalık sınır).

#### Hata Durumları
- 400: Geçersiz `offset` (`INVALID_GIF_QUERY`), sınır dışı `limit` (`INVALID_PAGE_SIZE`)
- 401, 429 (`TOO_MANY_GIF_SEARCHES`), 503 (`GIF_PROVIDER_UNAVAILABLE`), 500

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/gifs/trending

Diğer mikroservisler:
Dış sağlayıcı: GIPHY API v1 `GET /v1/gifs/trending`.

#### Test Durumu
UNIT + INTEGRATION (messaging-service 411 test PASS). Gerçek GIPHY ile: NOT VERIFIED.

### MESSAGING — Mesaj geçmişi (MSG-07, MSG-09 eşitleme, MSG-11)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/messages

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Üye yalnız **katıldıktan sonraki** mesajları görür (gruba sonradan eklenen ve çıkarılıp geri eklenen dahil; kullanıcı kararı 2026-11-01). Benden sildiği mesajlar (MSG-25) geçmişte yer almaz; herkesten silinenler `deleted: true` ile yerinde kalır (MSG-26).

#### Path Parameters
- conversationId: UUID, zorunlu

#### Query Parameters
- before: long, opsiyonel — bu `seq`'ten **önceki** mesajlar, yeniden eskiye (verilmezse en sondan başlar; geçmişte geriye kaydırma)
- after: long, opsiyonel — bu `seq`'ten **sonraki** mesajlar, eskiden yeniye (yeniden bağlanınca kayıpsız eşitleme)
- limit: int, opsiyonel, varsayılan 30, 1–100

`before` ile `after` birlikte verilemez.

#### Response — 200
```json
{
  "items": ["Message"],
  "hasMore": true
}
```
`hasMore`, aynı yönde daha fazla mesaj olduğunu söyler. Sonraki sayfa: `before=<en küçük seq>` ya da `after=<en büyük seq>`.

`Message.readStatus` (MSG-11) isteyenin **kendi mesajlarında** `SENT | READ`, başkalarının mesajlarında `null` olur; her istekte yeniden hesaplanır (canlı `read` olayı kaçsa bile bu uç doğruyu verir). Sayfa için üyeler tek sorguyla çekilir; mesaj başına sorgu yoktur.

#### Hata Durumları
- 400: `before` ve `after` birlikte (`CONFLICTING_PAGE_DIRECTION`); sınır dışı `limit` (`INVALID_PAGE_SIZE`); sayı olmayan değer (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Mesajı görenler (MSG-12)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reads

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi + **mesajın göndereni**. Kimin okuduğunu yalnız gönderen görür; sohbetin diğer üyeleri `403` alır.

#### Path Parameters
- conversationId: UUID, zorunlu
- messageId: UUID, zorunlu

#### Response — 200
```json
{
  "messageId": "UUID",
  "seq": 42,
  "readStatus": "SENT | READ",
  "readers": [ { "userId": "UUID", "readAt": "ISO-8601 (UTC) veya null" } ],
  "pending": [ { "userId": "UUID" } ]
}
```
- **Uygun okuyucu:** aktif üye, gönderen değil ve mesajı görebilen (`visible_from_seq <= seq`) kişi. Mesajdan sonra katılan, ayrılan/çıkarılan ve çıkarılıp geri eklenerek mesajı göremeyen kişi listelerde yer almaz.
- `readers`: `last_read_seq >= seq` olan uygun okuyucular, `readAt` değerine göre yeniden eskiye; saati bilinmeyenler (`null`) en sonda. `pending`: henüz okumamış uygun okuyucular, katılma sırasıyla.
- `readAt`, mesajı kapsayan okuma aralığının zamanıdır. V133 öncesinde okunmuş mesajlar için aralık yoktur (geçmişe dönük doldurma yapılmadı), bu durumda `readAt` `null` döner.
- `readStatus` geçmiş ucuyla **aynı** su seviyesi formülünden gelir, listelerden türetilmez. Bu yüzden mesajın tüm uygun okuyucuları ayrılmış ve yerlerine yalnız sonradan katılanlar gelmişse `readStatus` `READ`, `readers` ve `pending` boş döner (kabul edilmiş uç durum, testli).
- Birebir sohbette de çalışır; listeler tek kişiden oluşur. Grup üye sınırı (100) nedeniyle sayfalama yoktur.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 403: Aktif üyesiniz ama mesajın göndereni değilsiniz (`NOT_MESSAGE_SENDER`)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`; eski üyenin kendi eski mesajı için sorgusu dahil). Mesaj bu sohbette değil, hiç yok, katılımınızdan önce olduğu için ya da benden sildiğiniz için göremiyorsunuz (`MESSAGE_NOT_FOUND`); var olan ile olmayan arasında fark sızdırılmaz, bu durumlarda `403` değil `404` döner
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reads

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `MessageReadsTest` 8 test; messaging-service 411 test PASS). Gateway üzerinden gerçek kullanıcılarla: NOT VERIFIED.

### MESSAGING — Okundu işaretle (MSG-13, MSG-11)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/read

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi (yalnız kendi okuma işaretçisi)

#### Path Parameters
- conversationId: UUID, zorunlu

#### Request Body
```json
{
  "seq": "long, zorunlu, ≥ 0 — okunan son mesajın sırası"
}
```

#### Response — 200
```json
{ "conversationId": "UUID", "lastReadSeq": 7, "unreadCount": 0 }
```
`unreadCount` sohbet listesindeki gibi en çok `100`'dür (`99+`).
İşaretçi yalnız ileri gider (daha küçük `seq` yan etkisizdir) ve sohbetteki son mesajın ötesine geçmez. Sözleşme MSG-11 ile değişmedi; işaretçi **gerçekten ilerlediğinde** (MSG-11) eski işaretçi + 1'den yeni işaretçiye tek bir okuma aralığı (okuma saatiyle) yazılır ve commit sonrası `read` akış olayı gönderilir. İlerlemeyen çağrı (aynı `seq`, geri gitme, son mesajın ötesi) satır ve olay üretmez. Eşzamanlı çağrılar üye satırı kilidiyle sıralanır; aralıklar çakışmaz, boşluk bırakmaz.

#### Hata Durumları
- 400: Eksik/negatif `seq` (`VALIDATION_FAILED`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/read

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; messaging-service 411 test PASS)

### MESSAGING — Mesajı sil: benden / herkesten (MSG-25, MSG-26)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/messaging/conversations/{conversationId}/messages/{messageId}?scope=me|everyone

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi + mesajı görebilen (bkz. ortak kurallar). `scope=everyone` için ayrıca: mesajın göndereni ya da grupta `OWNER`/`ADMIN` (yönetici başka yöneticinin ve sahibin mesajını da silebilir); birebir sohbette yalnız gönderen.

#### Path / Query Parameters
- conversationId: UUID, zorunlu
- messageId: UUID, zorunlu
- scope: `me` | `everyone`, zorunlu

#### Response — 204
- **`me` (MSG-25):** mesaj yalnız sizin görünümünüzden kalkar (kendi ya da başkasının, herkesten silinmiş olsa da). İdempotent. Geri alma yok. Okundu bilgisi değişmez (gizlemek okumak değildir). Sizin akışlarınıza `message_hidden` gider.
- **`everyone` (MSG-26):** gönderimden sonraki **48 saat** içinde (`ltz.messaging.messages.delete-for-everyone-window`). Tek transaction'da, mesaj satırı kilitliyken: gövde ve GIF kaydı temizlenir, görsel bağlantısı silinir ve içeriğe başka bağlantı (iletilmiş kopya) kalmadıysa içerik baytları da silinir, tepkiler silinir. Satır kalır: `seq`, okunmamış sayısı ve okundu bilgisi bozulmaz. İletilmiş kopyalar etkilenmez; bu mesaja verilmiş yanıtların alıntısı `deleted: true` olur. İdempotent (zaten silinmişse `204`). Mesajı görebilen ve benden silmemiş aktif üyelere `message_deleted` gider.

#### Hata Durumları
- 400: `scope` yok ya da geçersiz (`INVALID_DELETE_SCOPE`)
- 401: Kimlik yok/geçersiz
- 403: Herkesten silme yetkiniz yok (`NOT_ALLOWED_TO_DELETE`)
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); mesajı göremiyorsunuz (`MESSAGE_NOT_FOUND`)
- 422: 48 saatlik süre doldu (`DELETE_WINDOW_EXPIRED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages/{messageId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `MessageHideTest` 8, `MessageDeleteForEveryoneTest` 9 test). Gateway üzerinden gerçek kullanıcılarla: NOT VERIFIED.

### MESSAGING — Mesaja tepki ver / kaldır (MSG-23)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reaction
DELETE /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reaction

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi + mesajı görebilen. Mesaj herkesten silinmemiş olmalı. Kendi mesajınıza da tepki verilebilir.

#### Request Body (PUT)
```json
{ "emoji": "string, zorunlu, tek emoji, en fazla 32 UTF-16 birimi" }
```
- Kişi başına mesaj başına **tek** tepki: yeni tepki öncekinin yerine yazılır.
- `emoji` **tek bir emoji** olmalı: tek grafem kümesi (ZWJ dizileri, ten rengi, bayraklar, keycap dahil). Harf, rakam (keycap dışında), boşluk, kontrol karakteri, eşlenmemiş vekil ve birden çok emoji reddedilir. Sabit liste yoktur.

#### Response
- PUT **200**: güncel özet `{ "summary": [ { "emoji": "❤️", "count": 1 } ], "mine": "❤️" }`
- DELETE **204**: tepkiniz kaldırıldı ya da zaten yoktu.
- Değişiklik mesajı görebilen ve benden silmemiş aktif üyelere `reaction` olayıyla gider (alıcıya göre `mine`). Kaldırılacak tepki yoksa olay gitmez.
- Oran sınırı: kullanıcı başına dakikada 60 tepki değişikliği (`ltz.messaging.reactions.max-per-minute`; bellekte, örnek başına).

#### Hata Durumları
- 400: Eksik/uzun `emoji` (`VALIDATION_FAILED`); tek emoji değil (`INVALID_REACTION`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); mesajı göremiyorsunuz (`MESSAGE_NOT_FOUND`)
- 422: Mesaj herkesten silinmiş (`MESSAGE_DELETED`)
- 429: Tepki oranı aşıldı (`TOO_MANY_REACTIONS`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reaction

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL; `MessageReactionTest` 8, `ReactionEmojiTest` 23 test).

### MESSAGING — Mesajın tepkileri (MSG-23)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reactions

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi + mesajı görebilen (sohbetin her üyesi görür, WhatsApp gibi).

#### Response — 200
```json
{ "messageId": "UUID", "reactions": [ { "userId": "UUID", "emoji": "👍", "reactedAt": "ISO-8601 (UTC)" } ] }
```
Yeniden eskiye. Herkesten silinmiş mesajda boş liste. Grup üye sınırı (100) nedeniyle sayfalama yoktur.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); mesajı göremiyorsunuz (`MESSAGE_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/reactions

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `MessageReactionTest`).

### MESSAGING — Sohbet sabitle / kaldır

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/pin
DELETE /api/v1/messaging/conversations/{conversationId}/pin

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Yalnız isteyenin kendi listesini etkiler.

#### Response — 204
İki yön de idempotenttir. Kullanıcı başına en fazla 3 sabit sohbet; ayrılınan ya da çıkarılınan sohbetin sabiti düşer.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 409: Üç sohbet zaten sabit (`PINNED_CONVERSATION_LIMIT_REACHED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/pin

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `PinTest`).

### MESSAGING — Mesaj sabitle / kaldır / listele

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/pin
DELETE /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/pin
GET /api/v1/messaging/conversations/{conversationId}/pins

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi + mesajı görebilen. Her üye sabitleyebilir ve kaldırabilir; sabit sohbete ortaktır.

#### Response
- PUT / DELETE **204**: idempotent. Sohbet başına en fazla 3 sabit mesaj; dördüncüsü **en eski sabitlenenin** yerini alır. Herkesten silinen mesajın sabiti kalkar.
- GET **200**: `{ "items": [ Message ], "marks": [ { "messageId": "uuid", "pinnedBy": "uuid", "pinnedAt": "ISO-8601 (UTC)" } ] }`, en son sabitlenen önce; `marks` sohbetteki "… bir mesaj sabitledi" satırı içindir. Yalnız isteyenin görebildiği ve benden silmediği mesajlar.
- Sabit mesajlar değişince aktif üyelere `pins` olayı gider.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: `CONVERSATION_NOT_FOUND`, `MESSAGE_NOT_FOUND`
- 422: Mesaj herkesten silinmiş (`MESSAGE_DELETED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/pins

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `PinTest`).

### MESSAGING — Sohbeti sessize al / sesi aç

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/mute
DELETE /api/v1/messaging/conversations/{conversationId}/mute

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Yalnız isteyeni etkiler.

#### Response
**204**, iki yön de idempotent. Sessiz sohbet `GET /unread-count` toplamına eklenmez ve o üye `MessageSent` olayının `recipientIds` listesine girmez; liste satırındaki `unreadCount` sayılmaya devam eder (`muted: true`).

#### Hata Durumları

- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/mute

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `ChatSettingsTest`).

### MESSAGING — Sohbeti sil (yalnız kendinden)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/messaging/conversations/{conversationId}

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi. Yalnız isteyeni etkiler.

#### Response
**204**. Üyenin görünürlük sınırı (`visible_from_seq`) ileri alınır: o ana kadarki mesajlar, medya ve sabitler **yalnız ona** görünmez; sabitlenmiş sohbetin sabiti kalkar. Sohbet, yeni mesaj gelene kadar listede yer almaz. Üyelik ve diğer üyelerin görünümü değişmez; karşı tarafa "Okundu" üretilmez.

#### Hata Durumları

- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `ChatSettingsTest`).

### MESSAGING — Sohbet medyası

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/media

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi

#### Query Parameters
- before: int64, isteğe bağlı; bu `seq`'ten eskiler
- limit: int, isteğe bağlı; mesaj geçmişiyle aynı varsayılan ve sınır

#### Response
**200** `{ "items": [ Message ], "hasMore": false }`: isteyenin görebildiği, silinmemiş `IMAGE`, `GIF` ve `VOICE` mesajları, yeniden eskiye. `type` (isteğe bağlı, `IMAGE`/`GIF`/`VOICE`) tek kategoriyi döner.

#### Hata Durumları
- 400: `INVALID_MEDIA_TYPE`, `INVALID_PAGE_SIZE`, `MALFORMED_REQUEST`
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/media

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `ChatSettingsTest`).

### MESSAGING — Sohbette ara

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/search

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi

#### Query Parameters
- q: string, zorunlu, kırpıldıktan sonra 2–100 karakter; büyük/küçük harf ayırmaz, `%` ve `_` düz metindir
- before: int64, isteğe bağlı; bu `seq`'ten eskiler
- limit: int, isteğe bağlı; mesaj geçmişiyle aynı varsayılan ve sınır

#### Response
**200** `{ "items": [ Message ], "hasMore": false }`: metni ya da açıklaması eşleşen, isteyenin görebildiği mesajlar, yeniden eskiye.

#### Hata Durumları
- 400: `INVALID_SEARCH_QUERY`, `INVALID_PAGE_SIZE`, `MALFORMED_REQUEST`
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/search

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `ChatSettingsTest`).

### MESSAGING — Mesajı ilet (MSG-20)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/forward

#### Yetkilendirme
Authenticated + kaynak sohbetin aktif üyesi + mesajı görebilen; **her hedefte** aktif üye ve birebir hedefte engel olmamalı (MSG-15). Mesaj herkesten silinmemiş olmalı.

#### Request Body
```json
{
  "clientMessageId": "string, zorunlu, 1–64 karakter [A-Za-z0-9_-] (istek başına tekil)",
  "targetConversationIds": ["UUID", "... 1–5 farklı sohbet"]
}
```

#### Response — 201 / 200
`{ "messages": [ Message, ... ] }` — hedef sırasıyla.
- **Hepsi ya da hiçbiri:** hedeflerden biri uygun değilse hiçbir hedefe gönderilmez. Kaynak sohbet de hedef olabilir.
- Her hedefte iletenin **yeni** mesajı oluşur (yeni `seq`, `MessageSent` outbox olayı, `message` akış olayı); gönderim oran sınırına her hedef bir mesaj olarak sayılır. Kopyalanan: tür, gövde, GIF kaydı, görsel; kopyalanmayan: yanıt referansı, tepkiler, okundu bilgisi. `forwarded: true`; 5. iletimden sonra `forwardedManyTimes: true`. Orijinal gönderen kopyada **tutulmaz ve dönmez**.
- **Görsel baytları kopyalanmaz:** hedefte aynı içeriğe yeni bir bağlantı açılır; `attachment.url` hedef sohbetin yoludur. Orijinal herkesten silinse de kopya indirilebilir kalır; içerik ona bağlı son mesajla birlikte silinir. İletilen bağlantılar yükleme oranına sayılmaz.
- **201** yeni iletme. **200** aynı `clientMessageId`, kaynak ve hedeflerle yeniden deneme: mevcut kopyalar döner, çift mesaj oluşmaz (hedef başına istemci kimliği istek kimliğinden türetilir).

#### Hata Durumları
- 400: 0 ya da 5'ten fazla hedef, geçersiz `clientMessageId` (`VALIDATION_FAILED`); aynı hedef iki kez (`DUPLICATE_FORWARD_TARGET`)
- 401: Kimlik yok/geçersiz
- 403: Birebir hedefte engel var (`MESSAGING_NOT_ALLOWED`)
- 404: Kaynak ya da hedef sohbet yok veya aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`); kaynak mesajı göremiyorsunuz (`MESSAGE_NOT_FOUND`)
- 409: Aynı istek eşzamanlı iki kez geldi (`CLIENT_MESSAGE_ID_REUSED`)
- 422: Kaynak mesaj herkesten silinmiş (`MESSAGE_DELETED`)
- 429: Gönderim oranı aşıldı (`TOO_MANY_MESSAGES`); hiçbir hedefe yazılmaz
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/messages/{messageId}/forward

Diğer mikroservisler:
Birebir hedeflerde social-service engel sorgusu. `MessageSent` olayı her kopya için outbox'a (teslim hedefi bekliyor).

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `MessageForwardTest` 10 test).

### MESSAGING — Grup adını değiştir

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/messaging/conversations/{conversationId}/title

#### Yetkilendirme
Authenticated + grubun `OWNER` ya da `ADMIN` üyesi.

#### Request Body
```json
{ "title": "Sabah Takımı" }
```
`title`: zorunlu, en çok 100 karakter, kontrol karakteri içeremez; kırpılarak kaydedilir.

#### Response
**200**: güncel sohbet ayrıntısı. Sohbetin listedeki sırası değişmez; commit sonrası aktif üyelerin akışına `conversation` olayı gider.

#### Hata Durumları

- 400: Geçersiz başlık
- 409: Sohbet grup değil (`GROUP_CONVERSATION_REQUIRED`)
- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 403: Rol yetersiz (`INSUFFICIENT_GROUP_ROLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/title

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `GroupRenameTest`). Arayüz birim testli.

### MESSAGING — Çevrimiçi üyeler

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend (açık sohbet için 30 sn'de bir)

#### Endpoint
GET /api/v1/messaging/conversations/{conversationId}/presence

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi.

#### Response
**200**
```json
{ "online": ["UUID"] }
```
Sohbetin, son 75 sn içinde görülen (okunmamış sayısı sorgusu, çevrimiçi sorgusu ya da "yazıyor" sinyali) **diğer** aktif üyeleri. İki kişi arasında herhangi yönde engel varsa birbirlerini görmezler; engel durumu öğrenilemezse liste boş döner (fail-closed). Sohbeti olmayan biri kimsenin durumunu göremez. **Sınırlama:** bilgi bellekte, örnek başınadır; birden çok messaging örneğinde eksik görünebilir.

#### Hata Durumları

- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/presence

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (`PresenceTest`, `PresenceTrackerTest`).

### MESSAGING — "Yazıyor" sinyali

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend (yazarken en çok 3 sn'de bir)

#### Endpoint
POST /api/v1/messaging/conversations/{conversationId}/typing

#### Yetkilendirme
Authenticated + sohbetin aktif üyesi.

#### Response
**204**. İçerik gönderilmez ve saklanmaz. Diğer aktif üyelerin akışına `typing` olayı gider (engelli çiftler hariç; engel durumu öğrenilemezse gitmez).

#### Hata Durumları

- 401: Kimlik yok/geçersiz
- 404: Sohbet yok ya da aktif üyesi değilsiniz (`CONVERSATION_NOT_FOUND`)
- 429: Dakikada 60 sinyal aşıldı (`TOO_MANY_TYPING_SIGNALS`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/conversations/{conversationId}/typing

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `PresenceTest`).

### MESSAGING — Arkadaşların çevrimiçi durumu

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend (Arkadaşlar ekranı, 30 sn'de bir)

#### Endpoint
GET /api/v1/messaging/presence?userIds={uuid,uuid,...}

#### Yetkilendirme
Authenticated

#### Query Parameters
- userIds: UUID listesi, zorunlu, 1–50

#### Response
**200**
```json
{ "online": ["UUID"] }
```
Sorulanlardan hem **arkadaş** olan hem son 75 sn içinde görülen kişiler. Arkadaş olmayanlar listede yer almaz (durumları sızmaz). Arkadaşlık social-service'ten sorulur (`POST /internal/v1/friends/check`). Bilgi bellekte, örnek başınadır.

#### Hata Durumları

- 400: Liste boş ya da 50'den uzun
- 401: Kimlik yok/geçersiz
- 503: Arkadaşlık öğrenilemedi (`PRESENCE_UNAVAILABLE`); arayüz durum yazmaz

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/presence

Diğer mikroservisler:
social-service `POST /internal/v1/friends/check`

#### Test Durumu
UNIT + INTEGRATION (`FriendPresenceTest`, `SocialFriendCheckClientTest`); gerçek yığında iki oturumla PASS.

### MESSAGING — Gerçek zamanlı mesaj akışı (MSG-09, MSG-11)

Durum: IMPLEMENTED (Gateway üzerinden canlı geçiş PASS, 2026-11-13)
Sorumlu: Umut
Tüketici servisler: Frontend (`EventSource`, `withCredentials: true`)

Karar ve gerekçe: [ADR 0001](decisions/0001-gercek-zamanli-mesajlasma.md).

Birden çok örnek (LTZ-UMT-MSG-07): olaylar PostgreSQL `LISTEN/NOTIFY` ile tüm örneklere aktarılır; istemci hangi örneğe bağlı olursa olsun olayı alır. Bir örneğin aktarım bağlantısı koparsa o örnekteki akışlar kapanır, istemci yeniden bağlanıp geçmişten eşitlenir. Kullanıcı başına akış sınırı (5) örnek başınadır.

#### Endpoint
GET /api/v1/messaging/stream

#### Yetkilendirme
Authenticated. Kullanıcı yalnız gönderim anında aktif üyesi olduğu sohbetlerin mesajlarını alır.

#### Response — 200 (`text/event-stream`)
```text
event:ready
data:{"heartbeatSeconds":4}

event:message
id:<conversationId>:<seq>
data:<Message JSON>

event:read
data:{"conversationId":"UUID","readerId":"UUID|null","readUpToSeq":5,"readAt":"ISO-8601|null","allReadUpToSeq":5}

event:message_deleted
data:{"conversationId":"UUID","messageId":"UUID","seq":5,"deletedAt":"ISO-8601"}

event:reaction
data:{"conversationId":"UUID","messageId":"UUID","summary":[{"emoji":"❤️","count":2}],"mine":"❤️|null"}

event:message_hidden
data:{"conversationId":"UUID","messageId":"UUID"}

event:pins
data:{"conversationId":"UUID"}

event:conversation
data:{"conversationId":"UUID"}

event:typing
data:{"conversationId":"UUID","userId":"UUID"}

:hb
```
- Yalnız **commit edilmiş** mesajlar iletilir; reddedilen/geri alınan mesaj gitmez. Gönderenin diğer açık akışları da alır.
- `message` olayı görsel/GIF mesajında `attachment` (indirme `url`'i dahil) ya da `gif` alanını taşır (MSG-17/22); görselin baytları akışa girmez, istemci `url`'den indirir.
- Akış token'ın bitişinde (en çok 30 dk) kapanır; `EventSource` yeniden bağlanır. İstemci yeniden bağlanınca sohbet listesini yeniler ve açık sohbet için `GET .../messages?after=<son seq>` ile kaçırdıklarını çeker. Mesaj DB'de olduğu için kaybolmaz.
- Her 4 sn'de kalp atışı (`:hb`). Başlıklar: `Cache-Control: no-store`, `X-Accel-Buffering: no`.
- Kullanıcı başına en fazla 5 eşzamanlı akış.
- **`message` olayının yükü** geçmiş ve gönderim uçlarındaki `Message` ile aynıdır ve **alıcı başına** kurulur: `replyTo` alıcının görünürlüğüne, `deletableForEveryoneUntil` alıcının rolüne göre değişir (MSG-19/24).
- **`message_deleted` (MSG-26):** mesaj herkesten silinince, mesajı görebilen ve benden silmemiş aktif üyelere. İçerik taşımaz; istemci mesajı "Bu mesaj silindi" yapar.
- **`reaction` (MSG-23):** tepki konunca, değişince ya da kalkınca, mesajı görebilen ve benden silmemiş aktif üyelere; `mine` alıcının kendi tepkisidir.
- **`pins`:** sohbetin sabit mesajları değişince aktif üyelere; istemci `GET .../pins` ile listeyi yeniden çeker.
- **`conversation`:** grup adı değişince aktif üyelere; istemci sohbet ayrıntısını yeniden çeker.
- **`typing`:** bir üye yazarken diğer aktif üyelere; kalıcı değildir, istemci 5 sn sonra ya da o üyeden mesaj gelince kaldırır.
- **`message_hidden` (MSG-25):** benden silmede yalnız silenin kendi açık akışlarına (diğer cihazlar).
- Bu olaylar `id` taşımaz; eski mesajları değiştirdikleri için `after` eşitlemesi kapsamaz. Olay kaçarsa istemci yeniden bağlanınca açık sohbetin son sayfasını yeniden çeker (ADR 0001).
- **`message` olayında `readStatus` (MSG-11):** mesajın göndereni kendi akışında `SENT` alır; diğer üyeler `null` alır (alan yalnız isteyenin kendi mesajında doludur).
- **`read` olayı (MSG-11):** bir üyenin okuma işaretçisi gerçekten ilerlediğinde (`POST .../read` ya da kendi mesajını göndermesi), commit sonrası ve en iyi çabayla gönderilir. `id` yoktur. **Yalnız o aralıkta mesajı olan, hâlâ aktif göndericiye** gider (alıcının kendi görünürlük sınırının altındaki mesajları sayılmaz); okuyucuya gitmez, aralıkta mesajı olmayan üye almaz (başkasının mesajının okunduğu sızmaz). Yük alıcı başına kırpılır ve içerik taşımaz:
  - `readerId`, `readAt`: okuyan üye ve okuma saati.
  - `readUpToSeq`: alıcının, okunan aralıktaki en büyük **kendi** `seq`'i (okuyucu alıcının mesajlarını bu `seq`'e kadar okudu).
  - `allReadUpToSeq`: alıcının, su seviyesine (tüm uygun okuyucuların okuduğu sınır) kadarki en büyük kendi `seq`'i; yoksa `0`. İstemci kendi mesajlarından `seq <= allReadUpToSeq` olanları `READ` yapar.
  - Ham işaretçi ve ham su seviyesi gönderilmez. Okuyucunun yeni katıldığı ilk okumada, görmediği önceki mesajlar için olay üretilmez.
- **Ayrılma/çıkarma (MSG-11):** bir üye gruptan ayrılınca ya da çıkarılınca kalan göndericilerin su seviyesi yükselebilir. Durumu `SENT`'ten `READ`'e geçen göndericilere aynı `read` olayı gider; `readerId`, `readUpToSeq`, `readAt` `null`, yalnız `allReadUpToSeq` doludur. Ayrılan/çıkarılan kişi bu olayı almaz.
- **En iyi çaba:** olay kaçarsa istemci geçmiş ucundan (`readStatus`) eşitlenir. İki üye aynı mesajı eşzamanlı okursa her işlem su seviyesini diğerinin commit öncesi işaretçisiyle hesapladığı için iki olay da eski `allReadUpToSeq` taşıyabilir; gönderen sonraki geçmiş/liste çekimine kadar `SENT` görür (bilinen sınırlama, bkz. ADR 0001).

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 429: Açık akış sınırı dolu (`TOO_MANY_STREAMS`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/messaging/stream

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (servis içi uçtan uca akış MockMvc + gerçek PostgreSQL; `SseMessageHubTest` birim; `read` olayı `ReadReceiptStreamTest` 16 test). Gateway üzerinden canlı (2026-11-13, Node HTTP istemcisi): `text/event-stream`, `ready`, mesaj alıcıya 70–170 ms'de, `read` olayı gönderene ulaşır; 9 sn boşta akış kalp atışıyla açık kalır (Gateway okuma zaman aşımı 5 sn). İki gerçek örnek: akış ikinci örnekte, mesaj Gateway'den birinci örneğe gönderildi → ikinci örnekteki akışa ulaştı (PASS). Tarayıcı `EventSource` ile: arayüz yazıldı (`frontend/src/features/messaging`, `docs/service-docs/docs-messaging/TASK-09.md`; olay işleme ve yeniden bağlanma birim testli), gerçek yığınla canlı NOT VERIFIED.

### MESSAGING — Giden olay sözleşmeleri (MSG-16)

Durum: IMPLEMENTED (üretici + relay + notification-service alıcısı)
Sorumlu: Umut
Tüketici servisler: notification-service

Olay mesajla **aynı transaction'da** `outbox_events` tablosuna yazılır: mesaj kaydedildiyse olay da vardır, mesaj geri alındıysa olay da yoktur. Mesaj kaydı bildirim tesliminden bağımsızdır (MSG-27). Zarf: `eventId`, `eventType`, `eventVersion`, `occurredAt` (UTC), `producer: "messaging-service"`, `aggregateId` (= `conversationId`), `payload`.

| Olay | Ne zaman | `payload` | Tüketici |
| --- | --- | --- | --- |
| `MessageSent` v1 | Yeni mesaj kaydedildi (yeniden denemede üretilmez) | `messageId`, `conversationId`, `conversationType` (`DIRECT`\|`GROUP`), `seq`, `senderId`, `recipientIds` (gönderen dışındaki aktif üyeler) | notification (alıcılara bildirim) |

Yük **mesaj içeriği ve önizleme taşımaz** (SECURITY.md §6); bildirimde önizleme gösterilecekse gizlilik kararıyla ayrıca tasarlanır.

**Teslim (LTZ-UMT-MSG-08):** Relay 5 sn'de bir zamanı gelmiş `PENDING` olayları `FOR UPDATE SKIP LOCKED` ile alır (birden çok örnekte aynı olay iki kez alınmaz), kira süresi (1 dk) kadar öteler ve teslimi transaction dışında yapar. En az bir kez teslimdir; tüketici `eventId` ile tekilleştirir. Başarı `SENT`; hata üstel geri çekilme (30 sn → en çok 1 sa), 10. denemede `FAILED` (el ile müdahale). Uç ekip standardıdır (architecture.md §6.2; user ve community alıcılarıyla aynı): `POST {NOTIFICATION_SERVICE_URL}/internal/events`, Auth'tan `clientId: "messaging-service"`, `audience: "notification-service"` ile alınan 60 sn'lik token (`scope=events:ingest`, `sub=svc:messaging-service`). 2xx dışı her yanıt (3xx dahil) teslim sayılmaz.

Adaptör `ltz.messaging.outbox.adapter`: **`notification` (varsayılan)** — yukarıdaki teslim; `unavailable` — relay olay almaz, deneme hakkı yanmaz. Yeni ENV yoktur. Gizli anahtar (`AUTH_MESSAGING_SERVICE_CLIENT_SECRET`) yoksa relay yine olay almaz. Sohbeti sessize alan üyeler `recipientIds` içinde yer almaz.

**Saklama:** her mesaj bir olay ürettiği için `occurredAt`'i 7 günden eski olaylar **durumdan bağımsız** silinir (10 dk'da bir, tur başına en çok 5000; `ltz.messaging.outbox.retention`). Eski bir "yeni mesaj" bildiriminin değeri yoktur; hedef geç açılırsa yalnız son 7 günün olayları teslim edilir. Hesap silmede hesabın izi outbox'tan ayrıca temizlenir (bkz. "Hesap verisi silme").

Alıcı: NOTIFICATION → "Olay alımı". Auth çifti: `messaging-service → notification-service: events:ingest`.

#### Test Durumu
INTEGRATION (gerçek PostgreSQL; `MessageSendTest`: olay tek kez yazılır, içerik taşımaz, alıcılar gönderen dışındaki aktif üyeler, engelli/ret durumunda olay yok; `OutboxRelayTest` 8: teslim `SENT`, hata geri çekilmesi ve 10. denemede `FAILED`, bir olayın hatası diğerini engellemez, alınan olay ikinci kez alınmaz, hazır olmayan yayıncı deneme hakkı yakmaz, 7 günden eski olaylar silinir, gönderilen mesajın olayı uçtan uca teslim edilir) + UNIT (`NotificationEventPublisherTest` 8: uç, token hedefi, zarf, hatalarda teslim yok, iletide yük/token yok). Canlı DEV: varsayılan adaptörle olay `PENDING`, deneme 0 (PASS). notification-service alıcısı servis içi testli.

## LFP

Sorumlu: Umut · Gateway: `/api/v1/lfp/**` · Görevler: LFP-

Ortak kurallar (aşağıdaki tüm LFP uçları için; görevler LTZ-UMT-LFP-01 (LFP-01..09), LTZ-UMT-LFP-02 (LFP-10..15) ve LTZ-UMT-LFP-03 (LFP-16..18)):
- **Engel (LFP-17):** Engel verisi social-service'tedir; LFP saklamaz, her okumada `POST /internal/v1/blocks/check` ile sorar (sayfa başına tek toplu çağrı). İki kullanıcı arasında **herhangi bir yönde** engel varsa: birbirlerinin ilanları aktif listede görünmez, ilan detayı ve iletişim `404 LISTING_NOT_FOUND` döner (ilanın varlığı sızdırılmaz). Kullanıcının kendi ilanları için Social'a sorulmaz. Engel durumu öğrenilemezse (Auth gizli anahtarı yok, Auth/Social ulaşılamaz ya da yanıt eksik) liste, detay ve iletişim **fail-closed** `503 BLOCK_CHECK_UNAVAILABLE` döner; ilan oluşturma/güncelleme/kapatma ve "kendi ilanlarım" etkilenmez. Engel kalkınca ilanlar yeniden görünür.
- Tüm uçlar `Authorization: Bearer <access token>` (kullanıcı token'ı, `typ=at+jwt`) ister; Gateway tarayıcı çerezini Bearer'a çevirir. Token servis tarafında Auth'un JWKS anahtarıyla yeniden doğrulanır (RS256, `iss`, `aud`, `typ=at+jwt`, `exp`/`nbf`/`iat`/`sub` zorunlu, 30 sn saat payı). Servis token'ı (`svc+jwt`) bu uçlarda geçmez. Misafir ilan göremez (ürün kararı, 2026-11-13).
- `userId` yalnız token'ın `sub` alanından alınır; gövdedeki kimlik (`ownerId` vb.) güvenilmez: gövdedeki bilinmeyen alan `400 MALFORMED_REQUEST`.
- Kimliksiz/geçersiz token `401 UNAUTHENTICATED`. Hata gövdesi `ProblemDetail` + `code`; doğrulama hatalarında `errors: [{field, code}]` döner, gönderilen değer geri yansıtılmaz. İstek gövdesi en fazla 8 KB (`413 PAYLOAD_TOO_LARGE`).
- Oyun ve kullanıcılar yalnız kimlikle (REF) tutulur. Sahibin görünen adı/avatarı LFP'de yoktur; istemci `USER — Toplu profil kartı` ucundan alır.
- **Frontend (2026-11-24):** Takım Bul sayfaları `/{locale}/takim-bul` (`/find-team`), `/ilan-olustur`, `/ilanlarim`, `/{listingId}/duzenle`; `frontend/src/features/lfp`. Yukarıdaki tüm kullanıcı uçlarını tüketir; kart kapakları game-service toplu kartından, sahip adı user-service toplu profil kartından gelir; "Mesaj Gönder" `contact` ucundan sonra mesajlar sayfasına (`/mesajlar?to=`) gider. Ayrıntı `docs/service-docs/docs-lfp/TASK-05.md`.
- İlan kaynağı (`Listing`) tek tip yanıt döner:
  ```json
  {
    "id": "UUID",
    "ownerId": "UUID",
    "gameId": "UUID",
    "gameTitle": "string — ilan açılırken game-service'ten alınan ad (anlık görüntü)",
    "platform": "PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | OTHER",
    "skillLevel": "string (1–50) veya null — belirtilmedi",
    "roles": ["string (1–30)", "... 1–5 adet, sıralı"],
    "playersNeeded": "int 1–50",
    "playTimeStart": "ISO-8601 (UTC) veya null",
    "playTimeEnd": "ISO-8601 (UTC) veya null",
    "micRequired": "boolean",
    "description": "string (10–1000, düz metin; satır sonu korunur)",
    "status": "OPEN | CLOSED | EXPIRED",
    "expiresAt": "ISO-8601 (UTC)",
    "createdAt": "ISO-8601 (UTC)",
    "updatedAt": "ISO-8601 (UTC)",
    "closedAt": "ISO-8601 (UTC) veya null",
    "version": "long — güncelleme isteğinde geri gönderilir"
  }
  ```
  Metinler düz metindir (HTML işlenmez). Baştaki/sondaki boşluk atılır; uzunluk karakter (code point) olarak sayılır; kontrol ve görünmez biçim karakterleri reddedilir (açıklamada yalnız satır sonu ve sekme serbest, emoji birleştiricisi U+200D serbest).
- **Durumlar (LFP-14):** `OPEN → CLOSED` (sahip kapatır), `OPEN → EXPIRED` (süre dolar). Kapanmış ya da süresi dolmuş ilan yeniden açılmaz ve güncellenemez. `status` her yanıtta **okuma anındaki** durumdur: süresi geçmiş ama zamanlayıcının henüz işaretlemediği ilan da `EXPIRED` döner ve aktif listelerde görünmez (LFP-15).
- **Süre dolumu (LFP-15):** zamanlayıcı dakikada bir süresi dolan açık ilanları kalıcı olarak `EXPIRED` yapar (`ltz.lfp.expiry.*`; parti 500, `FOR UPDATE SKIP LOCKED`, birden çok örnekte güvenli). Sürüm artar; aynı anda gelen sahip güncellemesi `409` alır.
- **Sayfalama:** liste uçları en yeni önce (`createdAt desc, id desc`) ve keyset imleciyle ilerler: `limit` (varsayılan 20, 1–50; aralık dışı `400 INVALID_PAGE_SIZE`), `cursor` (önceki yanıtın `nextCursor`'u; opak, bozuksa `400 INVALID_CURSOR`). Sonraki sayfa aynı süzgeçlerle istenir. Yanıt: `{ "items": [Listing], "nextCursor": "string veya null" }`.

### LFP — İlan oluştur (LFP-01..09, LFP-15)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/lfp/listings

#### Yetkilendirme
Authenticated (sahip = token sahibi)

#### Request Body
```json
{
  "gameId": "UUID, zorunlu — LTZ kataloğundaki oyun (LFP-02)",
  "platform": "PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | OTHER, zorunlu (LFP-03)",
  "skillLevel": "string, opsiyonel — rank/seviye/deneyim beklentisi; boş = belirtilmedi (LFP-04)",
  "roles": ["string", "zorunlu, 1–5 rol ya da oyuncu tipi (LFP-05)"],
  "playersNeeded": "int, zorunlu, 1–50 (LFP-06)",
  "playTimeStart": "ISO-8601, opsiyonel — planlanan başlangıç (LFP-07)",
  "playTimeEnd": "ISO-8601, opsiyonel — yalnız başlangıçla birlikte (LFP-07)",
  "micRequired": "boolean, zorunlu (LFP-08)",
  "description": "string, zorunlu, 10–1000 (LFP-09)",
  "durationHours": "int, opsiyonel, 1–168; verilmezse 24 (LFP-15)"
}
```
Kurallar:
- **Oyun (LFP-02):** game-service'in herkese açık kart ucuyla doğrulanır; yalnız yayındaki (ACTIVE) kayıt kabul edilir. Tür `SOUNDTRACK`, `VIDEO`, `HARDWARE`, `SOFTWARE` ise ilan açılmaz; `MAIN_GAME`, `DLC`, `DEMO`, `UNKNOWN` ve yeni türler kabul edilir. Oyun adı yanıttan alınıp temizlenir (kontrol karakteri boşluğa, en çok 500 karakter).
- **Platform (LFP-03):** sabit liste; oyunun game-service'teki platform verisine göre doğrulanmaz (o veri Steam kaynaklıdır, konsolları çoğu oyunda bilmez).
- **Roller (LFP-05):** büyük/küçük harf farkıyla tekrarlanan rol bir kez tutulur (ilk yazım ve sıra korunur).
- **Oyun zamanı (LFP-07):** başlangıç en çok 5 dk geçmişte olabilir (saat farkı payı) ve ilan bitmeden başlamalıdır; bitiş başlangıçtan sonradır ve aralık en çok 24 saattir.
- **Süre (LFP-15):** `expiresAt = createdAt + durationHours`. Süre sonradan değiştirilmez.
- **Kötüye kullanım:** kullanıcı başına aynı anda en çok **5 açık ilan** (süresi geçmiş ama henüz işaretlenmemiş ilan sayılmaz) ve son bir saatte en çok **10 yeni ilan** (kapatılanlar dahil). Sınırlar sahip başına advisory kilit altında denetlenir; eşzamanlı istekler sınırı aşamaz. Ayarlar: `ltz.lfp.listings.*`.
- Gövde kuralları game-service çağrılmadan önce denetlenir.

#### Response — 201
`Listing` (`status: OPEN`, `closedAt: null`). `Location: /api/v1/lfp/listings/{id}`.

#### Hata Durumları
- 400: Eksik/biçimsiz alan, bilinmeyen alan ya da platform (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); `INVALID_DESCRIPTION` (10 karakterden kısa ya da 1000'den uzun), `INAPPROPRIATE_LANGUAGE` (açıklama, seviye ya da rolde küfür; kelime bazlı liste, eksiksiz değildir; 14.12.2026), `INVALID_SKILL_LEVEL`, `INVALID_ROLES`, `INVALID_DURATION`, `INVALID_PLAY_TIME`, `PLAY_TIME_AFTER_EXPIRY`
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 409: Açık ilan sınırı (`OPEN_LISTING_LIMIT`)
- 413: İstek gövdesi 8 KB'yi aşıyor (`PAYLOAD_TOO_LARGE`)
- 422: Oyun katalogda yok ya da yayında değil (`GAME_NOT_FOUND`); katalog kaydı oyun değil (`GAME_NOT_PLAYABLE`)
- 429: Son bir saatte çok fazla ilan (`LISTING_RATE_LIMITED`)
- 503: game-service yanıt vermedi ya da yanıtı tutarsız (`GAME_CATALOG_UNAVAILABLE`); ilan açılmaz (fail-closed)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings

Diğer mikroservisler:
game-service `GET /api/v1/game/{gameId}/card` (RestClient, kimliksiz; `GAME_SERVICE_URL`, zaman aşımı 3 sn / 5 sn, yönlendirme izlenmez, otomatik tekrar yok). `404` → `GAME_NOT_FOUND`; diğer her durum → `GAME_CATALOG_UNAVAILABLE`.

#### Test Durumu
UNIT + INTEGRATION — testler yazıldı (gerçek PostgreSQL 17 / Testcontainers; `ListingCreateTest`, `ListingConcurrencyTest`, `FlywayMigrationTest`, `JwtValidationTest`, `RequestBodySizeLimitTest`, `ServiceBoundaryTest`, `ListingTest`, `ListingTextTest`; gerçek game-service istemcisi `GameServiceClientTest` ile MockRestServiceServer). PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49). Gerçek game-service ile uçtan uca: NOT VERIFIED.

### LFP — Aktif ilanları listele ve ara (LFP-10, LFP-11, LFP-15)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/lfp/listings

#### Yetkilendirme
Authenticated

#### Query Parameters
Tüm süzgeçler opsiyoneldir ve birlikte (VE) uygulanır; arama bu serviste yapılır.
- gameId: UUID — yalnız bu oyunun ilanları
- platform: `PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | OTHER` (bilinmeyen değer `400 MALFORMED_REQUEST`)
- skillLevel: string (en çok 50) — seviye metninde geçen ifade (büyük/küçük harf duyarsız). Seviyesi **belirtilmemiş** ilanlar da eşleşir (LFP-11 "seviye (belirtilmişse)": seviye beklentisi olmayan ilan her seviyeye açıktır)
- role: string (en çok 30) — ilanın rollerinden biriyle tam eşleşme (büyük/küçük harf duyarsız)
- playFrom / playTo: ISO-8601 (`Z` ile, ör. `2026-11-14T18:00:00Z`) — planlanan başlangıç bu aralıkta; oyun zamanı belirtilmemiş ilan zaman süzgecinde eşleşmez. `playFrom > playTo` `400 INVALID_FILTER`
- hourFrom / hourTo: tam sayı 0-23 — her gün için geçerli saat sınırları: planlanan başlangıcın `timeZone` dilimindeki saati `hourFrom:00` ve sonrası, `hourTo:00` (dahil) ve öncesi. Biri tek başına verilebilir; ikisi de verilip `hourFrom > hourTo` ise aralık gece yarısını aşar (ör. 22-2). İkisi aynıysa `400 INVALID_FILTER`. Oyun zamanı belirtilmemiş ilan eşleşmez
- timeZone: IANA bölge adı (ör. `Europe/Istanbul`) — saat sınırı verilince zorunlu; bilinmeyen ad ya da ofset (`+03:00`) `400 INVALID_FILTER`. Saat sınırı yoksa yok sayılır
- micRequired: boolean
- q: string (en çok 100) — oyun adında ya da açıklamada geçen ifade (büyük/küçük harf duyarsız; `%` ve `_` joker değil, düz karakterdir)
- limit: sayfa boyutu (ortak kurallar)
- page: tam sayı, 1-10000, varsayılan 1 — numaralı sayfa; aralık dışı `400 INVALID_FILTER`

Metin süzgeçlerinde kontrol karakteri ya da sınırı aşan uzunluk `400 INVALID_FILTER`; boş metin süzgeci yok sayılır.

#### Response — 200
`{ "items": [Listing], "nextCursor": null, "total": tam sayı }` — `items` yalnız okuma anında **açık** ilanlar (`status=OPEN` ve `expiresAt` gelecekte), en yeni önce. `total`, süzgeçlere uyan ve isteyene görünen ilanların sayısıdır; sayfa sayısı `ceil(total / limit)` ile bulunur. İsteyenle arasında engel olan sahiplerin ilanları sorgunun dışında bırakılır (LFP-17), bu yüzden son sayfa dışında her sayfa `limit` kadar ilan taşır. Son sayfadan sonrası boş `items` döner.

> 2026-12-14: `cursor` parametresi aramadan kaldırıldı, yerine `page` geldi. Tek tüketici Frontend'dir ve aynı değişiklikte güncellendi.

#### Hata Durumları
- 400: `INVALID_FILTER`, `INVALID_PAGE_SIZE`, `INVALID_CURSOR`, biçimsiz parametre (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings

Diğer mikroservisler:
social-service `POST /internal/v1/blocks/check` (her istekte süzgece uyan tüm sahipler 100'lük gruplarla sorulur; boş sonuçta çağrı yok). Token: Auth `POST /internal/v1/service-tokens` (`clientId: "lfp-service"`, `audience: "social-service"`, `scope=blocks:check`, 60 sn); gizli anahtar `AUTH_LFP_SERVICE_CLIENT_SECRET`.

#### Test Durumu
UNIT + INTEGRATION — `ListingSearchTest` (sıra, durumlar, sayfalama, her süzgeç ve birleşimi, joker kaçışı, geçersiz parametreler), `ListingExpiryTest`, `ListingPrivacyContactTest` (iki yönlü engel, engellilerin sayfa hesabından düşmesi, tek çağrı, fail-closed). PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — Kendi ilanlarım

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/lfp/listings/mine

#### Yetkilendirme
Owner (yalnız token sahibinin ilanları)

#### Query Parameters
- status: `OPEN | CLOSED | EXPIRED`, opsiyonel — okuma anındaki duruma göre (süresi geçmiş ama işaretlenmemiş ilan `EXPIRED` sayılır)
- limit, cursor: sayfalama (ortak kurallar)

#### Response — 200
`{ "items": [Listing], "nextCursor": "string veya null" }` — sahibin tüm durumlardaki ilanları, en yeni önce.

#### Hata Durumları
- 400: `INVALID_PAGE_SIZE`, `INVALID_CURSOR`, bilinmeyen `status` (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings/mine

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION — `ListingSearchTest.kendiIlanlarimTumDurumlarlaDurumSuzgeciOkumaAnindakiDurumaGore`. PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — İlan detayı

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/lfp/listings/{listingId}

#### Yetkilendirme
Authenticated

#### Path Parameters
- listingId: UUID, zorunlu

#### Response — 200
`Listing` — her durumdaki ilan döner; `status` okuma anındaki durumdur (arayüz kapalı/süresi dolmuş ilanı buna göre gösterir). Sahip kendi ilanını her zaman görür (Social'a sorulmaz).

#### Hata Durumları
- 400: Geçersiz UUID (`MALFORMED_REQUEST`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 404: İlan yok ya da sahibiyle aralarında engel var (`LISTING_NOT_FOUND`; ikisi ayırt edilmez)
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings/{listingId}

Diğer mikroservisler:
social-service `POST /internal/v1/blocks/check` (yalnız başkasının ilanında).

#### Test Durumu
INTEGRATION — `ListingSearchTest.detayHerDurumdaGorunurSuresiGecmisIlanExpiredDoner`, `ListingPrivacyContactTest`. PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — İlanı güncelle (LFP-12)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/lfp/listings/{listingId}

#### Yetkilendirme
Owner (yalnız ilan sahibi)

#### Path Parameters
- listingId: UUID, zorunlu

#### Request Body
Tam değiştirme: değiştirilebilen alanların hepsi gönderilir. Alan kuralları "İlan oluştur" ile aynıdır.
```json
{
  "platform": "PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | OTHER, zorunlu",
  "skillLevel": "string, opsiyonel",
  "roles": ["string", "zorunlu, 1–5"],
  "playersNeeded": "int, zorunlu, 1–50",
  "playTimeStart": "ISO-8601, opsiyonel",
  "playTimeEnd": "ISO-8601, opsiyonel",
  "micRequired": "boolean, zorunlu",
  "description": "string, zorunlu, 10–1000",
  "version": "long, zorunlu — son okunan ilandaki değer"
}
```
- `gameId` ve süre (`durationHours`, `expiresAt`) değişmez; gönderilirse bilinmeyen alan `400 MALFORMED_REQUEST`. Oyunu değiştirmek için yeni ilan açılır.
- Oyun başlangıcı değişmediyse "geçmişte olamaz" kuralı yeniden uygulanmaz (planlanan zamanı gelmiş açık ilanın açıklaması düzeltilebilir); değiştiyse yeni başlangıç geçmişte olamaz. Başlangıç yine ilan bitişinden önce olmalıdır.

#### Response — 200
Güncel `Listing` (`version` bir artar).

#### Hata Durumları
- 400: Alan kuralları (oluşturmayla aynı kodlar), bilinmeyen alan, eksik `version`
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 403: İlan başkasının (`NOT_LISTING_OWNER`); değişiklik yapılmaz
- 404: İlan yok (`LISTING_NOT_FOUND`)
- 409: İlan kapalı ya da süresi dolmuş (`LISTING_NOT_OPEN`); `version` güncel değil ya da aynı anda değişti (`CONCURRENT_MODIFICATION`)
- 413: İstek gövdesi 8 KB'yi aşıyor
- 500: Beklenmeyen sunucu hatası

Denetim sırası: varlık (404) → sahiplik (403) → açık mı (409 `LISTING_NOT_OPEN`) → sürüm (409 `CONCURRENT_MODIFICATION`) → alan kuralları.

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings/{listingId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION — `ListingUpdateCloseTest` (sahip/başkası/yok, sürüm, değişmeyen alanlar, oyun zamanı kuralları, rol sırası), `ListingTest`. PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — İlanı kapat (LFP-13, LFP-14)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/lfp/listings/{listingId}/close

#### Yetkilendirme
Owner (yalnız ilan sahibi)

#### Path Parameters
- listingId: UUID, zorunlu

#### Response — 200
`Listing` (`status: CLOSED`, `closedAt` dolu). **İdempotent:** zaten kapalı ilan değişmeden döner. Kapanan ilan aktif listelerden çıkar ve sahibin açık ilan sınırından düşer.

#### Hata Durumları
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 403: İlan başkasının (`NOT_LISTING_OWNER`)
- 404: İlan yok (`LISTING_NOT_FOUND`)
- 409: Süresi dolmuş ilan (`LISTING_NOT_OPEN`); aynı anda değişti (`CONCURRENT_MODIFICATION`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings/{listingId}/close

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION — `ListingUpdateCloseTest`, `ListingExpiryTest`, `ListingTest`. PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — İlan sahibiyle iletişim (LFP-16, LFP-17)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

LFP ikinci bir mesajlaşma altyapısı kurmaz ve mesaj saklamaz. Bu uç yalnız "bu ilanın sahibiyle iletişim kurabilir miyim?" sorusunu ilan kurallarıyla cevaplar ve alıcıyı döner; sohbet messaging-service'te açılır.

#### Endpoint
POST /api/v1/lfp/listings/{listingId}/contact

#### Yetkilendirme
Authenticated (ilanın sahibi dışında herkes)

#### Path Parameters
- listingId: UUID, zorunlu

#### Response — 200
```json
{
  "listingId": "UUID",
  "recipientId": "UUID — ilan sahibi"
}
```
İstemci ardından `POST /api/v1/messaging/conversations/direct` gövdesi `{"userId": "<recipientId>"}` ile birebir sohbeti açar (varsa aynı sohbet döner; arkadaşlık şartı yok). Messaging engeli ayrıca denetler (`403 MESSAGING_NOT_ALLOWED`). Durum değiştirmez; tekrar çağrılabilir.

Denetim sırası: ilan var mı (404) → kendi ilanı mı (400) → aralarında engel var mı (404) → ilan açık mı (409).

#### Hata Durumları
- 400: Geçersiz UUID (`MALFORMED_REQUEST`); kendi ilanı (`CANNOT_CONTACT_SELF`)
- 401: Kimlik yok/geçersiz (`UNAUTHENTICATED`)
- 404: İlan yok ya da sahibiyle herhangi bir yönde engel var (`LISTING_NOT_FOUND`; ayırt edilmez)
- 409: İlan kapalı ya da süresi dolmuş (`LISTING_NOT_OPEN`)
- 503: Engel durumu öğrenilemedi (`BLOCK_CHECK_UNAVAILABLE`); iletişim izni verilmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/lfp/listings/{listingId}/contact, ardından /api/v1/messaging/conversations/direct

Diğer mikroservisler:
social-service `POST /internal/v1/blocks/check` (RestClient, servis token'ı; bkz. "Aktif ilanları listele ve ara"). LFP messaging-service'i çağırmaz (kullanıcı adına token iletimi yok).

#### Test Durumu
INTEGRATION — `ListingPrivacyContactTest` (izin, kendi ilanı, iki yönlü engel, kapalı/süresi dolmuş, yok, kimliksiz, fail-closed). Gerçek Auth + Social + Messaging + Game ile Gateway üzerinden uçtan uca: **PASS** (2026-11-17, DEV; iki yönde engel → liste gizli, detay/iletişim `404`; Social kapalıyken `503`, açılınca `200`; `contact` → Messaging'de birebir sohbet `201`, tekrar `200`; bkz. `docs-lfp/TASK-04.md`). PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — Hesap verisi silme (Internal, Auth → LFP)

Durum: IMPLEMENTED (alıcı taraf; gerçek Auth token'ıyla uçtan uca PASS, 2026-11-17)
Sorumlu: Umut
Tüketici servisler: auth-service (hesap silme koordinasyonu, `ltz.auth.deletion.targets` içinde `lfp` var)

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. Gateway'e açık **değildir**. Yalnız Auth'un imzaladığı **servis token'ı** (`docs-auth/servis-sozlesmeleri.md` §3, `docs-auth/d4-ekip-notlari/01_ORTAK_SILME_UCU_UYGULAMA_REHBERI.md`):
- JWT başlığı `typ=svc+jwt`; RS256, Auth'un JWKS anahtarıyla doğrulanır.
- `iss=ltz-auth`, `aud` içinde `lfp-service` (`ltz.lfp.auth.service-audience`, yeni ENV değil), `jti` zorunlu.
- `scope` içinde `account:erase` (eksik/farklı kapsam `403`).
- `sub` **tam olarak** `svc:auth-service` (başka servis kimliği `403`).
- `account_id` claim'i yoldaki `{accountId}` ile **aynı** (UUID olarak karşılaştırılır); eksik ya da başka hesap `403`.
- Ömür en çok 60 sn (`exp - iat ≤ 60 sn` ve `exp` şimdiden en çok 60 sn + 30 sn sapma ileride; `iat` yoksa ret).
- Kullanıcı token'ı bu uçta, servis token'ı kullanıcı uçlarında (`/api/v1/lfp/**`) `401`.

#### Path Parameters
- accountId: UUID, zorunlu — silinecek hesap

#### Response — 204
Gövde yok. Tek transaction'da hesabın **tüm ilanları** (açık, kapalı, süresi dolmuş) ve rolleri (FK cascade) kalıcı olarak silinir. LFP başka kullanıcıların verisinde bu hesaba referans tutmaz; anonimleştirilecek satır yoktur. **İdempotenttir:** veri yoksa, ikinci çağrıda ya da bilinmeyen hesapta da `204`. Saklama istisnası yoktur.

#### Hata Durumları
- 400: Geçersiz `accountId`
- 401: Token yok/geçersiz; kullanıcı token'ı; yanlış `iss`/`aud`/`typ`; süresi dolmuş ya da 60 sn'den uzun ömürlü; `sub` `svc:` ile başlamıyor; `jti` yok; bozuk/yanlış anahtarlı imza; `alg=none`/HS256
- 403: `account:erase` kapsamı yok; `sub` `svc:auth-service` değil; `account_id` yok ya da yoldaki hesapla aynı değil (hiçbir şey silinmez); bu yolda başka yöntem ya da başka iç yol
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth, silme onaylandığında `${LFP_SERVICE_URL}/internal/v1/accounts/{accountId}` adresini çağırır.

#### Test Durumu
INTEGRATION — `AccountErasureTest` (16 test: rehberin senaryoları ve veri senaryoları). Gerçek Auth servis token'ıyla uçtan uca: **PASS** (2026-11-17, DEV): test hesabı Gateway'den silme isteyip e-posta token'ıyla onayladı → Auth'taki `lfp` görevi `CONFIRMED`; `lfp_db`'de hesabın ilanları 0 (`docs-lfp/TASK-04.md`). PASS (2026-11-13; `pre-push lfp-service` ve `full dev`: lfp-service 139 test, satır kapsamı %95,49).

### LFP — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır; gerçek çok servisli koşu `ops/game26-integration.mjs` ile yapılır. Game koordinatörü varsayılan **KAPALI** olduğundan (`ltz.game.identity.coordination.enabled=false`) bu uçlar canlı akışta çağrılmaz; paylaşılan DEV etkinleştirmesi ayrı onaya bağlıdır ve **NOT VERIFIED**. lfp-service sahibinin (insan) incelemesi BEKLİYOR; bu kayıt Hamza tarafından, kullanıcının açık yetkisiyle yazıldı.
Sorumlu: Umut (servis sahibi); GAME-26 katılımcı kodu Hamza tarafından yazıldı
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=lfp-service` (tek hedef; çoklu alıcılı token reddedilir), `jti`, `iat`, ömür ≤ 60 sn, `sub=svc:game-service` (tam eşleşme). Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`; bir uç başka ucun kapsamını kabul etmez. Kullanıcı JWT'si, `ADMIN` rolü, başka servis token'ı ve `scp` yedeği erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir; tüm denemelerde aynıdır).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }` (kaynak ≠ hedef; bilinmeyen alan reddedilir).
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "lfp-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`. Aynı operationId + aynı gövde aynı sonucu verir.
finalize: `{ ..., "state": "COMMITTED | ABORTED" }`; aynı karar tekrarında 200 (idempotent). ABORTED, prepare hiç gelmemiş olsa da kabul edilir ve terminal kayıt (tombstone) yazar; gecikmiş prepare sonradan engel koyamaz.
status: operasyon durumu, karar sürümü ve kaydedilmiş referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION` (UUID/gövde/contractVersion/kind geçersiz)
- 401: eksik, geçersiz ya da süresi geçmiş token
- 403: yanlış subject/kapsam
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST` (REJECTED kaydı saklanır, engel bırakılmaz), `GAME_IDENTITY_OPERATION_IN_PROGRESS` (başka açık operasyon aynı oyunlara dokunuyor; kullanıcı uçlarında da bu kodla döner), `GAME_IDENTITY_OPERATION_CONFLICT` (aynı operationId, farklı gövde), `GAME_IDENTITY_DECISION_CONFLICT` (karşıt/uygunsuz karar; COMMITTED yalnız PREPARED katılımcıda)
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (DB/kilit zaman aşımı)
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → lfp-service (doğrudan RestClient). Karar kaybolursa lfp zamanlanmış çözücüyle Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular (`game-identity:decision:read`, `aud=game-service`). PENDING, 404, erişilemeyen Game/Auth ya da uyuşmayan gövde/katılımcı listesi engeli KALDIRMAZ.
Sayılan ilişkiler: `lfp_listings` (tüm durumlar: OPEN, CLOSED, EXPIRED); `game_title_snapshot` oyun adı kopyasıdır ve bu görevde değiştirilmez.
Yazma engeli: `ListingService.create` ilan yazımı aynı transaction içinde, oyun başına PostgreSQL advisory kilidiyle (prepare özel, yazma paylaşımlı) denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. Güncelleme ve kapatma `game_id` değiştirmediğinden engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V142; ek `ix_lfp_listings_game (game_id)` — mevcut indeks yalnız OPEN ilanlar içindir).
ENV: mevcut `AUTH_LFP_SERVICE_CLIENT_SECRET` (social engel sorgusuyla aynı istemci; Auth artık `game-service` için `game-identity:decision:read` da verir) ve `GAME_SERVICE_URL`; yeni değişken yok. Çözücü işçi: `ltz.lfp.game-identity.resolver.*`.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest` (gerçek PostgreSQL/Flyway ve güvenlik zinciri; yazma-hazırlık yarışı ×25, eşzamanlı prepare ×15), `GameIdentityDecisionClientTest`. Gerçek Auth + Game + diğer katılımcılarla ortak koşu `node ops/game26-integration.mjs`. Sonar ve DEV dağıtımı NOT VERIFIED.

## COMMUNITY

Sorumlu: Nisa · Gateway: `/api/v1/community/**` · Görevler: COM-

### COMMUNITY — Gönderi Oluştur

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/community/posts

#### Yetkilendirme
Authenticated. Gönderi sahibi (`authorId`) yalnız doğrulanmış JWT'nin `sub` claim'inden alınır; istek gövdesindeki kimlik güven kaynağı değildir. Token, Auth Service'in JWKS anahtarıyla bu serviste doğrulanır (yalnız RS256; `typ=at+jwt`, `iss=ltz-auth`, `aud=ltz-api`, `exp`/`nbf`/`iat`, `sub`); Gateway'e ve istemci başlıklarına güvenilmez. Servis token'ı (`svc+jwt`) bu uçlarda `401` alır. Gerçek Auth Service ile uçtan uca doğrulama: NOT VERIFIED.

#### Request Body
```json
{
  "body": "string, zorunlu, boşluk dışında en az 1 karakter, en çok 5000 karakter, kontrol karakteri içermez (düz metin)",
  "gameId": "UUID, opsiyonel; verilirse LTZ oyun kataloğunda (game-service) doğrulanır",
  "category": "opsiyonel; GENERAL | GUIDE | QUESTION | SCREENSHOT (varsayılan GENERAL); yalnız büyük harfli ad kabul edilir",
  "forumId": "UUID, opsiyonel (COM-19); verilirse gönderi o forumda konu olarak açılır. Forum VISIBLE olmalıdır. Forum bir oyuna bağlıysa konu o oyuna bağlanır (gameId verilmezse forumun oyunu atanır; farklı bir gameId 422 döner)",
  "contentType": "opsiyonel (GAME-11); GUIDES | EASTER_EGGS | EXPERIENCES; yalnız büyük harfli ad. Verilirse gönderi oyuna bağlı türlü içerik olur (aşağıdaki kurallar). Oluşturulduktan sonra DEĞİŞTİRİLEMEZ; eski gönderilere sonradan tür atanamaz",
  "title": "string; contentType verilirse ya da forumId verilirse (forum konusu, V186) zorunlu; ikisi de yoksa verilemez. Baştaki/sondaki boşluk kırpılır, 1-120 karakter, kontrol karakteri (satır sonu dahil) içermez (düz metin)"
}
```
**Türlü içerik kuralları (GAME-11):** `contentType` verilirse `title` ve `gameId` zorunludur ve `forumId` verilemez; `gameId` mevcut COM-14 doğrulamasıyla Game Service'te aranır. Tür, `category`'den bağımsızdır. `GUIDES` içeriğin kategorisi varsayılan olarak `GENERAL`'dır. Gövde ve başlık düz metindir. Görseller COM-10 yükleme ucuyla eklenir. Kullanıcı başına saatlik en çok 10 türlü içerik oluşturulabilir ve silinenler de sayılır. Kota denetimi ve kayıt aynı işlemde kullanıcı bazında kilitlenir.

Game ve Community formları `EASTER_EGGS` açıklamasına `Source: <https-url>` satırı ekler. API, mevcut kaynaksız düz metni kabul eder. Kaynak satırı verildiğinde başında açıklama, adresinde HTTPS ve sunucu adı gerekir. Kullanıcı bilgisi içeren veya 500 karakteri aşan adresler 422 döner. Community bağlantıya sunucu tarafından istek göndermez. Aynı yazar, oyun, başlık ve metinle 120 saniye içinde tekrarlanan görünür Easter Egg isteği, kota izin verdiğinde mevcut gönderiyi 201 ile döndürür. Farklı yazarlar bağımsız paylaşabilir.

Community paylaşım formunda `GUIDES` ve `EXPERIENCES` seçenekleri kanonik oyun ve başlık ister. İsteğe bağlı HTTPS kaynak adresi aynı düz metin biçiminde açıklamaya eklenir ve Game ile Community detaylarında bağlantı olarak gösterilir. Genel oyun gönderisi ayrı seçenektir ve eski, türsüz istek sözleşmesini korur. Oyuncu deneyimleri sekmesinde Community yazıları ve Performance Service ölçüm paylaşımları kendi servislerinden okunur.

**Forum konusu kuralı (V186):** `forumId` ile açılan yeni konunun `title` alanı zorunludur (boş ya da yalnız boşluk 422). Başlık konu listesinde ve konu sayfasında gösterilir. V186 öncesi açılmış başlıksız konular geçerli kalır (`title: null`) ve sonradan "Gönderi Düzenle" ile başlık alabilir. Türsüz ve forumsuz sıradan gönderi hâlâ başlık taşıyamaz (422); veritabanında `ck_posts_title` kısıtı da bunu uygular.

Bilinmeyen alanlar (ör. `authorId`) reddedilir (400). `gameId` verilmezse (ve forumdan miras alınmıyorsa) game-service çağrılmaz. Geçersiz `category` (bilinmeyen ad, küçük harf, sayı, boş metin) 400 döner.

#### Response — 201
```json
{
  "id": "UUID",
  "authorId": "UUID",
  "gameId": "UUID | null (bağlı LTZ oyunu)",
  "forumId": "UUID | null (konunun açıldığı forum)",
  "category": "GENERAL | GUIDE | QUESTION | SCREENSHOT",
  "body": "string (baştaki/sondaki boşluklar kırpılmış)",
  "status": "VISIBLE",
  "createdAt": "ISO-8601 UTC",
  "updatedAt": "ISO-8601 UTC",
  "contentType": "GUIDES | EASTER_EGGS | EXPERIENCES | null (türsüz gönderide null)",
  "title": "string | null (türlü içerikte ve forum konusunda dolu)"
}
```

#### Hata Durumları
- 400: Doğrulama hatası (boş/çok uzun/kontrol karakterli `body`, bilinmeyen alan, bozuk JSON); gövde `violations[]` içinde alan adı ve mesaj döner, girdi değeri döndürülmez
- 401: Kimlik yok, token geçersiz ya da `sub` UUID değil
- 404: `forumId` verildi ama forum yok ya da gizli
- 422: `gameId` LTZ oyun kataloğunda yok ya da yayında değil (arşivlenmiş/birleştirilmiş); `gameId`, forumun oyunuyla çelişiyor; ya da türlü içerik kuralı ihlali (GAME-11): `contentType` var ama `title`/`gameId` yok ya da `title` boş, `contentType` ile birlikte `forumId` verilmiş, `title` var ama ne `contentType` ne `forumId` var; forum konusu (`forumId`) başlıksız ya da boş başlıkla açılmak isteniyor (V186)
- 429: Saatlik türlü içerik kotası (10) doldu; `Retry-After: 3600` (üst sınır, saniye) döner; game-service çağrılmaz
- 503: `gameId` verildi ama game-service doğrulanamadı (zaman aşımı/bağlantı/429/beklenmeyen yanıt); gönderi oyun bağlantısı doğrulanmadan yazılmaz. Veritabanı geçici erişilemezse de 503 döner
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts

Diğer mikroservisler:
`gameId` verildiğinde Game Service'e RestClient ile doğrudan: `POST /api/v1/game/games/batch` (tek kimlik; anonim, istek gövdesi `{"gameIds":[...]}`, yanıt `items[].gameId` / `unavailable[]`). Sözleşme Hamza'nın `feature/game-service` branch'indeki `docs/api.md` GAME-15 kaydındadır (bu branch'te henüz yok). Çağrı transaction dışında yapılır, otomatik yeniden deneme yoktur, adres `GAME_SERVICE_URL`'dendir.

#### Test Durumu
UNIT + INTEGRATION (MockMvc + gerçek PostgreSQL üzerinde Flyway/JPA testi; game-service istemcisi `MockRestServiceServer` ile). Forum konusu başlığı (V186): zorunluluk, düzenleme, temizlenememe, başlıksız eski konunun geçerliliği ve sıradan gönderide `ck_posts_title` reddi `ForumPostIntegrationTest` ile test edildi. Çalışan game-service ile uçtan uca doğrulama: NOT VERIFIED (yerel game-service container'ı batch ucunda 401 döndü; sözleşme henüz o imajda yok). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Akışı

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/posts

#### Yetkilendirme
Public (misafir dahil; kullanıcı kararı). İstisna: `scope=FOLLOWING` oturum ister (misafire 401). Yalnız `VISIBLE` gönderiler listelenir; silinmiş (`DELETED`) ve moderasyonla gizlenmiş (`HIDDEN`) gönderiler akışta görünmez. Yazma uçları hâlâ kimlik ister. Kimliği doğrulanmış çağıranla arasında **engelleme** (iki yönde, COM-21) bulunan kullanıcıların gönderileri akışta ve aramada listelenmez; misafir ve ilgisiz kullanıcılar etkilenmez. Oran sınırı (anonim erişim için) NOT IMPLEMENTED.

#### Query Parameters
- q: string, opsiyonel, **arama** (COM-11): gönderi içeriğinde "içerir" araması; boşluklar kırpılır, boş değer arama yok sayılır, en az 2 en çok 100 karakter, kontrol karakteri içermez. Büyük/küçük harf duyarsızdır (ASCII için kesin; ASCII dışı harflerin büyük/küçük dönüşümü veritabanı locale'ine bağlıdır, dev/test PostgreSQL imajı `C` locale kullandığından örn. büyük `Ç`, küçük `ç` ile eşleşmez). `%` ve `_` gibi LIKE karakterleri düz metin olarak aranır. Arama servis içinde yapılır (`pg_trgm` GIN indeksi); ayrı search-service yoktur.
- gameId: UUID, opsiyonel, **filtre** (COM-12): yalnız bu LTZ oyununa bağlı gönderiler (`gameId` game-service'te doğrulanmaz; eşleşme yoksa boş sonuç)
- forumId: UUID, opsiyonel, **filtre** (COM-19): yalnız bu forumun konuları. Gizli (`HIDDEN`) bir forumun konuları hiçbir listede görünmez; eşleşme yoksa boş sonuç
- category: `GENERAL | GUIDE | QUESTION | SCREENSHOT`, opsiyonel, **filtre**: yalnız büyük harfli ad
- from: ISO-8601 anı (ör. `2026-10-01T00:00:00Z`), opsiyonel, **filtre**: bu andan itibaren (dahil) oluşturulanlar
- to: ISO-8601 anı, opsiyonel, **filtre**: bu andan önce (hariç) oluşturulanlar; ikisi birlikte verilirse `from` < `to` olmalıdır
- sort: **öncelik sırasıyla ölçüt listesi**, opsiyonel, **sıralama** (COM-13; çoklu ölçüt 2026-12-18): en çok 4 ölçüt, tekrarlı parametre (`sort=MOST_LIKED&sort=OLDEST`) ya da virgüllü (`sort=MOST_LIKED,OLDEST`) verilir; yalnız büyük harfli ad. Ölçütler:
  - `NEWEST` (varsayılan): `createdAt` azalan
  - `OLDEST`: `createdAt` artan
  - `MOST_LIKED`: yukarı oy/beğeni sayısı (`likeCount`) azalan
  - `MOST_REPOSTED`: orijinal gönderinin **görünür** repost sayısı azalan (V189 `posts.repost_count`; gizlenen, silinen ya da hesabı silinen kullanıcının repostu sayılmaz, veritabanı tetikleyicisiyle aynı işlemde güncellenir)
  - `POPULAR`: popülerlik skoru `likeCount + commentCount` azalan (geriye dönük uyumluluk için korunur)

  İlk ölçüt ana sıralamadır, sonrakiler yalnız eşitlikte devreye girer. `NEWEST` ile `OLDEST` birlikte verilemez; listede zaman yönü yoksa sona `NEWEST` eklenir, son eşitlikte `id` (zaman yönüyle aynı yönde) deterministik sırayı tamamlar. Sıralama ve sayfalama sunucudaki sorguda yapılır (`ix_posts_visible_like_count`, `ix_posts_visible_repost_count`); `scope`, `forumId`, görünürlük ve engelleme kuralları aynen uygulanır. Parametre verilmezse `NEWEST`.
- scope: `ALL` (varsayılan) | `FOLLOWING`, opsiyonel, **kapsam** (forum takibi, V188): `ALL` genel gönderileri ve görünür forumların konularını (takip edilsin edilmesin) karışık listeler; `FOLLOWING` yalnız çağıranın takip ettiği görünür forumların konularını listeler (forum dışı ve yalnız oyuna bağlı gönderiler çıkar). Süzme sunucuda, aynı keyset sayfalama ve sıralamayla yapılır (`EXISTS forum_follows`, `ix_forum_follows_user_created_at`). Yalnız büyük harfli ad. Oturum ister: misafire 401.
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, en çok 200 karakter; önceki yanıttaki `nextCursor` (opak, keyset imleci). Sonraki sayfa istenirken aynı `q`, filtreler, **aynı `scope`** ve **aynı `sort` listesi (aynı sırayla)** verilmelidir; imleç filtreleri taşımaz. Başka bir sıralama için üretilmiş imleç 400 döner. Tek ölçütlü eski imleçler (v2) aynı ölçütle kullanılmaya devam eder.

Filtreler ve `q` birlikte (AND) uygulanır. Oyuna bağlı türlü içerik (GAME-11) de sıradan bir gönderidir ve akışta `contentType`/`title` alanlarıyla görünür; oyuna göre tür bazlı sayfalı okuma için bkz. 'Oyuna Bağlı İçerik Listesi'.

Yeni gönderiler gelse bile verilmiş bir imleç sayfaları kaydırmaz (keyset sayfalama, COUNT yok). `POPULAR`, `MOST_LIKED` ve `MOST_REPOSTED`'da sayfalar arasında bir gönderinin sayaçları değişirse o gönderi sayfa sınırında atlanabilir/tekrarlanabilir; bu, değişken anahtarlı keyset sayfalamanın bilinen sınırıdır.

#### Response — 200
```json
{
  "items": [
    {
      "id": "UUID",
      "authorId": "UUID",
      "gameId": "UUID | null",
      "forumId": "UUID | null (forum konusuysa)",
      "category": "GENERAL | GUIDE | QUESTION | SCREENSHOT",
      "body": "string | null (repost'ta reposter'ın isteğe bağlı notu; null olabilir)",
      "status": "VISIBLE",
      "createdAt": "ISO-8601 UTC",
      "updatedAt": "ISO-8601 UTC",
      "likeCount": 0,
      "commentCount": 0,
      "likedByMe": "boolean (kimlik yoksa her zaman false; myVote == UP)",
      "downvoteCount": 0,
      "myVote": "UP | DOWN | null (kimlik yoksa null)",
      "images": [ { "id": "UUID", "postId": "UUID", "mimeType": "image/jpeg | image/png", "sizeBytes": 0, "width": 0, "height": 0, "sortOrder": 0, "contentUrl": "/api/v1/community/posts/{postId}/images/{id}", "createdAt": "ISO-8601 UTC" } ],
      "repostOf": "null | { postId: UUID, available: boolean, authorId: UUID | null, gameId: UUID | null, category, body: string | null, createdAt, images[], spoiler: boolean } (bkz. 'Repost' kaydı)",
      "contentType": "GUIDES | EASTER_EGGS | EXPERIENCES | null (GAME-11; türsüz gönderide null)",
      "title": "string | null (türlü içerikte ve forum konusunda dolu; V186 öncesi açılmış konuda null olabilir)",
      "lastActivityAt": "ISO-8601 UTC | null (yalnız forum konusunda: en yeni görünür yanıtın ya da açılışın zamanı, hangisi yeniyse; diğer gönderilerde null)",
      "forum": "null | { id: UUID, slug: string, title: string, gameId: UUID | null } (yalnız forum konusunda; kartta forum adı ve forum sayfası bağlantısı için)"
    }
  ],
  "nextCursor": "string | null (son sayfada null)"
}
```
`forum` geriye dönük uyumlu olarak sona eklendi (2026-12-18); sayfadaki forum konularının forumları tek sorguyla (`findAllById`) okunur, gönderi başına sorgu yoktur. Aynı alan gönderi detayı ve kullanıcı geçmişi yanıtlarında da bulunur. Yalnız oyuna bağlı (forumsuz) gönderide `forumId` ve `forum` null'dır; forum konusu ile oyun bağlantısı ayrı kalır.
`lastActivityAt` geriye dönük uyumlu olarak sona eklendi; sayfadaki forum konuları için tek sorguyla (silinmemiş yorumlar üzerinden `max(created_at)`, V186 kısmi indeksi `ix_comments_post_visible_created_at`) hesaplanır. Aynı alan gönderi detayı ve kullanıcı geçmişi yanıtlarında da bulunur.
`likeCount`/`commentCount` etkileşim sayaçlarıdır (beğeni ve yorum uçlarıyla atomik güncellenir). Repost sayısı yalnız `MOST_REPOSTED` sıralamasında kullanılır, yanıtta alan olarak dönmez. `likedByMe`, çağıranın beğenisini gösterir ve sayfa için tek sorguda hesaplanır. `downvoteCount` aşağı oy sayısı, `myVote` çağıranın oyudur (bkz. "Gönderiye Oy Ver"); iki alan geriye dönük uyumlu olarak sona eklendi. Repost öğelerinde `authorId` reposter'dır, orijinal gönderi ve sahibi `repostOf` içinde açık atıf olarak gömülüdür.
Görsel bilgileri sayfa için tek sorguda gelir (içerik baytı yoktur). Yazar yalnız `authorId` olarak döner; görünen ad/avatar user-service sözleşmesi netleşince eklenir.

#### Hata Durumları
- 400: `limit` aralık dışı/sayı değil, `cursor` çok uzun/bozuk/başka sıralama için üretilmiş, `q` 1 karakter / 100'den uzun / kontrol karakterli, `gameId` veya `forumId` UUID değil, `category`, `sort` veya `scope` bilinmeyen/küçük harfli, `sort` 4'ten fazla ölçüt / aynı ölçüt iki kez / `NEWEST` ile `OLDEST` birlikte, `from`/`to` ISO-8601 değil veya `from` >= `to`
- 401: `scope=FOLLOWING` ve oturum yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts (Topluluk akışı "Tümü" / "Takip ettiklerim" sekmeleri, forum sayfası `forumId` ile)

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL üzerinde keyset sayfalama, aynı zaman damgası, görünürlük, görsel birleştirme, arama: büyük/küçük harf, LIKE joker kaçırma, SQL enjeksiyonu metni, sayfalama; gerçek beğenilerle `POPULAR` sıralama, `likedByMe`, forum filtresi ve gizli forum konularının akıştan çıkması, repost kaynağı gömme; `scope`: Tümü'nde genel + forum konuları karışık, `FOLLOWING`'de yalnız takip edilen forumlar, sayfalar arası boşluksuz/tekrarsız, gizlenen ve takibi bırakılan forumun çıkması, başkasının takibinin etkisizliği, misafire 401; `forum` özeti; çoklu sıralama: `MOST_LIKED`/`MOST_REPOSTED` tek ve birleşik ölçütle, sayfalar arası boşluksuz/tekrarsız, Tümü/Takip ettiklerim/forum akışlarında, repost sayacının gizle/geri aç/sil/hesap silme ile tutarlılığı, `NEWEST`+`OLDEST`/tekrar/5 ölçüt için 400, eski v2 imleci). Gateway ile uçtan uca doğrulama: DEV'de manuel (2026-12-18).

### COMMUNITY — Kullanıcı Gönderi Geçmişi

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/users/{userId}/posts

#### Yetkilendirme
Public (misafir dahil). Çağıranın kimliği doğrulanmışsa ve `userId` kendi kimliğiyse, kendi moderasyonla gizlenmiş (`HIDDEN`) gönderilerini de görür; diğer herkes (misafir ve başka kullanıcılar) yalnız herkese açık (`VISIBLE`) gönderileri görür. Silinmiş gönderi hiç listelenmez. Bilinmeyen kullanıcı için boş sayfa döner (kullanıcının varlığı sızdırılmaz). Çağıranla arasında engelleme (iki yönde) olan kullanıcının geçmişi boş döner (COM-21). **Henüz yok:** profil gizliliği (user-service) kuralları.

#### Path Parameters
- userId: UUID, zorunlu (gönderi sahibi; doğrulama user-service'ten yapılmaz)

#### Query Parameters
"Gönderi Akışı" ile aynı: `q`, `gameId`, `forumId`, `category`, `from`, `to`, `sort` (çoklu ölçüt listesi dahil), `limit`, `cursor` (anlamları ve sınırları aynıdır; arama/filtre/sıralama yalnız bu kullanıcının gönderilerine uygulanır).

#### Response — 200
"Gönderi Akışı" ile aynı (`items[]` + `nextCursor`). Kendi profilinde `status` alanı `HIDDEN` olan öğeler görülebilir.

#### Hata Durumları
- 400: UUID olmayan `userId` ya da "Gönderi Akışı"ndaki geçersiz parametreler
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/users/{userId}/posts

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL üzerinde sahip/başkası/misafir görünürlüğü, silinmiş gönderi, sayfalama/arama/filtre/sıralama). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Detayı

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/posts/{postId}

#### Yetkilendirme
Public (misafir dahil). Misafir ve diğer kullanıcılar yalnız `VISIBLE` gönderiyi görür; gönderi sahibi kendi gizlenmiş (`HIDDEN`) gönderisini de görür (kimlik varsa). Silinmiş gönderi herkes için 404; sahibi olmayan çağıran için gizlenmiş gönderi de 404'tür (varlığı sızdırılmaz).

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 200
Akıştaki bir öğe ile aynı alanlar (`PostViewResponse`): `id`, `authorId`, `gameId`, `forumId`, `category`, `body`, `status`, `createdAt`, `updatedAt`, `likeCount`, `commentCount`, `likedByMe`, `images[]`, `repostOf`, `contentType`, `title` (son ikisi yalnız türlü içerikte dolu), `downvoteCount`, `myVote`. Gönderinin sahibi, tarihi, içeriği, görselleri ve etkileşim sayaçları bu uçtan döner. Gönderinin yorumları ayrı uçtan okunur (bkz. 'Gönderi Yorumlarını Listele'). Gizli (`HIDDEN`) bir forumun konusu sahibine bile 404 döner. Çağıranla yazar arasında (iki yönde) engelleme (COM-21) varsa içerik hiç yokmuş gibi davranılır (404). Yazarın görünen adı/avatarı user-service sözleşmesi netleşince eklenir.

#### Hata Durumları
- 400: UUID olmayan `postId`
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL üzerinde görünürlük kuralları, `likedByMe`, gizli forum konusu, repost kaynağı). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Oyuna Bağlı İçerik Listesi (GAME-11)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (oyun detayı: rehberler, easter egg'ler, oyuncu deneyimleri). Game Service adaptörü: PLANNED (Hamza ile onaylanmadı; bkz. `docs/community/game/game-01-cevap.md`)

#### Endpoint
GET /api/v1/community/games/{gameId}/content

#### Yetkilendirme
Public (misafir dahil). Çağıranın kimliği (varsa) yalnız görünürlük ve `likedByMe` için kullanılır: kimlik, Gateway'in çerezden ürettiği `Authorization: Bearer` access token'ıyla gelir ve bu serviste JWKS ile doğrulanır; geçersiz/süresi dolmuş token misafire düşürülmez, `401` alır. Servis token'ı (`svc+jwt`) bu uçta `401` alır. Yanıt çağırana göre değiştiği için paylaşımlı (public) cache'e konmaz; Spring Security varsayılanı `Cache-Control: no-cache, no-store` gönderir.

**Görünürlük (liste, toplam ve detayda aynı koşul):** yalnız yayımlanmış (`VISIBLE`) türlü içerik; moderasyonla gizlenmiş (`HIDDEN`), silinmiş (`DELETED`) ve gizli forumdaki içerik hiç listelenmez (içerik sahibine bile; sahibi kendi gizli içeriğini `GET /users/{userId}/posts` ile görür). Çağıranla yazarı arasında iki yönlü engelleme (COM-21) varsa o yazarın içeriği listelenmez ve `totalElements`'a girmez. Taslak durumu yoktur (içerik oluşturulunca yayımlanır). Böylece gizli/silinmiş/engelli kayıtların varlığı toplam sayıdan sızmaz.

#### Path/Query Parameters
- gameId: UUID, zorunlu (path). **Game Service'te doğrulanmaz** (okumada dış çağrı yoktur); eşleşen içerik yoksa 200 + boş liste döner. Kanonik oyun doğrulaması çağıranın (Game/frontend) sorumluluğundadır.
- type: `GUIDES | EASTER_EGGS | EXPERIENCES`, opsiyonel; yalnız büyük harfli ad (Game'in modül türleriyle aynı adlar). Verilmezse üç türün tümü; türsüz gönderiler (eski `category=GUIDE` gönderileri dahil) hiçbir zaman listelenmez.
- page: int, opsiyonel, 0 tabanlı, varsayılan 0, 0-10000 (Game modül ucuyla aynı)
- size: int, opsiyonel, varsayılan 20, 1-50

**Sıralama:** `publishedAt` (= oluşturulma anı) azalan; eşit tarihlerde içerik UUID'si azalan (kararlı). **`totalElements`:** `gameId` ve `type` filtresiyle birlikte, çağıranın görünürlük kuralları uygulandıktan sonraki toplam kayıt sayısıdır (sayfa dışı kayıtlar dahil); `items` ile aynı koşuldan hesaplanır.

#### Response — 200
```json
{
  "gameId": "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66",
  "type": "GUIDES | EASTER_EGGS | EXPERIENCES | null (type filtresi verilmediyse null)",
  "items": [
    {
      "id": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
      "gameId": "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66",
      "type": "GUIDES",
      "title": "Başlangıç rehberi",
      "excerpt": "düz metin; boşlukları tek boşluğa indirilmiş ilk 200 karakter, kesildiyse … ile biter",
      "authorId": "0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66",
      "publishedAt": "2026-11-05T10:00:00Z",
      "updatedAt": "2026-11-05T10:00:00Z",
      "detailPath": "/api/v1/community/games/0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66/content/0198a3c2-9999-7d44-9a55-3f1c2b4d5e66"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1
}
```
Başarılı boş sonuç (içerik yok, sayfa sonrası, bilinmeyen `gameId`) `200` + `"items": []` döner. `excerpt` ve `title` düz metindir; istemci metin olarak göstermelidir. **Spoiler alanı yoktur**: repoda ve gereksinimlerde spoiler ihtiyacı bulunmadı; ihtiyaç doğarsa ayrı bir alan sözleşmeye eklenir (ürün kararı bekliyor). Yazar yalnız `authorId` olarak döner (görünen ad/avatar user-service sözleşmesi netleşince).

#### Hata Durumları
- 400: `gameId` UUID değil; `type` bilinmeyen/küçük harfli; `page` 0-10000 dışında/sayı değil; `size` 1-50 dışında/sayı değil
- 401: Geçersiz, süresi dolmuş ya da yanlış türde (servis) Bearer token. Token hiç gönderilmezse misafir olarak okunur (401 değil)
- 503: Veritabanı geçici erişilemez (bağlantı/zaman aşımı); liste boş döndürülmez. Gateway'in kendi 502/503/504 yanıtları ayrıdır
- 500: Beklenmeyen sunucu hatası
- 403, 404, 429: Bu uçta üretilmez (okuma herkese açıktır; olmayan oyun 404 değil boş listedir; okumada oran sınırı yoktur — Gateway'de okuma oran sınırı da yoktur, sahibi Gateway ekibi, durum: yok)

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/games/{gameId}/content (Gateway'de `/api/v1/community/**` → community-service rotası `application.properties`'te tanımlıdır; çalışan Gateway üzerinden erişim doğrulanmadı)

Diğer mikroservisler:
Çağrı yapmaz (Game, Content veya başka servise bağımlılığı yoktur; yalnız kendi `community_db`'si).

#### Test Durumu
UNIT + INTEGRATION (MockMvc: şekil, varsayılanlar, sınırlar, 503 eşlemesi; gerçek PostgreSQL: tür/oyun filtresi, eski `category=GUIDE` gönderisinin sayılmaması, sıralama ve UUID eşitlik kuralı, sayfa çakışmaması, sayfa sonrası boş liste, gizli/silinmiş/moderasyonla gizlenmiş içerik ve `totalElements`, iki yönlü engelleme, gizli forum, sahibin kendi gizli içeriği; `InternalEndpointSecurityTest`: misafir 200, geçerli token 200, sahte/süresi dolmuş/servis token'ı 401). Gerçek Game/Community/Gateway ve fixture JWKS ile ortak kabul 17/17 PASS (7 Kasım 2026). Gerçek Auth login’i ve Social/Admin olay teslimi: NOT VERIFIED.
7 Kasım 2026 düzeltmesi: `GameContentDatabaseOutageIntegrationTest`, ayrı PostgreSQL'i
durdurarak ilk liste/detay HTTP yanıtının 503 ProblemDetail olduğunu doğrular.
`GameContentControllerTest`, kapalı bağlantı rollback sarmalayıcılarını, yanıttan
SQL ayrıntısı sızmamasını ve ilgisiz transaction/JPA hatalarının 500 kalmasını sınar.

### COMMUNITY — Oyuna Bağlı İçerik Detayı (GAME-11)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/games/{gameId}/content/{contentId}

#### Yetkilendirme
Public (misafir dahil); token kuralları "Oyuna Bağlı İçerik Listesi" ile aynıdır. Görünürlük listeyle birebir aynıdır: yalnız `VISIBLE` içerik (sahibine bile gizli içerik 404), gizli forumdaki içerik ve çağıranla yazarı arasında (iki yönde) engelleme bulunan içerik 404'tür. `/posts/{postId}` ucundan farkı: `gameId` ve türlü içerik eşleşmesi zorunludur ve sahibi gizli içeriğini de görmez.

#### Path Parameters
- gameId: UUID, zorunlu; içeriğin `gameId`'siyle eşleşmezse 404
- contentId: UUID, zorunlu; türlü içeriğin (GAME-11) kimliği; türsüz gönderi 404

#### Response — 200
```json
{
  "id": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
  "gameId": "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66",
  "type": "GUIDES | EASTER_EGGS | EXPERIENCES",
  "title": "Başlangıç rehberi",
  "body": "düz metin, en çok 5000 karakter",
  "authorId": "0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66",
  "publishedAt": "2026-11-05T10:00:00Z",
  "updatedAt": "2026-11-05T10:00:00Z",
  "likeCount": 0,
  "commentCount": 0,
  "likedByMe": "boolean (kimlik yoksa false)",
  "images": [ { "id": "UUID", "postId": "UUID", "mimeType": "image/jpeg | image/png", "sizeBytes": 0, "width": 0, "height": 0, "sortOrder": 0, "contentUrl": "/api/v1/community/posts/{postId}/images/{id}", "createdAt": "ISO-8601 UTC" } ]
}
```
`body` düz metindir; istemci metin olarak göstermelidir. Beğeni, yorum, raporlama ve görsel işlemleri mevcut gönderi uçlarıyla yapılır (içerik kimliği gönderi kimliğidir).

#### Hata Durumları
- 400: `gameId` ya da `contentId` UUID değil
- 401: Geçersiz, süresi dolmuş ya da yanlış türde Bearer token
- 404: İçerik yok, silinmiş, gizlenmiş, başka oyuna/türsüz, gizli forumda ya da çağıranla yazar arasında engelleme var (varlığı sızdırılmaz)
- 503: Veritabanı geçici erişilemez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/games/{gameId}/content/{contentId}

Diğer mikroservisler:
Çağrı yapmaz.

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL: görünür detay, `likedByMe`, yanlış oyun/türsüz gönderi/bilinmeyen kimlik/silinmiş/sahibin gizli içeriği/engelli yazar/gizli forum için 404). Gerçek Game/Community/Gateway ortak kabulü 17/17 PASS; gerçek Auth login’i kapsam dışıdır.
İlk gerçek DB kesintisi yanıtı ayrıca `GameContentDatabaseOutageIntegrationTest`
ile sınanır; controller testleri bağlantı kaybı ve ilgisiz JPA hatalarını ayırır.

### COMMUNITY — Gönderi Düzenle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PATCH /api/v1/community/posts/{postId}

#### Yetkilendirme
Owner. Yalnız gönderinin sahibi (JWT `sub` = `authorId`) düzenleyebilir. Silinmiş gönderi herkes için 404; sahibi olmayan kullanıcıya VISIBLE dışındaki (ör. moderasyonla gizlenmiş) gönderi 404 döner, VISIBLE gönderi 403 döner. JWT doğrulama notu için "Gönderi Oluştur" kaydına bakın.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "body": "string, zorunlu, boşluk dışında en az 1 karakter, en çok 5000 karakter, kontrol karakteri içermez (düz metin)",
  "category": "opsiyonel; verilirse kategori değişir, verilmezse mevcut kategori korunur",
  "title": "opsiyonel; yalnız türlü içerikte (GAME-11) ve forum konusunda (V186) verilebilir, 1-120 karakter, kontrol karakteri içermez; verilmezse mevcut başlık korunur, boş verilemez. Başlıksız eski konu bu alanla başlık alabilir. contentType değiştirilemez"
}
```
Bilinmeyen alanlar (ör. `authorId`) reddedilir (400). İçerik ve kategori değişmediyse `updatedAt` değişmez.

#### Response — 200
```json
{
  "id": "UUID",
  "authorId": "UUID",
  "gameId": "UUID | null (bağlı LTZ oyunu)",
  "forumId": "UUID | null",
  "category": "GENERAL | GUIDE | QUESTION | SCREENSHOT",
  "body": "string (baştaki/sondaki boşluklar kırpılmış)",
  "status": "VISIBLE",
  "createdAt": "ISO-8601 UTC",
  "updatedAt": "ISO-8601 UTC",
  "contentType": "GUIDES | EASTER_EGGS | EXPERIENCES | null (türsüz gönderide null)",
  "title": "string | null (yalnız türlü içerikte dolu)"
}
```

#### Hata Durumları
- 400: Doğrulama hatası, bilinmeyen alan, bozuk JSON veya UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 409: Gönderi sahibi için düzenlenemez durumda (ör. HIDDEN; **repost düzenlenemez**, yalnız silinebilir) ya da eşzamanlı değişiklik (optimistic lock)
- 422: `title` türsüz ve forumsuz gönderide verilmiş, türlü içerikte ya da forum konusunda boş verilmiş veya Easter Egg kaynak satırı geçersiz (GAME-11, V186)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL üzerinde sürüm/optimistic lock testi). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiye Oyun Bağla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/community/posts/{postId}/game

#### Yetkilendirme
Owner. Yalnız gönderi sahibi, yalnız VISIBLE gönderide (kurallar "Gönderi Düzenle" ile aynıdır). Sahiplik, game-service çağrısından **önce** kontrol edilir.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "gameId": "UUID, zorunlu; LTZ oyun kataloğunda doğrulanır"
}
```

#### Response — 200
Güncel gönderi (`PostResponse`, "Gönderi Oluştur" ile aynı alanlar). Aynı `gameId` tekrar bağlanırsa işlem no-op'tur: game-service çağrılmaz, `updatedAt` değişmez.

#### Hata Durumları
- 400: `gameId` yok/UUID değil, bilinmeyen alan, UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 409: Gönderi düzenlenemez durumda (ör. HIDDEN, repost) ya da eşzamanlı değişiklik
- 422: `gameId` katalogda yok ya da yayında değil; ya da gönderi oyuna bağlı bir forumun konusu ve `gameId` forumun oyunundan farklı (konunun oyun bağlantısı forumunkine eşit kalır)
- 503: game-service doğrulanamadı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/game

Diğer mikroservisler:
Game Service'e RestClient ile doğrudan `POST /api/v1/game/games/batch` ("Gönderi Oluştur" kaydına bakın).

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, `MockRestServiceServer`, gerçek PostgreSQL). Çalışan game-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiden Oyun Bağlantısını Kaldır

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/posts/{postId}/game

#### Yetkilendirme
Owner. Yalnız gönderi sahibi, yalnız VISIBLE gönderide. game-service çağrılmaz. Oyun bağlantısı zaten yoksa işlem no-op'tur (204).

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 204
Gövde yok.

#### Hata Durumları
- 400: UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 409: Gönderi düzenlenemez durumda (ör. HIDDEN, repost) ya da eşzamanlı değişiklik
- 422: Gönderi oyuna bağlı bir forumun konusu ya da oyuna bağlı türlü içerik (GAME-11); oyun bağlantısı kaldırılamaz. (Türlü içeriğin oyunu `PUT /posts/{postId}/game` ile başka bir oyunla değiştirilebilir; kaldırılamaz.)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/game

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/posts/{postId}

#### Yetkilendirme
Owner. Yalnız gönderinin sahibi silebilir. Silme **soft delete**'tir: `status=DELETED`, `deletedAt` ve `updatedAt` set edilir; satır fiziksel silinmez, böylece ileride eklenecek yorum/beğeni/repost kayıtları orphan kalmaz. Gönderiye bağlı görsel baytları (COM-10) aynı işlemde fiziksel olarak silinir. Silinmiş gönderi herkes için 404'tür. Sahibi, moderasyonla gizlenmiş (HIDDEN) kendi gönderisini silebilir. Sahibi olmayan kullanıcıya VISIBLE gönderi 403, VISIBLE dışı gönderi 404 döner.

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 204
Gövde yok.

#### Hata Durumları
- 400: UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi yok, zaten silinmiş ya da çağıran için görünmez
- 409: Eşzamanlı değişiklik (optimistic lock)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL üzerinde soft delete ve CHECK testleri). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiye Görsel Ekle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/community/posts/{postId}/images

#### Yetkilendirme
Owner. Yalnız gönderi sahibi, yalnız VISIBLE gönderiye görsel ekleyebilir. Sahiplik/görünürlük kuralları "Gönderi Düzenle" ile aynıdır (silinmiş → 404; başkasının VISIBLE gönderisi → 403; başkasının VISIBLE dışı gönderisi → 404; sahibi için VISIBLE dışı → 409). **Repost'a görsel eklenemez** (409): içerik orijinale aittir.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
`multipart/form-data`, tek parça: `file` (zorunlu).
Sunucu doğrulaması (istemcinin bildirdiği dosya adı/Content-Type dikkate alınmaz):
- Yalnız gerçek içeriği JPEG veya PNG olan dosyalar (GIF, WebP, SVG, HTML vb. reddedilir). WebP, JDK'nın görsel çözücüsü desteklemediği için bu aşamada **desteklenmez**.
- Yüklenen dosya en çok 2 MiB; en çok 6000 px kenar ve 12 milyon piksel; gönderi başına en çok 4 görsel.
- Görsel çözülüp yeniden kodlanır; EXIF/konum ve diğer gömülü metadata ile görselden sonra eklenmiş veri atılır.

#### Response — 201
```json
{
  "id": "UUID",
  "postId": "UUID",
  "mimeType": "image/jpeg | image/png (sunucunun doğruladığı tür)",
  "sizeBytes": "int, saklanan (yeniden kodlanmış) boyut",
  "width": "int",
  "height": "int",
  "sortOrder": "int, 0-3 (boştaki ilk sıra)",
  "contentUrl": "/api/v1/community/posts/{postId}/images/{id}",
  "createdAt": "ISO-8601 UTC"
}
```

#### Hata Durumları
- 400: `file` parçası yok ya da dosya boş, UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 409: Gönderi düzenlenemez durumda (ör. HIDDEN) ya da gönderide zaten 4 görsel var
- 413: Dosya 2 MiB sınırını aşıyor
- 415: Multipart değil ya da dosya JPEG/PNG değil
- 422: Bozuk görsel ya da boyut/piksel sınırı aşıldı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/images

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (ImageSanitizer birim testleri, MockMvc, gerçek PostgreSQL üzerinde V92 testleri). Container düzeyinde multipart sınırı (`spring.servlet.multipart.*`) ve gateway/auth ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Görselini Getir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/posts/{postId}/images/{imageId}

#### Yetkilendirme
Public (misafir dahil; Faz 2 kararı: akış/detay misafire açık olduğundan görselleri de açık). Silinmiş gönderinin görseli kimseye verilmez; VISIBLE gönderinin görseli herkese, VISIBLE dışı (ör. HIDDEN) gönderinin görseli yalnız kimliği doğrulanmış sahibine verilir; diğerleri için 404.

#### Path Parameters
- postId: UUID, zorunlu
- imageId: UUID, zorunlu; görsel bu gönderiye ait olmalıdır

#### Response — 200
Gövde: görsel baytları. `Content-Type` sunucunun doğruladığı türdür (`image/jpeg` | `image/png`); `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Content-Security-Policy: default-src 'none'; sandbox`, `Cache-Control: no-store`.

#### Hata Durumları
- 400: UUID olmayan `postId`/`imageId`
- 401: Geçersiz token gönderildi (token göndermeyen misafir için 401 yoktur)
- 404: Gönderi/görsel yok, gönderi silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/images/{imageId}. VISIBLE gönderilerin görselleri `<img>` etiketiyle doğrudan yüklenebilir (kimlik gerekmez).

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Görselini Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/posts/{postId}/images/{imageId}

#### Yetkilendirme
Owner. Yalnız gönderi sahibi kendi gönderisinin görselini silebilir (silinmiş gönderi → 404; başkasının VISIBLE gönderisi → 403). Görsel fiziksel olarak silinir. Gönderi silindiğinde (DELETE /posts/{postId}) tüm görselleri de silinir.

#### Path Parameters
- postId: UUID, zorunlu
- imageId: UUID, zorunlu

#### Response — 204
Gövde yok.

#### Hata Durumları
- 400: UUID olmayan `postId`/`imageId`
- 401: Kimlik yok ya da token geçersiz
- 403: Gönderi başkasına ait
- 404: Gönderi/görsel yok ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/images/{imageId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiyi Beğen

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/community/posts/{postId}/like

#### Yetkilendirme
Authenticated. Beğenen kullanıcı yalnız doğrulanmış JWT'nin `sub` claim'inden alınır. Yalnız herkese açık (`VISIBLE`, forumu görünür) gönderi beğenilebilir; silinmiş, gizlenmiş ve gizli forumdaki gönderi (sahibi dahil) 404 döner. Kendi gönderini beğenmek serbesttir. Çağıranla yazar arasında engelleme varsa 404. Oran sınırı NOT IMPLEMENTED.

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 200
```json
{
  "postId": "UUID",
  "liked": true,
  "likeCount": 0
}
```
İşlem **idempotent**tir: aynı kullanıcı aynı gönderiyi tekrar beğenirse mükerrer kayıt oluşmaz ve sayaç artmaz (`post_likes` PK `(post_id, user_id)` + `on conflict do nothing`). `likeCount`, beğeni satırı ekleme ile aynı transaction'da atomik güncellenir. Sözleşme korunur; uç artık `PUT /vote` `{"vote":"UP"}` ile aynı işi yapar: kullanıcının aşağı oyu varsa yukarı oya çevrilir (`downvoteCount` bir düşer). Yeni istemciler "Gönderiye Oy Ver" ucunu kullanır.

#### Hata Durumları
- 400: UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok, silinmiş, gizli ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/like

Diğer mikroservisler:
Beğeni gerçekten eklendiğinde (tekrarlanan istekte değil) ve beğenen gönderi sahibi değilse `PostLiked` olayı aynı transaction'da outbox'a yazılır; notification-service'e iletilir ve alıcıya `POST_UPVOTED` bildirimi düşer (bkz. "Servisler Arası Olay Girişi"). Relay varsayılan açık; teslim DEV uçtan uca (2026-12-18) doğrulandı.

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL: idempotentlik, farklı kullanıcıların toplanması, 12 eşzamanlı kullanıcı ve aynı kullanıcıdan 10 eşzamanlı istek). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Beğeniyi Geri Al

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/posts/{postId}/like

#### Yetkilendirme
Authenticated. Yalnız çağıranın kendi beğenisi kaldırılır. Gönderi çağıran için görünür olmalıdır (sahibi kendi gizli gönderisinde dahil); silinmiş ve gizli forumdaki gönderi 404 döner.

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 200
"Gönderiyi Beğen" ile aynı gövde (`liked: false`). Beğeni yoksa işlem no-op'tur ve sayaç düşmez; sayaç hiçbir zaman 0'ın altına inmez. Yalnız yukarı oyu (beğeniyi) kaldırır; kullanıcının aşağı oyu varsa ona dokunmaz (aşağı oy "Oyu Geri Al" ile kaldırılır).

#### Hata Durumları
- 400: UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/like

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiye Oy Ver (Yukarı / Aşağı)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/community/posts/{postId}/vote

#### Yetkilendirme
Authenticated. Oy veren kullanıcı yalnız doğrulanmış JWT'nin `sub` claim'inden alınır. "Gönderiyi Beğen" ile aynı görünürlük kuralı geçerlidir: yalnız herkese açık (`VISIBLE`, forumu görünür) gönderiye oy verilir; silinmiş, gizlenmiş ve gizli forumdaki gönderi (sahibi dahil) ve engelleme ilişkisi olan yazarın gönderisi 404 döner. Kendi gönderine oy vermek serbesttir (bildirim üretmez). Oran sınırı NOT IMPLEMENTED.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "vote": "UP | DOWN"
}
```
`vote` zorunludur ve büyük/küçük harf duyarlıdır (`up` 400 döner).

#### Response — 200
```json
{
  "postId": "UUID",
  "myVote": "UP | DOWN",
  "likeCount": 0,
  "downvoteCount": 0
}
```
Bir kullanıcının bir gönderide **tek** oyu vardır (`post_likes` PK `(post_id, user_id)`, `vote` kolonu V184). Aynı oy tekrar gönderilirse işlem no-op'tur (sayaç değişmez, olay üretilmez). Ters oy gönderilirse oy değiştirilir: eski sayaç bir düşer, yeni sayaç bir artar; ikisi de aynı transaction'da atomik güncellenir, sayaçlar 0'ın altına inmez. Yukarı oy, mevcut "beğeni" ile aynı kayıttır: `likeCount` yukarı oy sayısıdır ve `likedByMe = (myVote == UP)`.

#### Hata Durumları
- 400: UUID olmayan `postId`, eksik ya da geçersiz `vote`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok, silinmiş, gizli ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/vote (gönderi kartındaki yeşil yukarı / kırmızı aşağı oy düğmeleri)

Diğer mikroservisler:
Oy gerçekten eklendiğinde ya da değiştirildiğinde (tekrarda değil) ve oy veren gönderi sahibi değilse aynı transaction'da outbox'a olay yazılır: `UP` → `PostLiked`, `DOWN` → `PostDownvoted` (yük: `postId`, `actorId`, `recipientId`). Transaction geri alınırsa olay da yazılmaz. Oyu geri almak olay üretmez. Notification-service iki olayı da kabul eder: `PostLiked` → `POST_UPVOTED`; `PostDownvoted` 2026-12-19'dan beri işlenmiş sayılır ama **bildirim üretmez** (aşağı oy gönderi sahibine bildirilmez; oy, sayaç, oy değiştirme ve geri alma aynen çalışır, olay sözleşmesi değişmedi); talep: `docs/service-docs/docs-community/notification-service/talep/req-02.md` (UYGULANDI). Relay varsayılan açık; teslim DEV uçtan uca (2026-12-18) doğrulandı (aynı oy tekrarında ve kendi gönderisine oyda olay yok).

#### Test Durumu
UNIT + INTEGRATION (MockMvc doğrulama/401/404; servis birim testleri; gerçek PostgreSQL: oy verme, değiştirme, tekrar, geri alma, gizli gönderi, `myVote` görünümü, olay sayısı ve kendine oyda olay olmaması, eşzamanlı oy değiştirme). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Oyu Geri Al

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/posts/{postId}/vote

#### Yetkilendirme
Authenticated. Yalnız çağıranın kendi oyu (yukarı ya da aşağı) kaldırılır. Gönderi çağıran için görünür olmalıdır (sahibi kendi gizli gönderisinde dahil); silinmiş ve gizli forumdaki gönderi 404 döner.

#### Path Parameters
- postId: UUID, zorunlu

#### Response — 200
"Gönderiye Oy Ver" ile aynı gövde (`myVote: null`). Oy yoksa işlem no-op'tur; ilgili sayaç bir düşer ve 0'ın altına inmez. Oy geri almak olay üretmez.

#### Hata Durumları
- 400: UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/vote

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: yukarı/aşağı oy geri alma, oy yokken no-op). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yorum Yaz / Yoruma Yanıt Ver

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/community/posts/{postId}/comments

#### Yetkilendirme
Authenticated. Yorum sahibi (`authorId`) yalnız JWT `sub` claim'inden alınır. Yalnız herkese açık (`VISIBLE`, forumu görünür) gönderiye yorum yazılabilir; aksi halde 404. Çağıranla gönderi sahibi (ya da yanıtlanan yorumun yazarı) arasında engelleme varsa 404. Oran sınırı ve aynı içeriğin tekrar gönderimine karşı spam kontrolü NOT IMPLEMENTED.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "body": "string, zorunlu, boşluk dışında en az 1 karakter, en çok 2000 karakter, kontrol karakteri içermez (düz metin)",
  "parentCommentId": "UUID, opsiyonel; verilirse yorum bu yoruma yanıttır"
}
```
Yanıt **sınırsız iç içe** olabilir (yanıta yanıt). `parentCommentId`, **aynı gönderide** ve herkese açık (`VISIBLE`) bir yorumu göstermelidir; başka gönderideki, silinmiş, gizli ya da olmayan yorum 404 döner (varlığı sızdırılmaz). Bilinmeyen alanlar (ör. `authorId`) reddedilir (400).

#### Response — 201
```json
{
  "id": "UUID",
  "postId": "UUID",
  "authorId": "UUID",
  "parentCommentId": "UUID | null",
  "body": "string (baştaki/sondaki boşluklar kırpılmış)",
  "status": "VISIBLE",
  "createdAt": "ISO-8601 UTC",
  "updatedAt": "ISO-8601 UTC",
  "replyCount": 0
}
```
Gönderinin `commentCount` sayacı (VISIBLE yorum sayısı, yanıtlar dahil) aynı transaction'da atomik artar.

#### Hata Durumları
- 400: Doğrulama hatası (boş/çok uzun/kontrol karakterli `body`, `parentCommentId` UUID değil, bilinmeyen alan, bozuk JSON), UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok/silinmiş/gizli ya da `parentCommentId` geçerli bir üst yorum değil
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/comments

Diğer mikroservisler:
`CommentCreated` olayı aynı transaction'da outbox'a yazılır; alıcılar gönderi sahibi ve (yanıtsa) üst yorumun yazarıdır, yorumu yazan çıkarılır ve tekrarlar tekilleştirilir (alıcı yoksa olay yazılmaz). Yük, yanıtlarda üst yorumun yazarını `parentAuthorId` olarak taşır (düz yorumda `null`). notification-service'e iletilir ve alıcılara `POST_COMMENTED` bildirimi düşer (`community.commentId` ile; üst yorumun yazarında `reply=true`). Relay varsayılan açık; teslim DEV uçtan uca (2026-12-18) doğrulandı.

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: yorum/yanıt, 4 seviye iç içe yanıt, çapraz gönderi yanıtı, 12 eşzamanlı yorumda sayaç doğruluğu). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderi Yorumlarını Listele

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/posts/{postId}/comments

#### Yetkilendirme
Public (misafir dahil). Gönderiyi görebilen herkes yorumlarını görür: silinmiş gönderi herkes için, gizli gönderi (ve gizli forum konusu) sahibi dışındakiler için 404'tür. Yalnız **üst düzey** yorumlar listelenir; yanıtlar "Yorumun Yanıtlarını Listele" ucundan okunur. Çağıranla engelleme ilişkisi (iki yönde) olan yazarların yorumları listelenmez (COM-21); `replyCount` bu filtreden etkilenmez.

#### Path Parameters
- postId: UUID, zorunlu

#### Query Parameters
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, en çok 200 karakter; önceki yanıttaki `nextCursor` (opak, keyset imleci)

#### Response — 200
```json
{
  "items": [
    {
      "id": "UUID",
      "postId": "UUID",
      "authorId": "UUID | null (silinmiş yorumda null)",
      "parentCommentId": null,
      "body": "string | null (silinmiş yorumda null)",
      "status": "VISIBLE | DELETED",
      "createdAt": "ISO-8601 UTC",
      "updatedAt": "ISO-8601 UTC",
      "replyCount": 0
    }
  ],
  "nextCursor": "string | null (son sayfada null)"
}
```
Sıralama eskiden yeniye (`createdAt`, `id`), keyset sayfalama, COUNT sorgusu yok. `replyCount` doğrudan ve herkese açık yanıt sayısıdır (sayfa için tek sorgu). **Silinmiş** (`DELETED`) yorum yalnız yanıtı olduğu için yer tutucu olarak listelenir (içerik ve yazar yok); yanıtı olmayan silinmiş yorum listelenmez. Moderasyonla gizlenmiş (`HIDDEN`) yorum listelenmez.

#### Hata Durumları
- 400: `limit` aralık dışı/sayı değil, `cursor` çok uzun/bozuk, UUID olmayan `postId`
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/comments

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: sıralama, 3 sayfa boşluksuz/tekrarsız sayfalama, yer tutucu kuralı, gizli gönderi görünürlüğü). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yorumun Yanıtlarını Listele

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/comments/{commentId}/replies

#### Yetkilendirme
Public (misafir dahil); yorumun gönderisini görebilen herkes. Gönderi çağıran için görünmezse 404. Moderasyonla gizlenmiş (`HIDDEN`) üst yorumun yanıtları 404'tür; silinmiş üst yorumun yanıtları listelenir (ilişki korunur). Üst yorumun yazarıyla çağıran arasında engelleme varsa 404; engelleme ilişkisi olan yazarların yanıtları listelenmez.

#### Path Parameters
- commentId: UUID, zorunlu (üst yorum)

#### Query Parameters
"Gönderi Yorumlarını Listele" ile aynı: `limit`, `cursor`.

#### Response — 200
"Gönderi Yorumlarını Listele" ile aynı gövde; öğeler üst yorumun **doğrudan** yanıtlarıdır (`parentCommentId` = `commentId`). Daha derin yanıtlar, ilgili yanıtın `replyCount`'u ve kendi `/replies` ucu üzerinden okunur; özyinelemeli sorgu yoktur, bu yüzden iç içe derinlik sorgu maliyetini artırmaz.

#### Hata Durumları
- 400: `limit` aralık dışı/sayı değil, `cursor` çok uzun/bozuk, UUID olmayan `commentId`
- 404: Yorum yok ya da gizli; ya da gönderisi çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/comments/{commentId}/replies

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: iç içe yanıt zinciri, silinmiş yanıt sayımı, gizli/bilinmeyen yorum). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Tek Yorumu Getir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/comments/{commentId}

#### Yetkilendirme
Public (misafir dahil); "Yorumun Yanıtlarını Listele" ile aynı erişim kuralı. Yorumun gönderisi çağıran için görünmezse 404. Moderasyonla gizlenmiş (`HIDDEN`) yorum 404'tür. Yorumun yazarıyla çağıran arasında (iki yönde) engelleme varsa 404 (varlığı sızdırılmaz).

#### Path Parameters
- commentId: UUID, zorunlu

#### Response — 200
"Gönderi Yorumlarını Listele" öğesiyle aynı gövde (`CommentResponse`): `id`, `postId`, `authorId`, `parentCommentId`, `body`, `status`, `createdAt`, `updatedAt`, `replyCount`. Silinmiş (`DELETED`) yorum iskelet olarak döner (`body` ve `authorId` null); yanıt zinciri korunur. `replyCount` yalnız görünür yanıtları sayar.

#### Hata Durumları
- 400: UUID olmayan `commentId`
- 404: Yorum yok ya da gizli; gönderisi çağıran için görünmez; ya da engelleme ilişkisi var
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/comments/{commentId}. Bildirimden gelen derin bağlantı `/community/posts/{postId}?comment={commentId}` gönderi detayını açar; istemci bu uçla hedef yorumu, yanıt ise `parentCommentId` zinciri boyunca üst yorumları (en çok 8 seviye) okur, hedefi kaydırıp kısa süre vurgular. Yorum başka bir gönderiye aitse istemci 404 gibi davranır.

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL: görünür yorum, yanıt, silinmiş iskelet, gizli yorum, gizli gönderi, engelli yazar 404 / misafir okuyabilir). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yorumu Düzenle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PATCH /api/v1/community/comments/{commentId}

#### Yetkilendirme
Owner. Yalnız yorumun yazarı (JWT `sub` = `authorId`) düzenleyebilir. Yazarı olmayan kullanıcıya `VISIBLE` yorum 403, `VISIBLE` dışı (silinmiş/gizli) yorum 404 döner.

#### Path Parameters
- commentId: UUID, zorunlu

#### Request Body
```json
{
  "body": "string, zorunlu, boşluk dışında en az 1 karakter, en çok 2000 karakter, kontrol karakteri içermez (düz metin)"
}
```
Bilinmeyen alanlar reddedilir (400). İçerik değişmediyse `updatedAt` değişmez. Yanıt ilişkisi (`parentCommentId`) ve gönderi değiştirilemez.

#### Response — 200
"Yorum Yaz" ile aynı gövde (`CommentResponse`; `replyCount` bu uçta 0 döner, güncel sayı liste uçlarındadır).

#### Hata Durumları
- 400: Doğrulama hatası, bilinmeyen alan, bozuk JSON ya da UUID olmayan `commentId`
- 401: Kimlik yok ya da token geçersiz
- 403: Yorum başkasına ait
- 404: Yorum yok, silinmiş ya da gizli
- 409: Eşzamanlı değişiklik (optimistic lock)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/comments/{commentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: yazar/başkası/silinmiş yorum). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yorumu Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/community/comments/{commentId}

#### Yetkilendirme
Owner. Yalnız yorumun yazarı silebilir (kurallar "Yorumu Düzenle" ile aynıdır). Silme **soft delete**'tir: `status=DELETED`, `deletedAt` set edilir; satır fiziksel silinmez. Yanıtları olan yorum yer tutucu olarak kalır (içerik ve yazar API'de gösterilmez), yanıt ilişkisi korunur.

#### Path Parameters
- commentId: UUID, zorunlu

#### Response — 204
Gövde yok. Gönderinin `commentCount` sayacı aynı transaction'da atomik düşer; aynı yorumun eşzamanlı çifte silinmesinde yalnız biri başarılı olur (diğerleri 404/409), sayaç bir kez düşer.

#### Hata Durumları
- 400: UUID olmayan `commentId`
- 401: Kimlik yok ya da token geçersiz
- 403: Yorum başkasına ait
- 404: Yorum yok, zaten silinmiş ya da gizli
- 409: Eşzamanlı değişiklik (optimistic lock)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/comments/{commentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: yer tutucu, sayaç, 6 eşzamanlı silme). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Forum Oluştur

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/community/forums

#### Yetkilendirme
Admin. Yalnız moderatör (`MODERATOR`) ya da yönetici (`ADMIN`) rolü; rol yalnız doğrulanmış JWT'nin `roles` claim'inden okunur (istemci başlıkları güven kaynağı değildir). `roles` claim'i Auth sözleşmesindeki öneksiz rol listesidir (`PLAYER`, `CONTENT_CREATOR`, `GAME_DEVELOPER`, `MODERATOR`, `ADMIN`; docs/AUTH_SERVICE_ENTEGRASYON_REHBERI.md §3.3). Rol, access token ömrü kadar (varsayılan 5 dk) gecikmeyle iptal olur (§7). Rolsüz kimlikli kullanıcı 403 alır.

#### Request Body
```json
{
  "slug": "string, OPSİYONEL (V187 ile değişti); verilirse 3–80 karakter, [a-z0-9] ve tekil tire (ör. elden-ring), benzersiz olmalı. Verilmezse sunucu başlıktan üretir (Türkçe harfler sadeleştirilir; ör. Çılgın Şövalye Forumu → cilgin-sovalye-forumu); alınmışsa sonuna 6 karakterlik rastgele ek gelir. Sonradan değişmez",
  "title": "string, zorunlu, en çok 120 karakter, kontrol karakteri içermez",
  "description": "string, opsiyonel, en çok 1000 karakter (boş metin = açıklama yok)",
  "gameId": "UUID, ZORUNLU (2026-12-18 ile değişti; önceden opsiyoneldi); LTZ oyun kataloğunda (game-service) doğrulanır ve sonradan değişmez. Her oyunun en çok bir forumu olabilir (gizli forum dahil)"
}
```
**Oyun zorunluluğu:** Yeni forum her zaman bir oyuna bağlanır. Kural hem istek doğrulamasında (`@NotNull`, eksik ya da `null` `gameId` → 400 `violations[].field = gameId`) hem serviste (HTTP dışı çağıranlar için ek savunma, 400) uygulanır; game-service çağrılmaz, kayıt yazılmaz. Kural yalnız oluşturmayı etkiler: daha önce açılmış oyunsuz (genel) forumlar veritabanında olduğu gibi kalır, migration yoktur; bu forumlar okunur, listelenir, güncellenir/gizlenir ve konuları çalışmaya devam eder ("Forum Detayı"/"Forum Listesi" yanıtlarında `gameId: null` görülebilir).

Bilinmeyen alanlar reddedilir (400). Mevcut forumların slug değerleri ve `/community/forums/{forumId}` adresleri değişmez (adresler forum kimliğiyle kurulur). Aynı oyun için ikinci forum hem servis ön kontrolüyle hem V187 kısmi UNIQUE indeksiyle (`uq_forums_game_id`) engellenir; oyun kontrolü game-service çağrısından önce yapılır.

#### Response — 201
```json
{
  "id": "UUID",
  "gameId": "UUID | null",
  "slug": "string",
  "title": "string",
  "description": "string | null",
  "status": "VISIBLE",
  "createdAt": "ISO-8601 UTC",
  "updatedAt": "ISO-8601 UTC"
}
```

#### Hata Durumları
- 400: Doğrulama hatası (`gameId` eksik/`null`/UUID değil, slug biçimi/uzunluğu, boş/çok uzun başlık, kontrol karakteri, bilinmeyen alan, bozuk JSON)
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör/yönetici rolü yok
- 409: Bu `gameId` için zaten bir forum var (V187; ön kontrol ve `uq_forums_game_id`) ya da verilen `slug` alınmış. Slug verilmediğinde üretilen adres 5 denemede de çakışırsa yine 409 döner (pratikte beklenmez). Problem gövdesinde hata kodu yoktur; LTZ arayüzü slug göndermediği için 409'u "bu oyunun zaten forumu var" olarak gösterir
- 422: `gameId` LTZ oyun kataloğunda yok ya da yayında değil
- 503: `gameId` verildi ama game-service doğrulanamadı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/forums

Diğer mikroservisler:
`gameId` verildiğinde Game Service'e RestClient ile doğrudan `POST /api/v1/game/games/batch` ("Gönderi Oluştur" kaydına bakın). Çağrı transaction dışında yapılır. Game Service sözleşmesi ve davranışı değişmedi.

#### Test Durumu
UNIT + INTEGRATION (MockMvc, servis birim testleri, gerçek PostgreSQL). V187: slug'sız oluşturma ve başlıktan benzersiz slug üretimi (`ForumSlugsTest`, `ForumServiceIntegrationTest`), oyunsuz yeni forumun 400 ile reddedilmesi (controller `@NotNull` ve servis savunması; `ForumControllerTest`, `ForumServiceTest`, `ForumServiceIntegrationTest`), oyunsuz eski forumların okunup listelenip düzenlenebilmesi ve konularının çalışması (`ForumServiceIntegrationTest`, `ForumPostIntegrationTest`), aynı oyuna ikinci forumun gizli forum varken de 409 alması ve veritabanı indeksinin doğrudan eklemeyi reddetmesi, controller düzeyinde 409 problem+json (`ForumControllerTest`). Çalışan game-service ve auth-service rol claim'i ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Forumları Listele

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/forums

#### Yetkilendirme
Public (misafir dahil). Yalnız `VISIBLE` forumlar listelenir (gizli forumu moderatör tek tek okuyabilir). İstisna: `followed=true` oturum ister (misafire 401).

#### Query Parameters
- gameId: UUID, opsiyonel, **filtre**: yalnız bu oyunun forumları (game-service'te doğrulanmaz)
- q: string, opsiyonel, en çok 100 karakter, kontrol karakteri içermez: forum **başlığında** büyük/küçük harf duyarsız "içerir" araması (LIKE joker karakterleri düz metin). Boş/boşluk değer arama yok sayılır.
- gameIds: UUID listesi, opsiyonel, en çok 20 (`gameIds=a&gameIds=b` ya da `gameIds=a,b`): oyun **adıyla** arama için istemcinin Game kataloğundan (`GET /api/v1/game/games/search`) çözdüğü oyunlar. `q` ile birlikte verilirse ikisinden **birine** uyan forumlar döner (VEYA); Community, Game servisini bu uç için çağırmaz.
- followed: boolean, opsiyonel: `true` = yalnız çağıranın takip ettiği forumlar (oturum gerekir), `false` = takip etmediği forumlar (misafirde süzgeçsizdir). Verilmezse tümü.
- limit: int, opsiyonel, varsayılan 20, 1–50
- cursor: string, opsiyonel, en çok 200 karakter; önceki yanıttaki `nextCursor` (aynı süzgeçlerle istenmelidir)

#### Response — 200
```json
{
  "items": [ { "id": "UUID", "gameId": "UUID | null", "slug": "string", "title": "string", "description": "string | null", "status": "VISIBLE", "createdAt": "ISO-8601 UTC", "updatedAt": "ISO-8601 UTC", "followerCount": 0, "followedByMe": false } ],
  "nextCursor": "string | null (son sayfada null)"
}
```
Sıralama eskiden yeniye, keyset sayfalama. Forumun konuları `GET /api/v1/community/posts?forumId=<id>` ile listelenir. `followerCount` (takip eden hesap sayısı) ve `followedByMe` (misafirde her zaman false) 2026-12-18'de geriye dönük uyumlu olarak sona eklendi; sayfa başına iki toplu sorguyla hesaplanır. Aynı iki alan forum detayı, oluşturma/güncelleme ve yönetim forum yanıtlarında da bulunur.

#### Hata Durumları
- 400: `limit` aralık dışı/sayı değil, `cursor` çok uzun/bozuk, `gameId`/`gameIds` UUID değil, `gameIds` 20'den fazla, `q` 100'den uzun ya da kontrol karakterli, `followed` boolean değil
- 401: `followed=true` ve oturum yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/forums

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: oyun filtresi, sayfalama, gizli forum; başlık araması, oyun eşlemesi ve VEYA birleşimi, LIKE joker kaçırma, `followed=true/false` ile sayfalar arası boşluksuz liste, misafir kuralları, takipçi sayısı ve `followedByMe`). Gateway ile uçtan uca doğrulama: DEV'de manuel (2026-12-18).

### COMMUNITY — Forum Detayı

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/community/forums/{forumId}

#### Yetkilendirme
Public (misafir dahil) `VISIBLE` forum için. Gizli (`HIDDEN`) forum yalnız moderatör/yöneticiye görünür; diğer herkese 404 döner (varlığı sızdırılmaz).

#### Path Parameters
- forumId: UUID, zorunlu

#### Response — 200
"Forum Oluştur" yanıtıyla aynı gövde.

#### Hata Durumları
- 400: UUID olmayan `forumId`
- 404: Forum yok ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/forums/{forumId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Forumu Takip Et / Takibi Bırak

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/community/forums/{forumId}/follow
DELETE /api/v1/community/forums/{forumId}/follow

#### Yetkilendirme
Authenticated (oturum gerekir; misafire 401). Takip arkadaşlık/sosyal ilişkiden bağımsızdır ve yalnız Community'de (`forum_follows`, V188) tutulur; social-service kullanılmaz. Kullanıcı yalnız kendi takibini değiştirir (kimlik token'dan alınır, istek gövdesi yoktur; IDOR yüzeyi yok). PUT yalnız `VISIBLE` foruma uygulanır; DELETE gizli forumda yalnız moderatör/yönetici için çalışır, diğerlerine gizli forum 404'tür (varlığı sızdırılmaz). CSRF: Gateway çerezli istekte `X-XSRF-TOKEN` ister.

#### Path Parameters
- forumId: UUID, zorunlu

#### Response — 200
```json
{ "forumId": "UUID", "following": true, "followerCount": 4 }
```
İki işlem de idempotenttir: tekrar takip mükerrer satır üretmez (bileşik PK + `insert ... on conflict do nothing`), takip yokken bırakmak hatasız 200 döner. `followerCount` işlemden sonraki güncel sayıdır. Takip sayfa yenilense de, yeniden giriş yapılsa da kalıcıdır. Gizlenen forumun takip satırları silinmez; forum listelerde ve akışta görünmez, yeniden açılınca takip geri gelir. Hesap silmede (iç uç) kullanıcının takipleri silinir. Takibin kendisi bildirim üretmez.

#### Hata Durumları
- 400: UUID olmayan `forumId`
- 401: Oturum yok
- 403: CSRF token eksik/geçersiz (Gateway)
- 404: Forum yok; PUT'ta forum gizli; DELETE'te forum gizli ve çağıran moderatör değil
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/forums/{forumId}/follow (akış sağ paneli "Oyun Forumları", mobil çekmece, forum sayfası takip düğmesi)

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc: 200 gövdesi, misafire 401, bozuk kimlik 400, 404 ProblemDetail; gerçek PostgreSQL: idempotent takip ve bırakma, sayaç, başkasının takibinin korunması, gizli forum kuralları, moderatörün gizli forumdan takibi bırakması, bilinmeyen forum 404, hesap silmede takiplerin silinmesi). Gateway ile uçtan uca doğrulama: DEV'de manuel (2026-12-18).

### COMMUNITY — Forumu Güncelle / Gizle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PATCH /api/v1/community/forums/{forumId}

#### Yetkilendirme
Admin. Yalnız moderatör/yönetici ("Forum Oluştur" kaydındaki rol varsayımı geçerlidir).

#### Path Parameters
- forumId: UUID, zorunlu

#### Request Body
```json
{
  "title": "string, opsiyonel, boşluk dışında en az 1, en çok 120 karakter",
  "description": "string, opsiyonel, en çok 1000 karakter (boş metin = açıklamayı kaldır)",
  "status": "VISIBLE | HIDDEN, opsiyonel"
}
```
Gönderilmeyen alanlar korunur; hiçbir şey değişmezse `updatedAt` değişmez. `slug` ve `gameId` **değiştirilemez** (gönderilirse 400). `HIDDEN`, forumu ve **tüm konularını** akış, arama, profil geçmişi, detay, beğeni, yorum ve repost kaynağından herkes için gizler (konu sahibi dahil); `VISIBLE` hepsini geri getirir. Veri silinmez.

#### Response — 200
"Forum Oluştur" yanıtıyla aynı gövde.

#### Hata Durumları
- 400: Doğrulama hatası (boş başlık, bilinmeyen `status`/alan, bozuk JSON), UUID olmayan `forumId`
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör/yönetici rolü yok
- 404: Forum yok
- 409: Eşzamanlı değişiklik (optimistic lock)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/forums/{forumId}

Diğer mikroservisler:
- (Moderasyon denetim kaydı admin-service ile Faz 4'te planlıdır; şimdi yok.)

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: gizleme/yeniden açma, konuların akıştan çıkması). auth-service rol claim'i ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiyi Repostla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/community/posts/{postId}/reposts

#### Yetkilendirme
Authenticated. Reposter yalnız JWT `sub` claim'inden alınır. Yalnız herkese açık (`VISIBLE`, forumu görünür) gönderi repostlanabilir; silinmiş, gizlenmiş ve gizli forumdaki gönderi (sahibi dahil) 404 döner, böylece erişilemeyen içerik repost üzerinden sızmaz. Çağıranla hedefin yazarı arasında engelleme varsa 404. Hedef bir repost ise kaynak, onun **orijinalidir** (orijinal de açık olmalıdır) ve yeni repost zincir kurmadan doğrudan orijinale bağlanır. Repost'u kaldırmak için repost'un kendisi `DELETE /api/v1/community/posts/{repostId}` ile silinir.

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "comment": "string, opsiyonel, en çok 500 karakter, kontrol karakteri içermez (boş metin = düz repost)"
}
```
Gövde tamamen gönderilmeyebilir (düz repost). Bilinmeyen alanlar reddedilir (400).

#### Response — 201
Akıştaki bir öğe ile aynı alanlar (`PostViewResponse`); `authorId` reposter'dır, `body` reposter'ın notudur (null olabilir) ve orijinal **açık atıf** olarak gömülüdür:
```json
{
  "id": "UUID (repost'un kendi kimliği)",
  "authorId": "UUID (reposter)",
  "body": "string | null",
  "repostOf": {
    "postId": "UUID (orijinal gönderi)",
    "available": true,
    "authorId": "UUID (orijinal gönderinin sahibi)",
    "gameId": "UUID | null",
    "category": "GENERAL | GUIDE | QUESTION | SCREENSHOT",
    "body": "string | null (Easter Egg spoiler önizlemesinde null)",
    "spoiler": "boolean (EASTER_EGGS kaynağında true ve images boş)",
    "createdAt": "ISO-8601 UTC",
    "images": []
  }
}
```
Repost içeriği **kopyalamaz**; yalnız referans tutar, orijinalin içeriği, sahibi ve zaman damgaları değişmez. Görünürlük her okumada yeniden hesaplanır: orijinal sonradan silinir, gizlenir, gizli bir foruma düşerse ya da yazarıyla okuyan arasında engelleme olursa `repostOf` yalnız `{ "postId": "UUID", "available": false }` olarak döner (sahip, içerik ve görseller yok); orijinal tekrar açılırsa atıf geri gelir. Repost düzenlenemez (`PATCH` 409), görsel/oyun bağlanamaz; yalnız silinebilir ve beğenilip yorumlanabilir.

#### Hata Durumları
- 400: `comment` çok uzun/kontrol karakterli, bilinmeyen alan, bozuk JSON, UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi (ya da repost hedefinin orijinali) yok, silinmiş, gizli ya da çağıran için erişilemez
- 409: Bu orijinal bu kullanıcı tarafından zaten (silinmemiş bir repost ile) paylaşılmış (veritabanı UNIQUE indeksi `ux_posts_one_repost_per_user` ile de korunur); eşzamanlı değişiklik
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/reposts

Diğer mikroservisler:
Repost oluşunca ve repost eden orijinalin sahibi değilse `PostReposted` olayı aynı transaction'da outbox'a yazılır; notification-service'e iletilir ve orada işlenmiş sayılır ama bildirim üretmez (frontend türü yok). Relay varsayılan açık; teslim entegrasyon testiyle doğrulandı, DEV'de canlı denenmedi.

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: atıf, orijinalin değişmemesi, mükerrer repost, zincir, erişilemeyen kaynak, sonradan gizlenen/silinen/gizli forumdaki kaynak, görsel gömme, DB kısıtları). Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Gönderiyi Raporla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend, Admin Service (olay üzerinden)

#### Endpoint
POST /api/v1/community/posts/{postId}/reports

#### Yetkilendirme
Authenticated. Raporlayan (`reporterId`) yalnız doğrulanmış JWT'nin `sub` claim'inden alınır. Yalnız çağıranın görebildiği içerik raporlanabilir: silinmiş, moderasyonla gizlenmiş, gizli forumdaki ya da çağıranla yazarı arasında engelleme olan gönderi 404 döner. **Kendi gönderini raporlayamazsın (422).**

#### Path Parameters
- postId: UUID, zorunlu

#### Request Body
```json
{
  "reason": "SPAM | HARASSMENT | HATE_SPEECH | SEXUAL_CONTENT | VIOLENCE | ILLEGAL_CONTENT | MISINFORMATION | OTHER (zorunlu, yalnız büyük harfli ad)",
  "detail": "string, opsiyonel, en çok 500 karakter, kontrol karakteri içermez (boş metin = açıklama yok)"
}
```
Bilinmeyen alanlar (ör. `reporterId`) ve sıra numarası gibi geçersiz `reason` değerleri reddedilir (400).

#### Response — 201
```json
{
  "id": "UUID",
  "targetType": "POST",
  "targetId": "UUID",
  "reason": "SPAM",
  "status": "OPEN",
  "createdAt": "ISO-8601 UTC"
}
```
Rapor `community_reports` tablosunda içerik referansı (`targetType`, `targetId`), içeriğin yazarı ve gerekçeyle saklanır; yanıtta yazar ve diğer raporlayanlar yer almaz. Aynı kullanıcı aynı içeriği **bir kez** raporlayabilir (DB UNIQUE kısıtıyla da korunur). Kullanıcı başına saatlik rapor sayısı **20** ile sınırlıdır. Rapor, aynı transaction'da outbox'a `ContentReported` olarak yazılır (bkz. "Servisler Arası Olay Girişi" altındaki olay sözleşmesi); rapor durumu yalnız admin-service kararıyla `OPEN` → `RESOLVED` / `DISMISSED` olur.

#### Hata Durumları
- 400: Doğrulama hatası (`reason` yok/bilinmeyen, `detail` çok uzun/kontrol karakterli, bilinmeyen alan), UUID olmayan `postId`
- 401: Kimlik yok ya da token geçersiz
- 404: Gönderi yok, silinmiş ya da çağıran için görünmez (gizli, gizli forum, engelleme)
- 409: Bu içeriği zaten raporladın
- 422: Kendi içeriğini raporlayamazsın
- 429: Saatlik rapor sınırı aşıldı (`Retry-After: 3600`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/posts/{postId}/reports

Diğer mikroservisler:
Admin Service'e `ContentReported` olayı (outbox → relay → `POST {ADMIN_SERVICE_URL}/internal/events`; sözleşme: ADMIN → Community gönderi ve yorum moderasyonu). Relay varsayılan olarak **açıktır** (`ltz.outbox.relay.enabled=true`); gizli anahtar yoksa olaylar `outbox_events` tablosunda `PENDING` bekler ve veri kaybolmaz. Admin gönderi ve yorum raporunu vakaya çevirir; moderatör kararı (HIDE, RESTORE, DISMISS) Admin'den `ModerationActionTaken` olayıyla gelir ve Community'de uygulanır (2026-12-19).

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL: kayıt, olay, tekilleştirme, sınır, engelleme, erişilemeyen içerik). Admin Service ile uçtan uca teslim: NOT VERIFIED. Gateway ve auth-service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yorumu Raporla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend, Admin Service (olay üzerinden)

#### Endpoint
POST /api/v1/community/comments/{commentId}/reports

#### Yetkilendirme
Authenticated. "Gönderiyi Raporla" ile aynı kurallar; ek olarak yalnız herkese açık (`VISIBLE`) yorum raporlanabilir, yorumun gönderisi çağıran için görünür olmalı ve çağıranla yorum yazarı arasında engelleme bulunmamalıdır (aksi halde 404). Kendi yorumun raporlanamaz (422).

#### Path Parameters
- commentId: UUID, zorunlu

#### Request Body
"Gönderiyi Raporla" ile aynı (`reason`, `detail`).

#### Response — 201
"Gönderiyi Raporla" ile aynı gövde (`targetType: COMMENT`, `targetId` = yorum kimliği).

#### Hata Durumları
- 400: Doğrulama hatası, UUID olmayan `commentId`
- 401: Kimlik yok ya da token geçersiz
- 404: Yorum yok, silinmiş/gizli ya da gönderisi/yazarı çağıran için görünmez
- 409: Bu yorumu zaten raporladın
- 422: Kendi yorumunu raporlayamazsın
- 429: Saatlik rapor sınırı aşıldı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/comments/{commentId}/reports

Diğer mikroservisler:
"Gönderiyi Raporla" ile aynı (`ContentReported` olayı).

#### Test Durumu
UNIT + INTEGRATION (MockMvc, gerçek PostgreSQL). Admin Service ile uçtan uca teslim: NOT VERIFIED.

### COMMUNITY — Yönetim: Rapor Kuyruğu

Durum: DEPRECATED (2026-12-19; kod kaldırıldı, uç artık 404 döner)
Not: main birleşmesinde tek moderasyon yolu olarak Admin Service'in Community moderasyonu (GAME-11) esas alındı; rapor kuyruğu artık `GET /api/v1/admin/moderation/cases` ile okunur, bkz. ADMIN — Community gönderi ve yorum moderasyonu. Bu uç main'e hiç girmedi, başka tüketicisi yoktu.
Sorumlu: Nisa
Tüketici servisler: Frontend (ortak yönetim paneli → Community → Raporlar)

#### Endpoint
GET /api/v1/community/admin/reports

#### Yetkilendirme
Authenticated + `MODERATOR` veya `ADMIN` rolü (JWT `roles` claim'i, Community sunucusunda denetlenir); diğer kullanıcılar 403. Yönetim panelinin gizli yolu ve 2FA zorunluluğu frontend/auth tarafındadır; bu uç rol denetimini kendisi yapar. Yanıt `Cache-Control: no-store, private` taşır. Raporlayanın kimliği hiçbir yönetim yanıtında dönmez.

#### Query Parameters
- status: `OPEN | RESOLVED | DISMISSED`, isteğe bağlı, varsayılan `OPEN` (büyük/küçük harf duyarlı)
- targetType: `POST | COMMENT`, isteğe bağlı (yoksa ikisi)
- page: tamsayı 0–1000, varsayılan 0
- size: tamsayı 1–50, varsayılan 20

#### Response — 200
```json
{
  "items": [
    {
      "targetType": "POST | COMMENT",
      "targetId": "UUID",
      "postId": "UUID | null",
      "authorId": "UUID | null",
      "targetStatus": "VISIBLE | HIDDEN | DELETED | null (içerik yoksa)",
      "preview": "string | null (en çok 160 karakter; silinmiş içerikte null)",
      "reportCount": 0,
      "reasons": { "SPAM": 0 },
      "firstReportedAt": "ISO-8601 UTC",
      "lastReportedAt": "ISO-8601 UTC"
    }
  ],
  "page": 0,
  "hasMore": false
}
```
Raporlar içerik bazında gruplanır ve en son raporlanan içerik önce gelir. Sayfa için içerik ve neden sayıları toplu sorgularla okunur.

#### Hata Durumları
- 400: Geçersiz `status`, `targetType`, `page` ya da `size`
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör ya da admin değil
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/admin/reports (`features/admin` → `community.reports` bölümü; açık rapor sayısı menü rozetine yazılır)

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc: 401/403/400, küçük harf durum 400, `no-store`; gerçek PostgreSQL: gruplama, sıralama, neden sayıları, durum ve tür filtresi, sayfalama). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yönetim: Raporlanan İçerik Detayı

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (Admin moderasyon kuyruğu: yorum vakasının önizlemesi ve yoruma bağlantı)

#### Endpoint
GET /api/v1/community/admin/targets/{targetType}/{targetId}

#### Yetkilendirme
Authenticated + `MODERATOR` veya `ADMIN` rolü (JWT `roles` claim'i, Community sunucusunda denetlenir); diğerleri 403. Yanıt `Cache-Control: no-store, private` taşır. Salt okunurdur. Moderatör gizlenmiş içeriği de görür; silinmiş içeriğin metni gösterilmez.

#### Path Parameters
- targetType: `POST | COMMENT`, zorunlu
- targetId: UUID, zorunlu

#### Response — 200
```json
{
  "targetType": "POST | COMMENT",
  "targetId": "UUID",
  "postId": "UUID",
  "parentCommentId": "UUID | null",
  "authorId": "UUID",
  "status": "VISIBLE | HIDDEN | DELETED",
  "title": "string | null",
  "body": "string | null (silinmişse null)",
  "createdAt": "ISO-8601 UTC",
  "updatedAt": "ISO-8601 UTC",
  "reports": [ { "id": "UUID", "reason": "SPAM", "detail": "string | null", "status": "OPEN", "createdAt": "ISO-8601 UTC" } ],
  "history": [ { "action": "HIDE | RESTORE | REMOVE | DISMISS", "reason": "string", "createdAt": "ISO-8601 UTC" } ]
}
```
`reports` en yeni 100 rapor, `history` Community denetim kaydındaki en yeni 50 kayıttır (2026-12-19'dan sonra gönderi/yorum kararları Admin'in `audit_logs` kaydına yazılır, buraya yeni satır eklenmez). Raporlayan ve işlemi yapan moderatörün kimliği dönmez.

#### Hata Durumları
- 400: Geçersiz `targetType` ya da UUID olmayan `targetId`
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör ya da admin değil
- 404: İçerik yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/admin/targets/{targetType}/{targetId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc: 200 `no-store`, 401/403/400; gerçek PostgreSQL: gizli gönderi ve raporları, yorumun gönderi kimliği, silinmiş içerikte metin yok). Frontend: `moderation-screen.test.tsx` yorum önizlemesi.

### COMMUNITY — Yönetim: İçeriğe Moderasyon İşlemi Uygula

Durum: DEPRECATED (2026-12-19; kod kaldırıldı, uç artık 404 döner)
Not: main birleşmesinde tek moderasyon yolu olarak Admin Service'in Community moderasyonu (GAME-11) esas alındı; gizleme, geri açma ve rapor reddi kararları `POST /api/v1/admin/moderation/cases/{caseId}/actions` ile verilir ve Community'ye `ModerationActionTaken` olayıyla uygulanır (REMOVE kararı Admin'de yoktur), bkz. ADMIN — Community gönderi ve yorum moderasyonu. Bu uç main'e hiç girmedi, başka tüketicisi yoktu.
Sorumlu: Nisa
Tüketici servisler: Frontend (ortak yönetim paneli)

#### Endpoint
POST /api/v1/community/admin/targets/{targetType}/{targetId}/actions

#### Yetkilendirme
Authenticated + `MODERATOR` veya `ADMIN` (aksi 403). İşlemi yapanın kimliği JWT `sub`'dan alınır ve yalnız Community'nin denetim kaydına (`community_moderation_actions`, V185) yazılır; yanıtta dönmez. Hesap silinince bu kayıttaki kimlik anonimleştirilir. CSRF: Gateway çift-gönderim çerezi sözleşmesi.

#### Path Parameters
- targetType: `POST | COMMENT`, zorunlu
- targetId: UUID, zorunlu

#### Request Body
```json
{
  "action": "HIDE | RESTORE | REMOVE | DISMISS",
  "reason": "string, zorunlu, boş olamaz, en çok 500 karakter, kontrol karakteri içeremez"
}
```

#### Response — 200
"Yönetim: Raporlanan İçerik Detayı" ile aynı gövde (işlem sonrası güncel durum ve geçmiş).

İşlem kuralları (gönderi satırı kilitlenerek uygulanır): `HIDE` yalnız `VISIBLE` içeriğe, `RESTORE` yalnız `HIDDEN` içeriğe, `REMOVE` silinmemiş içeriğe, `DISMISS` yalnız açık raporu olan içeriğe uygulanır. `HIDE`/`REMOVE` açık raporları `RESOLVED`, `DISMISS` açık raporları `DISMISSED` yapar ve içeriği değiştirmez. Mevcut rapor moderasyonu akışı (`ModerationService`) kullanılır; işlem ve denetim kaydı aynı transaction'dadır.

#### Hata Durumları
- 400: Eksik/geçersiz `action`, boş/uzun/kontrol karakterli `reason`, geçersiz path
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör ya da admin değil ya da CSRF eksik
- 404: İçerik yok
- 409: İşlem içeriğin güncel durumuna uygun değil (ör. gizli içeriği gizlemek, açık raporu olmayan içerikte `DISMISS`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/admin/targets/{targetType}/{targetId}/actions

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc: 400/403/409; gerçek PostgreSQL: dört işlem, uygun olmayan işlemde 409 ve değişiklik olmaması, rapor durumları, denetim kaydı). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yönetim: Forum Listesi

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (ortak yönetim paneli → Community → Forumlar)

#### Endpoint
GET /api/v1/community/admin/forums

#### Yetkilendirme
Authenticated + `MODERATOR` veya `ADMIN` (aksi 403); `no-store`.

#### Query Parameters
- status: `VISIBLE | HIDDEN`, isteğe bağlı (yoksa ikisi)
- page: tamsayı 0–1000, varsayılan 0
- size: tamsayı 1–50, varsayılan 20

#### Response — 200
```json
{
  "items": [ "Forum Detayı ile aynı forum gövdesi (gizli forumlar dahil)" ],
  "page": 0,
  "hasMore": false
}
```
Forumlar en yeni önce sıralanır.

#### Hata Durumları
- 400: Geçersiz `status`, `page` ya da `size`
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör ya da admin değil
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/admin/forums. Başlık/açıklama düzenleme mevcut `PATCH /api/v1/community/forums/{forumId}` ucuyla yapılır; forum oluşturma Topluluk → Forumlar sayfasında kalır.

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc: 403; gerçek PostgreSQL: gizli forumlar dahil liste, durum filtresi). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Yönetim: Foruma Moderasyon İşlemi Uygula

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (ortak yönetim paneli)

#### Endpoint
POST /api/v1/community/admin/forums/{forumId}/actions

#### Yetkilendirme
Authenticated + `MODERATOR` veya `ADMIN` (aksi 403). İşlem gerekçesiyle denetim kaydına (`target_type = FORUM`) yazılır. CSRF: Gateway çift-gönderim çerezi sözleşmesi.

#### Path Parameters
- forumId: UUID, zorunlu

#### Request Body
```json
{
  "action": "HIDE | RESTORE",
  "reason": "string, zorunlu, boş olamaz, en çok 500 karakter"
}
```

#### Response — 200
"Forum Detayı" ile aynı forum gövdesi (güncel `status`). `HIDE` forumu ve konularını herkesten gizler; `RESTORE` yeniden açar.

#### Hata Durumları
- 400: Eksik/geçersiz `action` ya da `reason`, UUID olmayan `forumId`
- 401: Kimlik yok ya da token geçersiz
- 403: Moderatör ya da admin değil ya da CSRF eksik
- 404: Forum yok
- 409: `REMOVE`/`DISMISS` foruma uygulanamaz ya da forum zaten istenen durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/community/admin/forums/{forumId}/actions

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc; gerçek PostgreSQL: gizle/aç, aynı durumda 409, uygun olmayan işlemde 409, denetim kaydı). Gateway ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Servisler Arası Olay Girişi

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Admin Service, Social Service, Auth Service (üretici olarak); Notification Service ve Admin Service (community olaylarının alıcısı). Servis kimliği: Auth Service servis token'ı

#### Endpoint
POST /internal/events

#### Yetkilendirme
Internal. Gateway'de **route edilmez** (`/api/v1/...` altında değildir). Auth'un servis token'ı sözleşmesine (D4: `typ=svc+jwt`, RS256/JWKS, `iss=ltz-auth`, `aud=community-service`, `jti`, ömür ≤ 60 sn) uyan token kabul edilir ve `SCOPE_events:ingest` kapsamı gerekir; token'ın `sub` değeri zarftaki `producer` ile **tam olarak `svc:<producer>`** olmalıdır (bir servis başkası adına olay yayınlayamaz). Kimlik yoksa/geçersizse 401, kapsam ya da çağıran uyuşmazsa 403; kullanıcı token'ı 401. `iat`, `exp`, `nbf`, `sub` zorunludur. Auth bu kapsamı **çağıran→hedef çifti başına** verir; `admin-service`, `social-service` ve `auth-service` → `community-service` çiftleri Auth tarafından hazır bildirildi (`docs-community/integration/auth/entegrasyon-v2/auth-service-talepleri/auth-requests-05.md` §6). Auth'un olay token'ındaki ek `account_id` claim'i yok sayılır. Auth'un `AccountStatusChanged` teslimi `AUTH_EVENT_TARGETS=community` eklenince başlar. Gerçek servis token'ıyla uçtan uca doğrulama NOT VERIFIED.

#### Request Body (olay zarfı, docs/architecture.md §6.2)
```json
{
  "eventId": "UUID (tekilleştirme anahtarı)",
  "eventType": "ModerationActionTaken | UserBlocked | UserUnblocked | AccountStatusChanged",
  "eventVersion": 1,
  "occurredAt": "ISO-8601 UTC",
  "producer": "admin-service | social-service | auth-service",
  "aggregateId": "UUID",
  "payload": { }
}
```
Zarfta tanımsız alan reddedilir. `producer`, olay türüyle eşleşmelidir (`ModerationActionTaken` yalnız `admin-service`, `UserBlocked`/`UserUnblocked` yalnız `social-service`, `AccountStatusChanged` yalnız `auth-service`); aksi halde 400.

**Kabul edilen olaylar ve yükleri**
- `ModerationActionTaken` (admin-service): `{ "targetType": "POST | COMMENT", "targetId": "UUID", "action": "HIDE | RESTORE | REMOVE | DISMISS", "reportId": "UUID (opsiyonel; yalnız tek raporu hedeflemek için)" }`. `HIDE`: VISIBLE içeriği HIDDEN yapar (yorumsa gönderinin `commentCount`'u düşer); `RESTORE`: HIDDEN içeriği geri açar (sayaç geri artar); `REMOVE`: içeriği kalıcı kaldırır (soft delete, gönderi görselleri silinir; **geri alınamaz**, silinmiş içerik `RESTORE` ile geri gelmez); `DISMISS`: içeriği değiştirmez, raporu reddeder. `HIDE`/`REMOVE` içeriğin açık raporlarını `RESOLVED`, `DISMISS` ise `DISMISSED` yapar. Bulunamayan içerik için olay başarıyla işlenir (etkisiz).
- `UserBlocked` / `UserUnblocked` (social-service): `{ "blockerId": "UUID", "blockedId": "UUID" }` (farklı olmalı). Community yerel `user_blocks` yansımasını günceller; olaylar üretici tarafında yeniden denendiğinden sırayla gelmeyebilir, bu yüzden her (engelleyen, engellenen) çifti için uygulanmış en yeni olayın `occurredAt` değeri `user_block_markers` tablosunda tutulur ve işaretten **daha eski** bir olay `PROCESSED` döner ama etkisizdir (gecikmiş eski `UserBlocked`, sonradan işlenen `UserUnblocked`'ı geri almaz; eşit zamanlı olaylar geliş sırasıyla uygulanır); engelleme iki yönlü uygulanır (akış/arama/profil/yorum listelerinden gizleme, beğeni/yorum/yanıt/repost/rapor engeli).
- `AccountStatusChanged` (auth-service): `{ "accountId": "UUID", "status": "ACTIVE | SUSPENDED | BANNED | DISABLED | ..." }` (Auth'un yayımladığı yük; ikisi de zorunlu, eksikse 400, bilinmeyen durum adları kabul edilir). Olay tekilleştirilir ve kaydedilir (`PROCESSED`/`DUPLICATE`) ama **içeriğe etki etmez**: askıya alınan/yasaklanan hesabın içeriği gizlenmez (Auth bunu zorunlu kılmıyor; ürün kararı bekleniyor).
- Bilinmeyen `eventType` başarıyla yok sayılır (`IGNORED`), üretici yeniden denemesin diye.

#### Response — 200
```json
{
  "eventId": "UUID",
  "outcome": "PROCESSED | DUPLICATE | IGNORED"
}
```
Olay `inbox_events` tablosunda `eventId` ile tekilleştirilir ve etkisiyle aynı transaction'da uygulanır: aynı `eventId` ikinci kez gelirse `DUPLICATE` döner ve hiçbir şey değişmez. Geçersiz yük `inbox`'a işlenmiş diye kaydedilmez.

#### Hata Durumları
- 400: Zarf doğrulama hatası, üretici-olay uyuşmazlığı, geçersiz/eksik yük alanı (bilinmeyen `action`/`targetType`, UUID olmayan alan, `blockerId` = `blockedId`)
- 401: Kimlik yok ya da token geçersiz
- 403: `events:ingest` kapsamı yok ya da token'ın `sub` değeri `svc:<producer>` ile eşleşmiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Admin Service, Social Service ve Auth Service bu ucu servis token'ıyla çağırır. **Community'nin yayınladığı olaylar** (outbox, aynı zarfla alıcıların `POST /internal/events` ucuna iletilir; her çağrı Auth'tan `POST /internal/v1/service-tokens` ile alınan, hedefe bağlı (`aud=admin-service` / `notification-service`) 60 sn'lik servis token'ıyla `Authorization: Bearer` başlığında yapılır; istemci kimliği `community-service`, gizli anahtar `AUTH_COMMUNITY_SERVICE_CLIENT_SECRET` ortam değişkeninden gelir ve boşsa relay hiçbir olay denemez): `ContentReported` → admin-service (`{reportId, targetType, targetId, targetAuthorId, reporterId, reason, detail, reportedAt}`); `CommentCreated` → notification-service (`{commentId, postId, parentCommentId, parentAuthorId, actorId, recipientIds[], isReply}`; `parentAuthorId` yalnız yanıtta dolu, düz yorumda `null`); `PostLiked` → notification-service (`{postId, actorId, recipientId}`); `PostDownvoted` → notification-service (`{postId, actorId, recipientId}`); `PostReposted` → notification-service (`{postId, repostId, actorId, recipientId}`; alınır, bildirim üretmez). Yükler yalnız kimlik içerir (gönderi/yorum/repost metni ve görünen ad taşınmaz); kişi kendi içeriğine yaptığı etkileşim için olay üretilmez. `PostReposted`, docs/architecture.md §6.3 olay kataloğunda henüz yoktur (kataloğa eklenmesi önerilir). Relay varsayılan AÇIKTIR (`ltz.outbox.relay.enabled=true`; entegrasyon testleri kapatır). 2026-12-18 düzeltmesi: `PostDownvoted` önceden yönlendirilemediği için doğrudan FAILED olurdu; artık notification-service'e gider. DEV uçtan uca (2026-12-18): Auth'tan gerçek servis token'ı alındı, `PostLiked`, `PostDownvoted`, `CommentCreated` notification-service'e, `ContentReported` admin-service'e teslim edildi (hepsi SENT; bekleyen/başarısız kayıt yok).

#### Test Durumu
UNIT + INTEGRATION (MockMvc: yetki/doğrulama; gerçek PostgreSQL: moderasyon etkileri ve sayaçlar, tekilleştirme, üretici kontrolü, engelleme yansıması ve olay sırası (geç gelen eski olay yeni durumu ezmez), `AccountStatusChanged` kaydı; giden çağrı: token istemcisi ve `Authorization` başlığı için MockRestServiceServer). Admin/Social/Auth Service ile uçtan uca doğrulama: NOT VERIFIED.

### COMMUNITY — Hesap Verisi Silme (İç Uç)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal. Gateway'de **route edilmez**; kimliksiz açılmaz. Yalnız Auth'un imzaladığı servis token'ı (`Authorization: Bearer`, D4 sözleşmesi: `docs-auth/servis-sozlesmeleri.md` §3) kabul edilir ve **tüm alanları** doğrulanır: `typ=svc+jwt`, yalnız RS256 (imza Auth JWKS'i ile), `iss=ltz-auth`, `aud=community-service` (`ltz-api` kabul edilmez), `sub=svc:auth-service` (**tam eşleşme**), `scope=account:erase` (`SCOPE_account:erase`), `account_id` = yoldaki `{accountId}` (yoksa/farklıysa `403`), `iat`/`nbf`/`exp` (`exp - iat ≤ 60 sn`, saat sapması ≤ 30 sn, `iat` zorunlu), `jti` zorunlu. `roles`, `sid`, `ver`, `amr` servis token'ında aranmaz. Kullanıcı token'ı (`at+jwt`) bu uçta `401`; servis token'ı `/api/v1/community/**` uçlarında `401`.

#### Path Parameters
- accountId: UUID, zorunlu (silinecek hesap)

#### Response — 204
Gövde yok. Kişisel veri silindi/anonimleştirildi **ya da zaten yoktu** (idempotent: ikinci çağrı ve verisi olmayan hesap da `204`). `202` ve yönlendirme (`3xx`) dönülmez; silme tek işlemde ve istek içinde biter.

#### Veri etkisi (tek `@Transactional`, set tabanlı)
- **Gönderiler ve yorumlar** (yazarı bu hesap): metin sabit `[removed]` yer tutucusuyla değiştirilir (repost notu `null`), yazar referansı "silinmiş hesap" kimliğine (`00000000-0000-0000-0000-000000000000`) çevrilir, durum `DELETED` olur; gönderi görselleri silinir. Soft delete ile saklanan eski metinler de temizlenir. Satırlar silinmez, çünkü başkalarının yorumları, yanıtları ve repostları bu satırlara bağlıdır ve **başkalarının verisi silinmez**.
- **Beğeniler**: hesabın beğenileri silinir, gönderilerin `likeCount` değeri düşer; silinen görünür yorumlar `commentCount`'tan çıkar.
- **Raporlar**: hesabın yaptığı raporlar silinir; hesabın içeriği hakkındaki raporlarda yalnız içerik yazarı referansı anonimleşir.
- **Engellemeler** (`user_blocks` ve olay sırası işareti `user_block_markers`): hesabın taraf olduğu satırlar silinir. **Forumlar**: oluşturan referansı anonimleşir.
- **Outbox**: hesabın kimliğini taşıyan tüm olaylar (bekleyen, başarısız, teslim edilmiş) silinir.
- Başka servise çağrı yapılmaz; yalnız `community_db`. Günlüğe yalnız `accountId` yazılır.

#### Hata Durumları
- 400: UUID olmayan `accountId`
- 401: Token yok/bozuk/süresi dolmuş; yanlış `typ`, `aud`, `iss`, algoritma (HS256, `alg=none`) ya da bilinmeyen `kid`; `exp - iat > 60 sn`; `jti`/`iat` yok; kullanıcı token'ı
- 403: `scope` yok/farklı; `sub` ≠ `svc:auth-service`; `account_id` yok ya da yoldaki hesapla aynı değil; tanımsız `/internal/**` yol/yöntem
- 500: Beklenmeyen sunucu hatası (Auth görevi bekletir, yeniden dener)

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth Service `DELETE {COMMUNITY_SERVICE_URL}/internal/v1/accounts/{accountId}` ile doğrudan çağırır (Gateway'den geçmez). Adres Compose'taki `COMMUNITY_SERVICE_URL`; yeni ENV yoktur.

#### Test Durumu
UNIT + INTEGRATION: gerçek RS256 imzalı token'lar ve yerel JWKS sunucusuyla güvenlik zinciri testi (`InternalEndpointSecurityTest`, `JwtConfigTest`), denetleyici kuralları (`AccountErasureControllerTest`) ve gerçek PostgreSQL üzerinde veri etkisi (`AccountDataEraserIntegrationTest`: silme, başkalarının verisine dokunmama, sayaç düzeltmesi, idempotentlik). **Auth Service'in gerçek `ServiceTokenIssuer`'ıyla uyumluluk ve dev ortamında gerçek hesap silme (görevin `CONFIRMED` olması): NOT VERIFIED** (Auth sahibiyle birlikte denenecek).

### COMMUNITY — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır. Game koordinatörü varsayılan **KAPALI** olduğundan bu uçlar canlı akışta çağrılmaz; gerçek Auth + Game + katılımcılar ortak kabulü ve dağıtım **NOT VERIFIED**.
Sorumlu: Nisa (servis sahibi). Bu katılımcı Hamza tarafından kullanıcının açık talimatıyla eklendi; Nisa'nın gözden geçirmesi bekleniyor.
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=community-service`, `sub=svc:game-service` (tam eşleşme), kısa ömürlü. Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`. Kullanıcı JWT'si, `ADMIN` rolü ve başka servis token'ı erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }`.
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "community-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`; finalize: `state` `COMMITTED | ABORTED` (idempotent, prepare'siz ABORTED tombstone yazar); status: durum, karar sürümü, referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION`
- 401/403: token, subject, audience, tür veya kapsam hatalı
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST`, `GAME_IDENTITY_OPERATION_IN_PROGRESS`, `GAME_IDENTITY_OPERATION_CONFLICT`, `GAME_IDENTITY_DECISION_CONFLICT`
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE`
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → community-service (doğrudan RestClient). Karar kaybolursa zamanlanmış çözücü Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular; karar doğrulanmadan engel kalkmaz.
Sayılan ilişkiler: `posts.game_id` (rehber, easter egg ve deneyim gönderileri dahil, tüm durumlar) ve `forums.game_id` (tüm durumlar).
Yazma engeli: gönderi/forum oluşturma ve oyuna bağlama yolları (`GameLinkedWriter`, `GameContentQuotaAdapter`) aynı transaction içinde advisory kilidiyle denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. Referans azaltan yollar engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V183).
Bilinen önceden var olan özellik: servis-token çözücüsü çok-audience token'ı kabul eder (Auth çok-audience token üretmez); davranış değiştirilmedi.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest`, `GameIdentityDecisionClientTest`; mevcut Nisa testleri yeni yazıcıya uyarlandı. Modül `-Pci verify` izole PostgreSQL ile geçti (541 test, Checkstyle yeni ihlal 0). Gerçek Auth + Game + katılımcı ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.

## CONTENT

Sorumlu: Nisa · Gateway: `/api/v1/content/**` · Görevler: CONT-

> **Kapsam (LTZ-NIS-CONT-01 + LTZ-NIS-CONT-02):** taslak oluşturma, düzenleme, silme, görsel yönetimi (CONT-01) ve yayınlama, herkese açık akış, arama, filtre, kategori, kaynak, oyun ilişkisi, öne çıkarma ve çoklu dil (CONT-02). Moderasyon kaynaklı kaldırma/geri alma ve resmî duyuru kuralları (LTZ-NIS-CONT-03) ile hesap silme iç ucu (CONT-19) da bu bölümdedir; yönetici ekranı admin-service'e aittir ve henüz yoktur. Servis entegrasyonlarının güncel durumu: `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Entegrasyon-Raporu.md`. Arayüzün diğer servislerle birleştireceği veriler (yazar adı, oyun kartı), anonim gösterim ve etkinlik duyurusu akışı: `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md`; kararlar: `docs/service-docs/docs-content/decisions/CONT-19-entegrasyon-kararlari.md`.
>
> **Ortak kurallar.**
> - **Kimlik:** yazar yalnız doğrulanmış JWT'nin `sub` claim'inden alınır (gövde/sorgu/başlıktaki kimlik güven kaynağı değildir). Token Auth Service'in JWKS anahtarıyla bu serviste doğrulanır (yalnız RS256, `typ=at+jwt`, `iss=ltz-auth`, `aud=ltz-api`, `exp`/`nbf`/`iat`/`sub` zorunlu); servis token'ı (`svc+jwt`) bu uçlarda kabul edilmez. `/internal/**` altında yalnız iki iç uç açıktır (`POST /internal/events` ve `DELETE /internal/v1/accounts/{accountId}`; yalnız servis token'ı, Gateway'de route edilmez); kalan her iç yol reddedilir.
> - **Herkese açık okuma (ürün kararı, CONT-02):** yalnız şu `GET` uçları kimliksiz (misafir) çağrılabilir: akış (`/contents`), detay (`/contents/{id}`), görsel (`/contents/{id}/images/{imageId}`), yorum listesi (`/contents/{id}/comments`) ve kategori listesi (`/categories`). Hepsi yalnız **yayımlanmış ve silinmemiş** içeriği döndürür; taslak, kaldırılmış ve silinmiş içerik başkası için `404`'tür. Geçersiz/bozuk bir `Authorization: Bearer` başlığı bu uçlarda da `401` döndürür (misafir olarak devam edilmez). Diğer tüm uçlar kimlik ister.
> - Bilinmeyen istek alanları reddedilir (400). Hatalar `ProblemDetail` (RFC 9457). Başkasının **taslağı** hiçbir uçta varlığı sızdırılmadan `404` döner; başkasının yayımlanmış içeriği üzerinde yazma girişimi `403`'tür.
> - **Yayımlanmış içerik düzenlenebilir** (yazarı; resmî duyuruda her `ADMIN`): metin, kategori, kaynak, oyun, çeviri ve görseller değişebilir; metin değişikliklerinde yayın kuralları yeniden denetlenir. Moderatörce kaldırılmış (`REMOVED`) ve arşivlenmiş içerik düzenlenemez (`409`).
> - **Önizleme/ön moderasyon yoktur:** yazar yayınla der demez içerik yayındadır (yayın sonrası moderasyon).
> - **Moderasyon (CONT-10):** content-service moderasyon kaynaklı durum değişikliğini **yalnız admin-service'in `ModerationActionTaken` olayıyla** uygular (`POST /internal/events`, docs/architecture.md moderasyon akışı); moderatör için doğrudan yazma ucu **yoktur**. Karar yayımlanmış içeriği yayından kaldırır (`REMOVED`) ya da geri alır. Karar, gerekçe, karar veren yetkili ve rolü, zaman ve olay değişmez kayda yazılır. Kaldırılmış içerik başkası için `404`'tür, yazarı görür (gerekçeyle) ama düzenleyemez; yazar normal haberini mevcut silme ucuyla silebilmeye devam eder. Salt okunur moderasyon geçmişi `GET /moderation/contents/{id}/actions` ile yalnız `MODERATOR`/`ADMIN`'e açıktır.
> - **Resmî duyuru (CONT-04):** `type=ANNOUNCEMENT` yalnız `ADMIN` tarafından oluşturulur, yayımlanır, düzenlenir, silinir, çevrilir, görsel/kategori/kaynak/oyun değişir; **her `ADMIN`, başka yöneticinin duyurusunu ve taslağını da görür ve yönetir** (yazar alanı değişmez); moderasyon kararıyla kaldırma **ve geri alma** da yalnız `ADMIN` kararıyla uygulanır (olay yükündeki doğrulanmış karar rolü `ADMIN` olmalıdır; `MODERATOR` kararı reddedilir). Yazarın `ADMIN` rolü sonradan alınmışsa kendi duyurusunu da değiştiremez (`403`). Duyuru ayrımı `type` alanıyla yapılır ve akışta `type=ANNOUNCEMENT` filtresiyle ayrı listelenir.
> - **Kampanya (FR-CONT-02):** kampanya içeriği yalnız `ADMIN` tarafından tanımlanır, değiştirilir ve yayımlanır ("Kampanya Tanımla"). Yazarın kendi kampanya haberini silme hakkı sürer. Kullanıcıların diğer haberleri oluşturma ve yayımlama hakkı değişmez.
> - **Denetim kaydı (NFR-SEC-06):** `ADMIN` rolüyle resmî duyuru ve kampanya içeriğinde yapılan her değişiklik ile bütün içeriklerde öne çıkarma ve kampanya işlemleri, işlemle aynı transaction'da `audit_logs`'a yazılır (veritabanında append-only). Okuma ucu yoktur (admin-service aşaması).
> - **İstek sınırları (SECURITY.md §10, §12):** multipart dışındaki gövde en çok 256 KiB (aşımda `413`). Yazma istekleri kullanıcı başına sınırlıdır; aşımda `429` + `Retry-After`: görsel yükleme 30/saat, oyun ve etkinlik bağlama 20/dk, `ADMIN` yazmaları 120/dk, diğer yazmalar 60/dk. Reddedilen istekler de sayılır; sayaçlar servis örneğinin belleğindedir. `GET` ve iç uçlar kapsam dışıdır. Bu `413`/`429` yanıtları aşağıdaki bütün yazma uçları için geçerlidir.
> - **İçerik Üreticisi rolü (CONT-17):** `CONTENT_CREATOR` rolü yalnız yüksek MVP kotalarını açar (saatte 30 yeni içerik, 20 yerine 50 etkin taslak). Normal kayıtlı kullanıcının haber/içerik yayımlama hakkı aynen korunur; öne çıkarma ve duyuru yine yalnız `ADMIN`'dir.
> - **Haberler → Topluluk (2026-12-19, V200):** haberler arayüzde Topluluk sayfasının "Haberler" sekmesine taşındı (backend birleşmedi; bu servis aynı kalır). Yayımlanmış içeriğe **yukarı/aşağı oy** (kişi başına tek oy) ve **yorum/yanıt** (tek seviye) eklendi; kart, detay ve yönetim listesi `interaction` özeti taşır. Yukarı oy (ilk kez) ve yorum/yanıt, içerik sahibine (yanıtta üst yorumun yazarına da) notification-service üzerinden bildirim olur (outbox; bkz. "Giden olay sözleşmeleri (haber bildirimleri)"); aşağı oy ve kişinin kendi işlemi bildirim üretmez. İçerikte en az bir görsel varsa yayın için gövde asgarisi (30) aranmaz. Kategori kataloğuna oyun türü (`GENRE`) eklendi; akış birden çok kategoriyle (`categories`) ve oyun adı eşleşmesiyle (`matchGameIds`) filtrelenir. Resmî duyuru akışta sabitlenmez; yayın zamanına göre sıralanır.
>
> **İçerik gövdesi (`ContentResponse`)** — oluşturma, detay, düzenleme, yayın, öne çıkarma, çeviri, kategori, kaynak ve oyun uçları aynı gövdeyi döndürür:
> ```json
> {
>   "id": "UUID",
>   "authorId": "UUID",
>   "type": "NEWS | ANNOUNCEMENT | USER_CONTENT",
>   "status": "DRAFT | PUBLISHED | REMOVED | ARCHIVED (REMOVED: moderatörce kaldırıldı)",
>   "locale": "tr | en (metnin dili: istenen dilde çeviri varsa o, yoksa içeriğin ilk dili)",
>   "title": "string",
>   "summary": "string | null",
>   "body": "string | null",
>   "images": [ { "id": "UUID", "contentId": "UUID", "mimeType": "image/jpeg | image/png", "sizeBytes": 0, "width": 0, "height": 0, "sortOrder": "0-5", "contentUrl": "/api/v1/content/contents/{contentId}/images/{imageId}", "createdAt": "ISO-8601 UTC", "altTr": "string | null", "altEn": "string | null" } ],
>   "createdAt": "ISO-8601 UTC",
>   "updatedAt": "ISO-8601 UTC",
>   "gameId": "UUID | null (ilişkili LTZ oyunu)",
>   "categories": ["PC", "UPDATE"],
>   "sources": [ { "title": "string | null", "url": "https://... | null", "date": "YYYY-MM-DD | null (eski kayıtlar)" } ],
>   "sourcePublicationDate": "YYYY-MM-DD | null",
>   "featured": false,
>   "publishedAt": "ISO-8601 UTC | null (taslakta null)",
>   "availableLocales": ["tr", "en"],
>   "removedAt": "ISO-8601 UTC | null (yalnız moderatörce kaldırılmış içerikte; yazara, resmî duyuruda her yöneticiye)",
>   "removalReason": "string | null (kaldırma gerekçesi; karar veren yetkili dönmez)",
>   "eventId": "UUID | null (resmî duyurunun bağlı olduğu etkinlik)",
>   "campaign": "null (kampanya olmayan içerik) | { \"startsAt\": \"ISO-8601 UTC | null\", \"endsAt\": \"ISO-8601 UTC\", \"status\": \"UPCOMING | ACTIVE | EXPIRED\" }",
>   "interaction": { "upvoteCount": 0, "downvoteCount": 0, "score": 0, "commentCount": 0, "myVote": "UP | DOWN | null" }
> }
> ```
> `campaign` yalnız kampanya içeriğinde doludur, diğerlerinde `null`. `interaction` (V200) oy ve yorum özetidir: `score` = yukarı − aşağı, `commentCount` görünür yorum sayısı, `myVote` çağıranın oyu (misafirde ya da oy yoksa `null`). Taslakta sayaçlar 0'dır.

### CONTENT — İçerik Taslağı Oluştur

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/content/contents

#### Yetkilendirme
Authenticated (kayıtlı her kullanıcı). `type=ANNOUNCEMENT` (resmî LTZ duyurusu) oluşturma ve yayımlama yalnız `ADMIN` rolüyle yapılabilir (`roles` claim'i); normal kullanıcı için `403`. `MODERATOR` duyuru oluşturamaz. `NEWS` ve `USER_CONTENT` ek rol gerektirmez; kayıtlı kullanıcı kendi içeriğini yayımlayabilir. Yazar (`authorId`) ve durum (`status`) istemciden alınmaz: yazar oturumdan, durum her zaman `DRAFT`'tır.

#### Request Body
```json
{
  "type": "NEWS | ANNOUNCEMENT | USER_CONTENT, zorunlu, yalnız büyük harfli ad",
  "locale": "tr | en, opsiyonel (varsayılan tr; içeriğin ilk dili)",
  "title": "string, zorunlu, boşluk dışında en az 1, en çok 150 karakter, tek satır (kontrol karakteri yok)",
  "summary": "string, opsiyonel, en çok 500 karakter; boş/boşluk metin 'yok' sayılır",
  "body": "string, opsiyonel, en çok 20000 karakter, satır sonu ve sekme dışında kontrol karakteri yok; boş/boşluk metin 'yok' sayılır (düz metin; HTML/Markdown yorumlanmaz)"
}
```
Taslak doğrulaması yayın doğrulamasından ayrıdır: taslak yalnız başlık ister; özet/gövde boş olabilir. Yayın için gereken asgari uzunluklar (MVP kuralı: başlık en az 5, gövde en az 30 karakter; baştaki ve sondaki boşluklar sayılmaz; özet için asgari yok; 2026-12-19: içerikte en az bir görsel varsa gövde için asgari yoktur, gövde boş olabilir; "görsel var" bilgisi istemciden alınmaz, sunucudaki görsel kayıtlarından gelir) **yalnız yayın sırasında** (ve yayımlanmış içeriğin metni değişirken) uygulanır ve taslak kaydetmeyi engellemez.

#### Response — 201
`ContentResponse` (yukarıdaki ortak gövde); `status=DRAFT`, `publishedAt=null`, `images=[]`, `categories=[]`, `sources=[]`, `featured=false`, `availableLocales=[<ilk dil>]`.

#### Hata Durumları
- 400: Doğrulama hatası (eksik/boş `title`, geçersiz `type`/`locale`, uzunluk, kontrol karakteri, bilinmeyen alan örn. `authorId`/`status`/`featured`, bozuk JSON); gövde `violations[]` içinde alan adı ve mesaj döner, girdi değeri döndürülmez
- 401: Kimlik yok, token geçersiz/süresi dolmuş ya da servis token'ı
- 403: Normal kullanıcı `ANNOUNCEMENT` oluşturmaya çalıştı
- 409: Aynı yazarın aynı türde aynı metne (büyük/küçük harf ve boşluk farkı yok sayılır) sahip etkin içeriği zaten var (mükerrer); ya da etkin taslak sınırı doldu (MVP kuralı: aynı anda en çok 20 etkin taslak; `CONTENT_CREATOR` için 50)
- 429: Saatlik oluşturma sınırı aşıldı (MVP kuralı: kullanıcı başına saatte en çok 10 yeni içerik, `CONTENT_CREATOR` için 30; silinen içerikler de sayılır, **silme kotayı sıfırlamaz**); `Retry-After: 3600`
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (MockMvc güvenlik zinciri gerçek RS256 token + yerel JWKS ile; servis kuralları; gerçek PostgreSQL entegrasyonu). **İzole PostgreSQL ile çalıştırıldı ve geçti (2026-11-06).** Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): gerçek Auth token'ıyla `201` (`authorId` = `sub`), tokensız `401`, `PLAYER` için `ANNOUNCEMENT` `403`, `ADMIN` için `201`; Gateway üzerinden çerez→Bearer: CSRF başlığı yokken `403`, yabancı `Origin` `403`, geçerli istek `201`. `ContentProductDecisionsHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL): `PLAYER` ve `MODERATOR` duyuru oluşturamaz (`403`), `ADMIN` oluşturur. `ContentSafeguardsHttpIntegrationTest`: 20 eşzamanlı istekte saatlik sınır aşılmaz (10 `201`, 10 `429`; kilit kapatılınca testin 12 `201` ile başarısız olduğu 2026-11-30'da doğrulandı); gövde sınırı `413`; yazar başına yazma sınırı.

### CONTENT — İçerik Akışı (Liste, Arama, Filtre)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/contents

#### Yetkilendirme
Public (misafir dahil). Yalnız yayımlanmış ve silinmemiş içerik listelenir; taslak/kaldırılmış/silinmiş içerik hiçbir koşulda görünmez. Kendi taslakları için "Yönetim Listesi" kullanılır.

#### Query Parameters
- q: string, opsiyonel, 2–100 karakter, kontrol karakteri yok. Arama (CONT-12): başlık, özet ve gövdede büyük/küçük harf duyarsız **"içerir"** eşleşmesi (V105 `pg_trgm` GIN indeksleriyle desteklenir); içeriğin **tüm dillerindeki** metinlerine bakar. `%`, `_` ve `!` karakterleri düz metin olarak aranır (joker değildir); tek karakter `400`, boşluk/boş metin "arama yok" sayılır. Harf katlamasını sütun ve desen için aynı veritabanı `lower()` fonksiyonu yapar. Gözlenen davranış (PostgreSQL 17, `en_US.utf8`): `İ`→`i` ve `I`→`i` olduğundan `istanbul`, `İstanbul` ve `ISTANBUL` aynı içeriği bulur; **noktasız `ı` büyük `I` ile eşleşmez** (`ışık` araması `Işık` başlığını bulmaz, `Işık` araması bulur).
- category: string, opsiyonel, kategori kodu (`GET /categories`; ör. `PC`, `UPDATE`); tek kategori, geriye uyumlu
- categories: string, opsiyonel, **tekrarlanabilir** (`?categories=RPG&categories=PC`), en çok 10 kategori kodu (2026-12-19). İçerik seçilenlerden **herhangi birine** sahipse eşleşir (VEYA); diğer filtrelerle VE ile birleşir. Platform, konu ve tür (`GENRE`) kodları birlikte kullanılabilir.
- matchGameIds: UUID, opsiyonel, tekrarlanabilir, en çok 10 (2026-12-19, birleşik arama). İstemci aynı arama metniyle Game Service'te bulduğu oyunların kimliklerini gönderir; `q` verilmişse içerik metni **içeriyorsa ya da** bu oyunlardan birine bağlıysa eşleşir. `q` yoksa yok sayılır. Kategori, tarih ve diğer filtreler yine VE ile uygulanır.
- gameId: UUID, opsiyonel, ilişkili oyun
- type: `NEWS | ANNOUNCEMENT | USER_CONTENT`, opsiyonel
- eventId: UUID, opsiyonel, yalnız bu etkinliğe bağlı resmî duyurular
- campaignStatus: `UPCOMING | ACTIVE | EXPIRED`, opsiyonel, yalnız o durumdaki kampanya içerikleri (durum sorgu anında hesaplanır; `category=CAMPAIGN` bütün kampanyaları verir)
- featured: boolean, opsiyonel (`true` yalnız öne çıkanlar, `false` öne çıkmayanlar)
- from: ISO-8601 an, opsiyonel, yayınlanma zamanı alt sınırı (dahil)
- to: ISO-8601 an, opsiyonel, yayınlanma zamanı üst sınırı (hariç); `from` < `to` olmalı
- locale: `tr | en`, opsiyonel, varsayılan `tr`. İstenen dilde çeviri varsa o dilin başlık/özeti, yoksa içeriğin ilk dili gösterilir.
- limit: tamsayı, opsiyonel, 1–50, varsayılan 20
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor` (opak, en çok 200 karakter); aynı filtrelerle gönderilmelidir

Sıralama sabittir: yayınlanma zamanına göre yeniden eskiye (eşitlikte `id` azalan). Düzenleme `publishedAt` değerini değiştirmez; düzenlenen içerik akışta yukarı çıkmaz. Resmî duyuru sabitlenmez. Sayfalama keyset'tir (sayfa numarası/toplam sayı yoktur); yeni içerik eklenirken sayfalar kaymaz.

#### Response — 200
```json
{
  "items": [
    {
      "id": "UUID",
      "authorId": "UUID",
      "type": "NEWS | ANNOUNCEMENT | USER_CONTENT",
      "locale": "tr | en (gösterilen dil)",
      "title": "string",
      "summary": "string | null",
      "gameId": "UUID | null",
      "categories": ["PC", "UPDATE"],
      "coverImageUrl": "/api/v1/content/contents/{contentId}/images/{imageId} | null",
      "featured": false,
      "publishedAt": "ISO-8601 UTC",
      "eventId": "UUID | null",
      "campaign": { "startsAt": "ISO-8601 UTC | null", "endsAt": "ISO-8601 UTC", "status": "UPCOMING | ACTIVE | EXPIRED" },
      "coverImageAlt": "string | null (gösterilen dilde; yoksa diğer dildeki)",
      "interaction": { "upvoteCount": 0, "downvoteCount": 0, "score": 0, "commentCount": 0, "myVote": "UP | DOWN | null" }
    }
  ],
  "nextCursor": "string | null (null ise son sayfa)"
}
```
Kart gövde (`body`) taşımaz; kapak görseli ilk (en düşük `sortOrder`) görseldir.

**Yazar adı:** content yazar için yalnız `authorId` döndürür; ad, e-posta ya da başka kişi bilgisi saklamaz ve döndürmez. Görünen ad User Service'tendir: oturumlu arayüz sayfanın benzersiz `authorId` değerlerini `POST /api/v1/user/profiles/batch` ile tek istekte alır (üst sınır 50; bu akışın `limit` üst sınırıyla aynı). **Misafir bu toplu ucu kullanamaz (`401`)**; misafir listesinde ad için User'da anonim toplu okuma beklenir (`docs/service-docs/docs-content/user-service/talep/req-01.md`).

#### Hata Durumları
- 400: Geçersiz sorgu parametresi (limit 1–50 dışı, `locale` tr/en dışı, küçük harfli/bozuk `category` ya da `categories` öğesi, 10'dan fazla `categories`/`matchGameIds`, UUID olmayan `matchGameIds`, `q` çok uzun/kontrol karakteri içeriyor ya da 1 karakter, geçersiz `type`/`gameId`/`featured`/tarih, `from` ≥ `to`, bozuk/başka akışa ait `cursor`)
- 401: Gönderilen `Authorization` başlığı geçersiz (başlıksız misafir isteği 401 değildir)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL: yalnız yayımlanmış içerik, filtreler, tarih aralığı, keyset sayfalama ve eşit zaman damgası, dil seçimi, arama kaçışları, SQL enjeksiyon denemesi; izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): anonim akış ve `gameId` filtresi Gateway üzerinden doğrulandı. İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): `q`, `type`, `category`, `featured`, `from`/`to` filtreleri Gateway üzerinden misafir olarak doğrulandı; kartta `authorId` vardır, e-posta yoktur. Kart alan kümesi `ContentProductDecisionsHttpIntegrationTest` ile sabitlenir. `ContentCampaignAndEventLinkHttpIntegrationTest`: `eventId` ve `campaignStatus` filtreleri. Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): aynı filtreler Gateway üzerinden misafir olarak doğrulandı. `categories`, `matchGameIds` ve `interaction` (2026-12-19): `NewsInteractionHttpIntegrationTest#feedFiltersByAnyOfSeveralCategoriesAndMatchesGameNamesInTheUnifiedSearch` ve `#votesAreOnePerPersonChangeableRemovableAndShownOnDetailAndFeed`, `JdbcContentFeedIntegrationTest`; modül `verify` PASS. DEV'e dağıtıldı (2026-12-20); akış uçlarına özel DEV denetimi yapılmadı.

### CONTENT — Kategori Listesi

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/categories

#### Yetkilendirme
Public (misafir dahil). Kategoriler **sabit listedir** (migration ile eklenir); kategori yönetim ucu yoktur (ürün kararı). Liste: platform (`PC`, `PLAYSTATION`, `XBOX`, `NINTENDO_SWITCH`, `MOBILE`, `VR`), konu (`INDUSTRY`, `RELEASE`, `UPDATE`, `ESPORTS`, `GUIDE`, `HARDWARE`, `COMMUNITY`, `EVENT`, `CAMPAIGN`; `CAMPAIGN` yalnız kampanya ucuyla atanır) ve oyun türü (V200, 2026-12-19: `ACTION`, `ADVENTURE`, `RPG`, `STRATEGY`, `SIMULATION`, `SHOOTER`, `SPORTS`, `RACING`, `FIGHTING`, `SURVIVAL`, `HORROR`, `PUZZLE`, `PLATFORMER`, `MMO`, `MOBA`, `BATTLE_ROYALE`, `INDIE`) olmak üzere 32 kayıt (6 + 9 + 17). Tür kategorileri içeriğe diğer kategorilerle aynı uçla atanır ve aynı en çok 5 kategori sınırına dahildir.

#### Response — 200
```json
[
  { "code": "PC", "kind": "PLATFORM | TOPIC | GENRE", "nameTr": "string", "nameEn": "string" }
]
```
Sabit sıraya göre döner.

#### Hata Durumları
- 401: Gönderilen `Authorization` başlığı geçersiz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/categories

Diğer mikroservisler:
-

#### Test Durumu
UNIT (MockMvc) + INTEGRATION (sabit kategoriler, kısıtlar; izole PostgreSQL ile çalıştırıldı ve geçti; 2026-12-19 sonrası `ContentRepositoryIntegrationTest` 32 kaydı doğrular). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): anonim liste Gateway üzerinden `200`.

### CONTENT — İçerik Getir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/contents/{contentId}

#### Yetkilendirme
Public (misafir dahil) — yalnız **yayımlanmış ve silinmemiş** içerik için. Sahibi kendi içeriğini her durumda (silinmemişse; taslak dahil) görür; resmî duyurunun taslağını ve kaldırılmış halini her `ADMIN` görür. Diğer herkes için taslak ve kaldırılmış içerik `404`'tür.

#### Path Parameters
- contentId: UUID, zorunlu

#### Query Parameters
- locale: `tr | en`, opsiyonel. İstenen dilde çeviri varsa o, yoksa içeriğin ilk dili döner; `availableLocales` mevcut çevirileri listeler.

#### Response — 200
`ContentResponse` (yukarıdaki ortak gövde).

**Yazar adı:** yalnız `authorId` döner. Arayüz görünen adı `GET /api/v1/user/profiles/{userId}` ile alır (misafire de açık); `404` anonim gösterilir (bkz. `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md`).

#### Hata Durumları
- 400: Geçersiz UUID ya da `locale` tr/en dışı
- 401: Gönderilen `Authorization` başlığı geçersiz
- 404: İçerik yok, silinmiş ya da çağıran için görünmez (başkasının taslağı)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti; 2026-11-06). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): anonim detay Gateway üzerinden `200`; hesap silmeyle silinen içerik `404`. İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): misafir `?locale=en` çevirisini okudu; yasaklanan yazarın haberi `200` kaldı. Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): resmî duyuru taslağını başka yönetici gördü, oyuncu ve misafir `404` aldı.

### CONTENT — İçerik Düzenle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PATCH /api/v1/content/contents/{contentId}

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. **Taslak ve yayımlanmış** içerik düzenlenebilir; yayımlanmış içerikte sonuç yayın kurallarını sağlamalıdır. Yazar, tür, dil, durum, öne çıkarma ve yayın zamanı bu uçla değiştirilemez (bu alanlar istekte kabul edilmez, 400). Bu uç içeriğin **ilk dilindeki** metni değiştirir; diğer dil için `PUT .../translations/{locale}` kullanılır.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
Kısmi güncelleme: verilen alan değişir, verilmeyen (null) alan olduğu gibi kalır; en az bir alan zorunludur.
```json
{
  "title": "string, opsiyonel, en çok 150 karakter, tek satır; boş olamaz",
  "summary": "string, opsiyonel, en çok 500 karakter; boş/boşluk metin alanı temizler",
  "body": "string, opsiyonel, en çok 20000 karakter; boş/boşluk metin alanı temizler"
}
```
Hiçbir şeyi değiştirmeyen istek `200` döner ve `updatedAt` değişmez. Düzenleme `publishedAt` değerini değiştirmez (akış sırası korunur).

#### Response — 200
`ContentResponse`.

#### Hata Durumları
- 400: Doğrulama hatası, hiçbir alan verilmedi, başlık boş, bilinmeyen alan (örn. `type`, `status`, `authorId`, `featured`)
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının **yayımlanmış** içeriğini düzenleme girişimi; ya da `ADMIN` rolü olmayan birinin resmî duyuruyu düzenlemesi (yazarı olsa bile)
- 404: İçerik yok/silinmiş ya da başkasının taslağı (varlığı sızdırılmaz)
- 409: İçerik düzenlenemez durumda (moderatörce kaldırılmış `REMOVED` ya da `ARCHIVED`); yeni metin yazarın başka bir etkin içeriğiyle aynı (mükerrer); eşzamanlı değişiklik (`@Version`)
- 422: Yayımlanmış içeriğin yeni metni yayın kurallarını sağlamıyor (başlık en az 5; görselsiz içerikte gövde en az 30 karakter); `issues[]` (örn. `tr:BODY_TOO_SHORT`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): taslakta `PATCH` Gateway üzerinden `200`. Yayımlanmış içeriğin düzenlenmesi gerçek yığında denenmedi (NOT VERIFIED). `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı. Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): **yayımlanmış** haber Gateway üzerinden düzenlendi (misafir ve arama yeni başlığı gördü), yayın kuralını bozan düzenleme `422` aldı; yayımlanmış duyuruyu başka yönetici düzenledi. Yukarıdaki "yayımlanmış içerik gerçek yığında denenmedi" notu bu denemeyle kapanmıştır.

### CONTENT — İçerik Yayınla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/content/contents/{contentId}/publish

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Yalnız `DRAFT` içerik yayımlanır; **ön moderatör onayı yoktur** (yayın sonrası moderasyon). `ANNOUNCEMENT` yalnız `ADMIN` yayımlayabilir. Yayın kuralları (CONT-18, MVP: başlık en az 5, gövde en az 30 karakter; 2026-12-19: içerikte en az bir görsel varsa gövde asgarisi yok) içeriğin **tüm dillerdeki** çevirileri için denetlenir.

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 200
`ContentResponse`; `status=PUBLISHED`, `publishedAt` yayın anı. İçerik aynı andan itibaren herkese açık akışta ve detayda görünür.

#### Hata Durumları
- 401: Kimlik yok ya da token geçersiz
- 403: Normal kullanıcı `ANNOUNCEMENT` yayımlamaya çalıştı; ya da başkasının yayımlanmış içeriği
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik zaten yayımlanmış; ya da taslak olmayan (`REMOVED`/`ARCHIVED`) içerik
- 422: Yayın kuralları sağlanmıyor; `issues[]` eksikleri `<dil>:<kod>` olarak listeler (`TITLE_TOO_SHORT`, `BODY_TOO_SHORT`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/publish

Diğer mikroservisler:
- Yok. (Yayın olayı/bildirim üretilmez. Haber bildirimleri yalnız oy ve yorumda üretilir: bkz. "Giden olay sözleşmeleri (haber bildirimleri)".)

#### Test Durumu
UNIT + INTEGRATION (yayın kuralları, duyuru yetkisi, taslak→yayın→akış→silme tutarlılığı; izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): gerçek Auth token'ıyla yazarın haberi ve `ADMIN` duyurusu yayımlandı (doğrudan content-service). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden çerez→Bearer + CSRF ile `200`. `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı.

### CONTENT — İçeriği Öne Çıkar

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/featured

#### Yetkilendirme
Admin (yalnız `ADMIN` rolü; ürün kararı). Yalnız yayımlanmış içerik öne çıkarılabilir. İşlem idempotenttir; işlemi yapan yönetici ve zaman kaydedilir.

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 200
`ContentResponse`; `featured=true`.

#### Hata Durumları
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` rolü yok
- 404: İçerik yok ya da silinmiş
- 409: İçerik yayımlanmış değil
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/featured

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): gerçek `ADMIN` token'ıyla `200` (doğrudan content-service). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `200`; `featured=true` filtresinde göründü.

### CONTENT — Öne Çıkarmayı Kaldır

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/featured

#### Yetkilendirme
Admin (yalnız `ADMIN` rolü). İdempotenttir: zaten öne çıkarılmamış içerikte de `200` döner.

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 200
`ContentResponse`; `featured=false`.

#### Hata Durumları
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` rolü yok
- 404: İçerik yok ya da silinmiş
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/featured

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): gerçek `ADMIN` ile Gateway üzerinden `200`; filtreden düştü.

### CONTENT — Çeviri Ekle / Değiştir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/translations/{locale}

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Desteklenen diller `tr` ve `en`'dir. İçeriğin **ilk dili** bu uçla değiştirilemez (onun için `PATCH`); yalnız diğer dil eklenir/tam değiştirilir. Taslak ve yayımlanmış içerik için çalışır; yayımlanmış içerikte çeviri yayın kurallarını sağlamalıdır.

#### Path Parameters
- contentId: UUID, zorunlu
- locale: `tr | en`, zorunlu

#### Request Body
Tam değiştirme: gönderilmeyen özet/gövde temizlenir.
```json
{
  "title": "string, zorunlu, boşluk dışında 1–150 karakter, tek satır",
  "summary": "string, opsiyonel, en çok 500 karakter; boş metin alanı temizler",
  "body": "string, opsiyonel, en çok 20000 karakter; boş metin alanı temizler"
}
```

#### Response — 200
`ContentResponse` (eklenen/değiştirilen dilde: `locale` = `{locale}`).

#### Hata Durumları
- 400: Geçersiz `locale` (tr/en dışı), ilk dil için çağrı, doğrulama hatası, bilinmeyen alan
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda (`REMOVED`/`ARCHIVED`); eşzamanlı değişiklik
- 422: Yayımlanmış içeriğin çevirisi yayın kurallarını sağlamıyor; `issues[]` (örn. `en:BODY_TOO_SHORT`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/translations/{locale}

Diğer mikroservisler:
- Yok. (Otomatik çeviri sağlayıcısı kullanılmaz; çeviriyi yazar girer.)

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `en` ekleme `200`. `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı.

### CONTENT — Çeviri Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/translations/{locale}

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. İçeriğin ilk dilindeki metin silinemez. Çeviri fiziksel olarak silinir (saklama süresi 0 gün).

#### Path Parameters
- contentId: UUID, zorunlu
- locale: `tr | en`, zorunlu

#### Response — 200
`ContentResponse` (içeriğin ilk dilinde).

#### Hata Durumları
- 400: Geçersiz `locale` ya da ilk dil silinmeye çalışıldı
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/başkasının taslağı ya da o dilde çeviri yok
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/translations/{locale}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `200`. `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı.

### CONTENT — Kategorileri Değiştir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/categories

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak ve yayımlanmış içerik. Kategoriler sabit listeden seçilir (`GET /categories`); yeni kategori eklenemez.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
Tam değiştirme; boş liste tüm kategorileri kaldırır, tekrar eden kodlar tek sayılır.
```json
{ "categories": ["PC", "UPDATE"] }
```
En çok 5 kod, her kod en çok 32 karakter. `CAMPAIGN` kampanya ucuna aittir: kampanya içeriğinde istekte olmasa da korunur ve 5 sınırına sayılır; kampanya olmayan içerikte istekte yer alırsa `400`.

#### Response — 200
`ContentResponse`.

#### Hata Durumları
- 400: Liste yok/5'ten fazla, boş kod, bilinmeyen kategori kodu, bilinmeyen alan
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/categories

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `EVENT` ataması `200`. **Etkinlik duyurusu (bu aşama):** `ADMIN` `ANNOUNCEMENT` oluşturur, `EVENT` kategorisi atar ve yayımlar; akış `type=ANNOUNCEMENT&category=EVENT` ile listeler. Event Service ile bağlantı (`eventId`, otomatik oluşturma, iptal eşitlemesi) yoktur. Test: `ContentProductDecisionsHttpIntegrationTest`. `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı.

### CONTENT — Kaynakları Değiştir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/sources

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak ve yayımlanmış içerik. Kaynak bağlantısı yalnız saklanır ve gösterilir; **sunucu bu adrese hiçbir zaman istek atmaz** (SSRF yüzeyi yoktur).

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
Tam değiştirme; boş liste tüm kaynakları kaldırır. En çok 3 kaynak; sıra korunur. Ad veya HTTPS bağlantısından biri dolu olabilir; tamamen boş satırlar kaydedilmez.
Eski istemcilerin kaynak satırındaki `date` alanı geriye uyumluluk için kabul edilir ve eski `source_date` kolonunda saklanır; yeni arayüz haber başına tek tarih için `/publication-date` ucunu kullanır.
```json
{
  "sources": [
    { "title": "string | null, isteğe bağlı, en çok 150 karakter", "url": "https://... | null, isteğe bağlı; doluysa yalnız https, boşluksuz, en çok 500 karakter, kullanıcı bilgisi (user:pass@) yok" }
  ]
}
```

#### Response — 200
`ContentResponse`.

#### Hata Durumları
- 400: Liste yok/3'ten fazla, girilmiş bağlantıda `http://`, `javascript:`, `data:` ve diğer https dışı adresler, boşluklu/çok uzun bağlantı, bilinmeyen alan
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/sources

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION — `ContentWorkflowControllerTest` (başlıksız ve yalnız bağlantılı kaynak 200; http, `javascript:`/`data:` şeması, denetim karakteri, uzunluk, gelecek tarih, bilinmeyen alan ve 4 kaynaktan fazlası 400), `ContentMetadataServiceTest` (yalnız bağlantı saklanır, boş satır atlanır, https kuralı), `ContentProductDecisionsHttpIntegrationTest` (detay alan listesinde V202 `sourcePublicationDate`). Modül `-Pci verify` izole PostgreSQL ile geçti (472 test, 0 hata, 0 atlama; coverage %94,9; 2026-12-20).

### CONTENT — Yayın Tarihini Değiştir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/publication-date

#### Yetkilendirme
İçeriğin yazarı; resmî duyuruda ayrıca her ADMIN. Taslak veya yayımlanmış içerik düzenlenebilir; kaldırılmış ve arşivlenmiş içerik düzenlenemez.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
`{ "date": "YYYY-MM-DD" }` veya tarihi temizlemek için `{ "date": null }`. Gelecek tarih reddedilir. Bu alan haber başına tektir; `publishedAt` sunucu yayın anından ayrıdır.

#### Response — 200
`ContentResponse`; `sourcePublicationDate` yeni değeri taşır.

#### Hata Durumları
- 400: Geçersiz/gelecek tarih veya gövde
- 401: Kimlik yok/geçersiz
- 403: Yetki yok
- 404: İçerik yok ya da sahiplik gizleme
- 409: İçerik düzenlenemez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend, API Gateway üzerinden.

#### Test Durumu
UNIT — `ContentWorkflowControllerTest` (tarih atama ve `null` ile temizleme 200; gelecek tarih, bozuk metin ve bilinmeyen alan 400; oturumsuz 401), `ContentMetadataServiceTest` (tarih içerikte tutulur ve temizlenir). Modül `-Pci verify` izole PostgreSQL ile geçti (472 test, 0 hata, 0 atlama; coverage %94,9; 2026-12-20). Not: Jackson'ın varsayılan hoşgörülü `LocalDate` çözümlemesi `2026-11-01T10:00:00Z` gibi bir tarih-saati gün tarihine indirip kabul eder; katı `YYYY-MM-DD` istenirse ayrı karar gerekir.

### CONTENT — Oyun Bağla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/game

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak ve yayımlanmış içerik. Oyun, game-service'in oyun kataloğunda doğrulanır (aşağıda); doğrulanamazsa ilişki yazılmaz.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
```json
{ "gameId": "UUID, zorunlu" }
```

#### Response — 200
`ContentResponse`; `gameId` dolu.

#### Hata Durumları
- 400: `gameId` yok/geçersiz UUID, bilinmeyen alan
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 422: Oyun katalogda yok ya da yayında değil
- 503: game-service yanıt vermedi (zaman aşımı/bağlantı/beklenmeyen yanıt); ilişki yazılmaz, iç hata ayrıntısı döndürülmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/game

Diğer mikroservisler:
RestClient ile game-service `POST /api/v1/game/games/batch` (gövde `{ "gameIds": ["UUID"] }`; yanıttaki `items[]` içinde bulunan oyun geçerlidir, `unavailable[]` içindeki geçersizdir). Doğrulama veritabanı transaction'ı dışında yapılır; adres `ltz.clients.game-service.url` (`GAME_SERVICE_URL`) ile ayarlanır. Çağrı Gateway'e uğramaz; servisler arası çağrı sözleşmesi docs/api.md GAME bölümündedir.

#### Test Durumu
UNIT (RestClient `MockRestServiceServer` ile; hata/boş yanıt senaryoları dahil) + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): content ucu gerçek Auth token'ı ve gerçek game-service ile denendi: yayındaki oyun `200`, katalogda olmayan oyun `422`, arşivlenen oyun `422`, geri alınınca `200`, game-service kapalıyken `503` ve ilişki yazılmadı. İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden bağlama `200`. Uygulamadaki istemci bean'inin yapılandırılan okuma zaman aşımını uyguladığı ve yönlendirme izlemediği `GameCatalogClientWiringTest` ile ayrıca sınanır (sahte game-service).

### CONTENT — Oyun Bağını Kaldır

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/game

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak ve yayımlanmış içerik. İdempotenttir.

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 200
`ContentResponse`; `gameId=null`.

#### Hata Durumları
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriği
- 404: İçerik yok/başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/game

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `200`, `gameId` `null`.

### CONTENT — Yönetim Listesi (Kendi İçeriklerim ve Resmî Duyurular)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/me/contents

#### Yetkilendirme
Authenticated. `scope=OWN` (varsayılan): yalnız çağıranın silinmemiş içerikleri (taslak, yayımlanmış, moderatörce kaldırılmış); yazar yalnız token'dan alınır. `scope=OFFICIAL`: yalnız `ADMIN`; bütün yöneticilerin silinmemiş resmî duyuruları (taslaklar dahil).

#### Query Parameters
- scope: `OWN | OFFICIAL`, opsiyonel
- status: `DRAFT | PUBLISHED | REMOVED`, opsiyonel (`ARCHIVED` değeri kabul edilir ama bu durumda içerik üretilmez)
- type: içerik türü, opsiyonel (`OFFICIAL` ile yalnız `ANNOUNCEMENT`)
- locale: `tr | en`, varsayılan `tr`
- limit: 1–50, varsayılan 20
- cursor: önceki yanıttaki `nextCursor` (bu listeye özeldir; herkese açık akışın imleci geçmez)

Sıra: oluşturulma zamanına göre yeniden eskiye. `Cache-Control: no-store, private`.

#### Response — 200
```json
{ "items": [ { "id": "UUID", "authorId": "UUID", "type": "NEWS", "status": "DRAFT", "locale": "tr", "title": "string", "summary": "string | null", "gameId": null, "eventId": null, "campaign": null, "categories": [], "coverImageUrl": null, "coverImageAlt": null, "featured": false, "createdAt": "ISO-8601 UTC", "updatedAt": "ISO-8601 UTC", "publishedAt": null, "removedAt": null, "removalReason": null } ], "nextCursor": null }
```
Karar veren yetkili dönmez. Her öğe ayrıca `interaction` (V200; `ContentResponse` ile aynı oy/yorum özeti) taşır.

#### Hata Durumları
- 400: Geçersiz parametre, `limit` 1–50 dışı, bozuk ya da başka listeye ait imleç, `OFFICIAL` ile duyuru dışı `type`
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` olmayanın `scope=OFFICIAL` isteği
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/me/contents

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS: sahiplik, durum/tür filtresi, sayfalama, rol). Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): Gateway üzerinden kendi listesi, misafir `401`, oyuncu `OFFICIAL` `403`, yönetici başka yöneticinin taslağını listeledi.

### CONTENT — Son Taslak (Haber Paylaş taslağı)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/me/contents/latest-draft

#### Yetkilendirme
Authenticated. Yalnız çağıranın (`sub`) kendi taslağı döner; başkasının taslağına bu uçla ulaşılamaz (yazar filtresi token'dan gelir, istemciden kimlik alınmaz). `type=ANNOUNCEMENT` yalnız `ADMIN` (yalnız kendi duyuru taslağı; diğer yöneticilerin taslakları için Yönetim Listesi `scope=OFFICIAL` kullanılır).

#### Query Parameters
- type: `NEWS | ANNOUNCEMENT | USER_CONTENT`, opsiyonel, varsayılan `NEWS`

Taslak kaydı mevcut uçlarla yapılır ("İçerik Taslağı Oluştur", "İçerik Düzenle" ve kategori/oyun/görsel uçları); bu uç yalnız okur. Otomatik kaydetme yoktur. Yayımlanan içerik `DRAFT` olmaktan çıktığı için bir sonraki çağrıda dönmez (etkin taslak temizlenmiş olur).

#### Response — 200
`ContentResponse` (ortak gövde): çağıranın bu türdeki silinmemiş taslakları içinde `updatedAt` değeri en yeni olanı (eşitlikte `id` azalan); başlık, özet, gövde, kategoriler, oyun, kaynaklar, çeviriler ve görseller dahil. Metin içeriğin ilk dilindedir. `Cache-Control: no-store, private`.

#### Response — 204
Taslak yok (gövde yok, `Cache-Control: no-store, private`).

#### Hata Durumları
- 400: Geçersiz `type`
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` olmayanın `type=ANNOUNCEMENT` isteği
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/me/contents/latest-draft ("Haber Paylaş" ekranı açılırken bir kez; admin panelindeki resmî duyuru ekranı `type=ANNOUNCEMENT` ile).

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `NewsInteractionHttpIntegrationTest#latestDraftIsTheMostRecentlySavedOwnDraft` (gerçek HTTP portu + PostgreSQL, yerel JWKS: en son kaydedilen kendi taslağı, başkasının taslağı dönmez, yayımlanınca `204`, oyuncunun duyuru isteği `403`). Modül `verify` PASS (2026-12-19). DEV (2026-12-20, V200/V156/V164 uygulandı): gerçek Auth token'larıyla uçtan uca betik 32/32 PASS (taslak yokken `204`, kaydedilen taslak `200`); tarayıcıda Haber Paylaş formu açıldı. Frontend: son taslak okunamazsa boş form ve uyarı gösterilir ("İçerik bulunamadı" yerine).

### CONTENT — Habere Oy Ver / Oyu Geri Al

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/vote
DELETE /api/v1/content/contents/{contentId}/vote

#### Yetkilendirme
Authenticated. Oy veren yalnız token sahibidir (`sub`); kişi başına içerik başına **tek oy** (veritabanında `(content_id, user_id)` birincil anahtarı). Yalnız **yayımlanmış ve silinmemiş** içerik oylanır (haber, resmî duyuru ve kullanıcı içeriği aynı kurala tabidir). Kendi içeriğine oy verilebilir ama bildirim üretmez.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body (`PUT`)
```json
{ "vote": "UP | DOWN, zorunlu" }
```
Aynı oyun tekrarı değişiklik yapmaz; karşı oy önceki oyu değiştirir. `DELETE` oyu geri alır (oy yoksa da `200`). Bilinmeyen alan `400`.

#### Response — 200
```json
{ "contentId": "UUID", "myVote": "UP | DOWN | null", "upvoteCount": 0, "downvoteCount": 0, "score": 0 }
```
`score` = `upvoteCount` − `downvoteCount`. Sayaçlar içerik satırında tutulur ve aynı transaction'da güncellenir (satır kilidiyle; eşzamanlı oylarda kayıp yok).

**Bildirim:** kişinin o habere **ilk** yukarı oyu, içerik sahibine bir kez `NewsUpvoted` olayı üretir (outbox, aynı transaction). Oyu geri alıp yeniden vermek, aşağıdan yukarıya çevirmek ya da tekrarlanan istek ikinci olay üretmez (`content_upvote_notices`). Aşağı oy ve kendi içeriğine oy olay üretmez. Bkz. "Giden olay sözleşmeleri (haber bildirimleri)".

#### Hata Durumları
- 400: Geçersiz UUID, `vote` eksik/geçersiz, bilinmeyen alan, bozuk JSON
- 401: Kimlik yok ya da token geçersiz
- 404: İçerik yok/silinmiş, ya da çağıranın göremediği içerik (başkasının taslağı; varlığı sızdırılmaz)
- 409: içerik yayımlanmış değil (kendi taslağı, moderatörce kaldırılmış ya da arşivlenmiş)
- 429: Yazma sınırı (kullanıcı başına 60/dk; `ADMIN` 120/dk)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/vote (Topluluk → Haberler kartı ve detay).

Diğer mikroservisler:
- content-service → notification-service: `NewsUpvoted` (outbox aktarıcısı).

#### Test Durumu
INTEGRATION: `NewsInteractionHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): tek oy, değiştirme, geri alma, skor; detay ve akış kartında `interaction.myVote`; misafir `401`, geçersiz oy `400`; taslağa oy `409`/`404`; ilk yukarı oyda tek `NewsUpvoted`, tekrar/geri alıp yeniden verme/aşağı oy/kendi oyu olay üretmez. Modül `verify` PASS (2026-12-19). DEV (2026-12-20, V200/V156/V164 uygulandı): gerçek Auth token'larıyla uçtan uca betik 32/32 PASS (oy verme, değiştirme, geri alma).

### CONTENT — Yorumları Listele

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/contents/{contentId}/comments

#### Yetkilendirme
Public (misafir dahil) — yalnız **yayımlanmış ve silinmemiş** içerik için; sahibi kendi taslağının (boş) listesini, resmî duyuruda her `ADMIN` görür; diğerleri için `404`. Geçersiz `Authorization` başlığı `401`.

#### Path Parameters
- contentId: UUID, zorunlu

#### Query Parameters
- limit: 1–100, varsayılan 50
- cursor: string, opsiyonel, önceki yanıttaki `nextCursor` (opak, en çok 200 karakter)

Sıra: oluşturulma zamanına göre **eskiden yeniye** (eşitlikte `id`). Yanıtlar tek seviyelidir: `parentId` her zaman kök yorumdur.

#### Response — 200
```json
{
  "items": [
    { "id": "UUID", "contentId": "UUID", "parentId": "UUID | null", "authorId": "UUID | null", "body": "string | null", "status": "VISIBLE | DELETED | REMOVED", "createdAt": "ISO-8601 UTC" }
  ],
  "nextCursor": "string | null",
  "commentCount": 0
}
```
`DELETED` (yazarınca silindi) ve `REMOVED` (moderatör/yönetici kaldırdı) yorumda `authorId` ve `body` `null` döner; bu yorumlar yalnız görünür yanıtı olan kök yorumsa yer tutucu olarak listelenir, aksi halde hiç dönmez. `commentCount` görünür yorum sayısıdır. Yazar adı User Service'ten `authorId` ile alınır (content kişi verisi döndürmez).

#### Hata Durumları
- 400: Geçersiz UUID, `limit` 1–100 dışı, bozuk ya da çok uzun `cursor`
- 401: Gönderilen `Authorization` başlığı geçersiz
- 404: İçerik yok/silinmiş ya da çağıran için görünmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/comments

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `NewsInteractionHttpIntegrationTest#commentsRepliesNotificationsAndDeletionRules` (misafir liste, yer tutucu, sayaç). Modül `verify` PASS (2026-12-19). DEV (2026-12-20): yorumlar haber detayında tarayıcıda listelendi.

### CONTENT — Yorum Yaz

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/content/contents/{contentId}/comments

#### Yetkilendirme
Authenticated. Yazar yalnız token'dan (`sub`) alınır. Yalnız **yayımlanmış** içeriğe yorum yazılır.

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
```json
{
  "body": "string, zorunlu, baştaki/sondaki boşluk dışında 1–2000 karakter, satır sonu ve sekme dışında kontrol karakteri yok (düz metin; HTML/Markdown yorumlanmaz)",
  "parentId": "UUID, opsiyonel (yanıt verilen görünür yorum; aynı içeriğe ait olmalı)"
}
```
Yanıta verilen yanıt kök yorumun altına yerleşir (tek seviye).

#### Response — 201
`{ "id": "UUID", "contentId": "UUID", "parentId": "UUID | null", "authorId": "UUID", "body": "string", "status": "VISIBLE", "createdAt": "ISO-8601 UTC" }`

**Bildirim:** her yorum ve yanıt bir `NewsCommented` olayı üretir (outbox, aynı transaction). Alıcılar: içerik sahibi ve (yanıtsa) üst yorumun yazarı; yorumu yazan ve tekrarlar çıkarılır, alıcı kalmazsa olay yazılmaz (kendi içeriğine kendi yorumu bildirimsizdir).

#### Hata Durumları
- 400: `body` boş/yalnız boşluk, 2000 karakteri aşıyor, kontrol karakteri; geçersiz `parentId`; bilinmeyen alan; bozuk JSON
- 401: Kimlik yok ya da token geçersiz
- 404: İçerik yok/görünmez; `parentId` yok, başka içeriğe ait ya da silinmiş/kaldırılmış
- 409: içerik yayımlanmış değil
- 429: Yazma sınırı (kullanıcı başına 60/dk; `ADMIN` 120/dk)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/comments

Diğer mikroservisler:
- content-service → notification-service: `NewsCommented` (outbox aktarıcısı).

#### Test Durumu
INTEGRATION: `NewsInteractionHttpIntegrationTest#commentsRepliesNotificationsAndDeletionRules` (yorum, yanıt, yanıta yanıtın köke yerleşmesi, olay alıcıları ve `isReply`, kendi yorumunda olay yok, boş gövde `400`, misafir `401`) ve `#draftsCannotBeVotedOrCommentedAndOthersDoNotLearnTheyExist`. Modül `verify` PASS (2026-12-19). DEV (2026-12-20, V200/V156/V164 uygulandı): gerçek Auth token'larıyla uçtan uca betik 32/32 PASS (yorum yazma ve sahibine bildirim).

### CONTENT — Yorum Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/comments/{commentId}

#### Yetkilendirme
Authenticated. **Yorumun yazarı** kendi yorumunu siler (`DELETED`); **`MODERATOR` ya da `ADMIN`** başkasının yorumunu kaldırır (`REMOVED`). Başka herkes `403`. İçerik çağıran için görünür olmalıdır.

#### Path Parameters
- contentId: UUID, zorunlu
- commentId: UUID, zorunlu

#### Response — 204
Gövde yok. Metin listede bir daha gösterilmez; görünür yanıtı olan kök yorum yer tutucu olarak kalır. `commentCount` bir azalır. Yorum raporlama: "Haber ve Haber Yorumu Raporla" (2026-12-20; req-02 uygulandı). Moderasyon kararıyla kaldırılan yorum admin-service'ten `RESTORE` ile geri açılabilir; yazarın sildiği yorum geri gelmez.

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Kimlik yok ya da token geçersiz
- 403: yorumun yazarı değil ve moderatör/yönetici değil
- 404: İçerik görünmez; yorum yok, başka içeriğe ait ya da zaten silinmiş/kaldırılmış
- 429: Yazma sınırı (kullanıcı başına 60/dk; `ADMIN` 120/dk)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/comments/{commentId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `NewsInteractionHttpIntegrationTest#commentsRepliesNotificationsAndDeletionRules` (başkası `403`, yazar `204` + yer tutucu, ikinci silme `404`, moderatör kaldırması `204`, sayaç). Modül `verify` PASS (2026-12-19). DEV'e dağıtıldı (2026-12-20); silme ucu DEV'de ayrıca denenmedi.

### CONTENT — Haber ve Haber Yorumu Raporla

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend; admin-service (rapor olayının alıcısı)

#### Endpoint
- POST /api/v1/content/contents/{contentId}/reports — haberin (resmî duyuru dahil) raporu
- POST /api/v1/content/contents/{contentId}/comments/{commentId}/reports — haber yorumunun raporu

#### Yetkilendirme
Authenticated (kayıtlı her kullanıcı). Raporlayan oturumdan alınır. Hedef **yayımlanmış** haber ve o haberdeki **görünür** yorum olmalıdır. Kendi haberini ya da yorumunu raporlamak `422`'dir. Aynı kişi aynı hedefi bir kez raporlar (`409`). Kişi başına saatte en çok 20 rapor (`429`, `Retry-After: 3600`; eşzamanlı istekler kişi bazında kilitlenir). Raporlayan kimliği hedefin yazarına ve kamuya gösterilmez.

#### Path Parameters
- contentId: UUID, zorunlu
- commentId: UUID, zorunlu (yalnız yorum raporu)

#### Request Body
```json
{
  "reason": "SPAM | HARASSMENT | HATE_SPEECH | SEXUAL_CONTENT | VIOLENCE | ILLEGAL_CONTENT | MISINFORMATION | OTHER, zorunlu (Community rapor gerekçeleriyle aynı liste)",
  "detail": "string, opsiyonel, en çok 500 karakter; satır sonu ve sekme dışında kontrol karakteri yok; boşluk metin 'yok' sayılır"
}
```

#### Response — 201
```json
{ "id": "UUID", "targetType": "NEWS | NEWS_COMMENT", "targetId": "UUID", "contentId": "UUID", "reason": "SPAM", "status": "OPEN", "createdAt": "ISO-8601 UTC" }
```
Rapor `content_reports` tablosuna yazılır ve aynı transaction'da outbox'a `ContentReported` v1 olayı eklenir. Olay admin-service `POST /internal/events` ucuna iletilir ve moderasyon kuyruğunda vaka açılır (bkz. "Giden olay sözleşmeleri"). Rapor durumu yalnız admin kararıyla değişir: kaldırma `RESOLVED`, ret `DISMISSED` (bkz. "İç Olay Girişi").

#### Hata Durumları
- 400: Geçersiz UUID, eksik/bilinmeyen `reason`, `detail` 500 karakteri aşıyor ya da kontrol karakteri içeriyor (`violations[]`)
- 401: Kimlik yok ya da token geçersiz
- 404: Haber görünmez; yorum yok, başka habere ait ya da görünür değil
- 409: Aynı hedef daha önce raporlandı; haber yayımlanmış değil
- 422: Kendi haberini ya da yorumunu raporlama
- 429: Saatlik rapor sınırı (20) ya da genel yazma sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/reports ve /api/v1/content/contents/{contentId}/comments/{commentId}/reports. Haber kartı ve detayındaki "İçerik işlemleri" menüsünde "Raporla" (sahibi olmayan, giriş yapmış kullanıcı); yorum satırında "Raporla". Form Community rapor diyaloğudur (`ReportDialog`, Haberler kendi ucunu verir).

Diğer mikroservisler:
Content → Admin: `ContentReported` v1 (Auth çifti `content-service → admin-service: events:ingest`, 2026-12-20).

#### Test Durumu
INTEGRATION — `ContentReportHttpIntegrationTest` (gerçek HTTP portu + izole PostgreSQL): oturumsuz 401; kendi haberi ve kendi yorumu 422; başkasının yayımlanmış haberine rapor 201 (yanıt alanları, DB satırı, `REPORT` kümeli `ContentReported` outbox olayı ve yükü); ikinci rapor 409; başkasının taslağı, olmayan haber, başka haberin altındaki ya da silinmiş yorum 404; kendi taslağı 409; boş gövde, geçersiz gerekçe, 500 karakteri aşan ya da denetim karakterli açıklama ve bilinmeyen alan 400; boş açıklama `null` saklanır; saatte 20 rapor sınırında 429 ve `Retry-After: 3600`. Modül `-Pci verify` izole PostgreSQL ile geçti (472 test, 0 hata, 0 atlama; coverage %94,9; 2026-12-20). DEV (2026-12-20, V200/V156/V164 uygulandı): gerçek Auth token'larıyla uçtan uca betik 32/32 PASS: haber raporu 201, ikinci rapor 409, kendi haberi 422, yorum raporu 201, geçersiz gerekçe 400, oturumsuz 401; rapor olayları `SENT`, Admin `moderation_cases` satırları `content-service|NEWS` ve `content-service|NEWS_COMMENT` (`context_id` = haber) olarak açıldı. Tarayıcıda (5001) haber detayından rapor gönderildi ve başarı mesajı göründü.

### CONTENT — Moderasyon Hedefi (Admin kuyruğu önizlemesi)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (yönetim paneli moderasyon kuyruğu)

#### Endpoint
GET /api/v1/content/moderation/targets/{targetType}/{targetId}

#### Yetkilendirme
Authenticated; yalnız `MODERATOR` ya da `ADMIN` rolü (`roles` claim'i), aksi `403`. Salt okunurdur; karar bu serviste verilmez.

#### Path Parameters
- targetType: `NEWS | NEWS_COMMENT`, zorunlu
- targetId: UUID, zorunlu (haber ya da yorum kimliği)

#### Response — 200
```json
{ "targetType": "NEWS_COMMENT", "targetId": "UUID", "contentId": "UUID (haber)", "contentType": "NEWS | ANNOUNCEMENT", "title": "haberin varsayılan dildeki başlığı", "body": "haber gövdesi ya da yorum metni; yazarınca silinmiş yorumda null", "status": "PUBLISHED | REMOVED | ... ya da VISIBLE | REMOVED | DELETED", "authorId": "UUID" }
```
Kaldırılmış hedefin metni de döner (geri açma kararı verilebilsin diye). Silinmiş (soft delete) haber `404`'tür.

#### Hata Durumları
- 400: Geçersiz `targetType` ya da UUID
- 401: Kimlik yok ya da token geçersiz
- 403: `MODERATOR`/`ADMIN` değil
- 404: Haber ya da yorum yok
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/moderation/targets/{targetType}/{targetId} (`fetchContentModerationTarget`; moderasyon kuyruğunda "Haber önizlemesini aç" / "Yorum önizlemesini aç").

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION — `ContentReportHttpIntegrationTest`: oturumsuz 401, `PLAYER` 403, `MODERATOR` ve `ADMIN` 200 (haber ve yorum önizleme alanları doğrulandı), olmayan hedef 404, geçersiz hedef türü 400. Modül `-Pci verify` izole PostgreSQL ile geçti (472 test, 0 hata, 0 atlama; coverage %94,9; 2026-12-20). DEV (2026-12-20): normal kullanıcı `403` doğrulandı; DEV'de `MODERATOR`/`ADMIN` ile `200` denenmedi (yönetici oturumu kullanılamadı).

### CONTENT — Giden olay sözleşmeleri (haber bildirimleri ve raporlar)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: notification-service, admin-service

#### Endpoint
- POST {NOTIFICATION_SERVICE_URL}/internal/events (content-service → notification-service; `NewsUpvoted`, `NewsCommented`; Gateway'de değil)
- POST {ADMIN_SERVICE_URL}/internal/events (content-service → admin-service; `ContentReported`, 2026-12-20; Gateway'de değil). Yönlendirme olay türüne göredir (`RoutingEventDelivery`); alıcısı tanımsız tür teslim denenmeden `FAILED` olur.

#### Yetkilendirme
Auth'tan `POST /internal/v1/service-tokens` ile alınan 60 sn'lik servis token'ı: `clientId: "content-service"`, `audience: "notification-service"`, `scope=events:ingest`, `sub=svc:content-service` (Auth çifti 2026-12-19'da eklendi). Rapor olayı için `audience: "admin-service"`, `scope=events:ingest` (Auth çifti 2026-12-20). Başka hedef/kapsam verilmedi. Gizli anahtar mevcut `AUTH_CONTENT_SERVICE_CLIENT_SECRET` değişkeninden gelir (yeni ENV yok); boşsa aktarıcı hiçbir olayı denemez ve olaylar `PENDING` bekler.

#### Request Body
Zarf (docs/architecture.md §6.2): `{ eventId, eventType, eventVersion: 1, occurredAt, producer: "content-service", aggregateId, payload }`. Yüklerde başlık, gövde, yorum metni ya da kişi verisi yoktur; yalnız kimlikler.
```json
{ "eventType": "NewsUpvoted", "aggregateId": "<contentId>", "payload": { "contentId": "UUID", "actorId": "UUID", "recipientId": "UUID (içerik sahibi)" } }
```
```json
{ "eventType": "NewsCommented", "aggregateId": "<commentId>", "payload": { "commentId": "UUID", "contentId": "UUID", "parentCommentId": "UUID | null (kök yorum)", "parentAuthorId": "UUID | null", "actorId": "UUID", "recipientIds": ["UUID (1–2: içerik sahibi ve/veya üst yorumun yazarı; actorId hariç)"], "isReply": false } }
```
Admin'e (rapor; gerekçe açıklaması kullanıcı metnidir, kişi verisi taşımaz):
```json
{ "eventType": "ContentReported", "aggregateId": "<reportId>", "payload": { "reportId": "UUID", "targetType": "NEWS | NEWS_COMMENT", "targetId": "UUID", "contentId": "UUID (haber)", "targetAuthorId": "UUID", "reporterId": "UUID", "reason": "SPAM | ...", "detail": "string | null", "reportedAt": "ISO-8601 UTC" } }
```

#### Response — 204
Teslim edildi (`SENT`). Teslim **en az bir kez**dir: aktarıcı 5 sn'de bir zamanı gelmiş olayları `FOR UPDATE SKIP LOCKED` ile kiralar (60 sn), teslimi transaction dışında yapar; 2xx dışı her yanıt teslim sayılmaz ve üstel geri çekilmeyle (10 sn × 2^deneme, en çok 1 sa) yeniden denenir; 10. denemede `FAILED`. Tanınmayan olay türü ya da bozuk yük hemen `FAILED` olur. Notification `eventId` ile tekilleştirdiğinden tekrar teslim mükerrer bildirim üretmez. `SENT` olaylar 14 gün sonra silinir. Aktarıcı `LTZ_CONTENT_OUTBOX_RELAY_ENABLED=false` ile kapatılabilir (varsayılan açık).

#### Hata Durumları
- 401 / 403 (Notification): token yok/yanlış hedef, kapsam ya da üretici → yeniden denenir, sonra `FAILED`
- 400 `INVALID_EVENT` / 422 `UNSUPPORTED_EVENT` (Notification) → yeniden denenir, sonra `FAILED`

#### Bağlantı
Diğer mikroservisler:
- Alıcı: NOTIFICATION → "Olay alımı (iç uç)" (`NEWS_UPVOTED`, `NEWS_COMMENTED`); ADMIN → "Community gönderi ve yorum moderasyonu" (`ContentReported`, Content kaynağı V164).
- Auth çiftleri: `content-service → notification-service: events:ingest`, `content-service → admin-service: events:ingest`.

#### Test Durumu
UNIT + INTEGRATION: `NotificationEventClientTest` (yalnız `aud=notification-service`/`events:ingest` token'ıyla istek, zarf alanları Notification `InboundEventRequest` ile birebir, token yoksa istek yok, 403/422/503 teslim sayılmaz); `NewsNotificationRelayHttpIntegrationTest` (gerçek HTTP uçları + PostgreSQL: oy ve yorum olayı zarf olarak teslim edilir, `SENT` olur ve tekrar gönderilmez; başarısız teslim geri çekilir, son denemede `FAILED`; tanınmayan tür alıcıya gitmeden `FAILED`; test ortamında gizli anahtar yokken aktarıcı boşta). Alıcı tarafı: notification-service `NewsNotificationTest`. Modüller `verify` PASS (2026-12-19). Router ve `AdminEventClient` için otomatik test yazılmadı (NOT IMPLEMENTED); `NewsNotificationRelayHttpIntegrationTest` beklentisi router'a göre güncellendi, henüz çalıştırılmadı. DEV (2026-12-20, V200/V156/V164 uygulandı): gerçek Auth token'larıyla uçtan uca betik 32/32 PASS: yukarı oy ve yorum bildirimleri sahibine ulaştı, aşağı oy, kendi oyu ve kendi yorumu bildirim üretmedi, oyu geri alıp yeniden vermek ikinci bildirim açmadı; rapor olayları admin-service'e teslim edildi (`SENT`).

### CONTENT — Kampanya Tanımla / Güncelle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/campaign

#### Yetkilendirme
Yalnız `ADMIN`, yönetebildiği içerikte (kendi içeriği ya da herhangi bir resmî duyuru); taslak ve yayımlanmış içerik. `CAMPAIGN` kategorisi bu uçla birlikte atanır.

#### Path Parameters
- contentId: UUID

#### Request Body
```json
{ "startsAt": "ISO-8601 | null", "endsAt": "ISO-8601 (zorunlu, gelecekte)" }
```
Fiyat ve indirim alanı yoktur. Süresi dolan içerik yayında kalır, durumu `EXPIRED` olur. Zamanlar milisaniyeye kırpılır.

#### Response — 200
`ContentResponse` (`campaign` dolu).

#### Hata Durumları
- 400: `endsAt` yok ya da geçmişte, `startsAt` ≥ `endsAt`, başka 5 kategori dolu (kampanya kategorisi sınıra sayılır)
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` değil; başkasının yayımlanmış haberi
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda; eşzamanlı değişiklik
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/campaign

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `ContentCampaignAndEventLinkHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS). UNIT: durum sınır anları. Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): oyuncu `403`, `ADMIN` `200`/`ACTIVE`, misafir filtresi, oyuncunun diğer içerik hakkı sürdü.

### CONTENT — Kampanyayı Kaldır

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/campaign

#### Yetkilendirme
Yalnız `ADMIN`, yönetebildiği içerikte. Geçerlilik tarihleri ve `CAMPAIGN` kategorisi birlikte kaldırılır; kampanya olmayan içerikte etkisizdir.

#### Path Parameters
- contentId: UUID

#### Response — 200
`ContentResponse` (`campaign: null`).

#### Hata Durumları
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` değil; başkasının yayımlanmış haberi
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/campaign

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `ContentCampaignAndEventLinkHttpIntegrationTest`. Gerçek servis yığınında kaldırma ucu denenmedi (NOT VERIFIED).

### CONTENT — Duyuruyu Etkinliğe Bağla (EVT-22)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/content/contents/{contentId}/event

#### Yetkilendirme
Yalnız `ADMIN`; yalnız `ANNOUNCEMENT` (herhangi bir yöneticinin duyurusu), taslak ya da yayımlanmış. Duyuru elle yazılır; etkinlikten otomatik içerik üretilmez.

#### Path Parameters
- contentId: UUID

#### Request Body
```json
{ "eventId": "UUID" }
```

**Doğrulama:** `GET {EVENT_SERVICE_URL}/api/v1/event/events/{eventId}`; çağıran yöneticinin **kendi access token'ı** iletilir (`docs/service-docs/docs-auth/servis-sozlesmeleri.md` §3.5). Yanıttan yalnız `id`, `status`, `endsAt` okunur. Bağlanabilir: `status` `PLANNED` ya da `ACTIVE` **ve** `endsAt` gelecekte (event-service süresi geçen etkinliğin durumunu bugün değiştirmez). Token saklanmaz ve loglanmaz; yönlendirme izlenmez; yeniden deneme yoktur. Aynı etkinliğe yeniden bağlama etkisizdir ve Event sorulmaz.

**Sonradan iptal ya da tamamlanma:** content bunu öğrenmez (olay ya da eşitleme yoktur). Duyuru yayında ve bağlantılı kalır, metni değişmez; yayımlama sırasında etkinlik yeniden sorulmaz. Güncel durumu arayüz Event'ten okur; Event detayı oturum ister (KD-4), bu yüzden misafir durumu göremez. Gerekirse bir yönetici duyuruyu elle günceller, bağlantıyı kaldırır ya da duyuruyu siler.

#### Response — 200
`ContentResponse` (`eventId` dolu).

#### Hata Durumları
- 400: `eventId` yok/geçersiz, içerik resmî duyuru değil
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` değil
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda; eşzamanlı değişiklik
- 422: Etkinlik yok, iptal edilmiş, tamamlanmış ya da bitiş zamanı geçmiş
- 429: Bağlama sınırı (20/dk)
- 503: event-service doğrulanamadı (zaman aşımı, bağlantı, `401`/`403`/`5xx`, yönlendirme ya da beklenmeyen yanıt); bağlantı yazılmaz
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/event

Diğer mikroservisler:
content-service → event-service (`EVENT_SERVICE_URL`, doğrudan; kullanıcı adına çağrı). Yeni ENV, Auth izni ve Event kod değişikliği yoktur.

#### Test Durumu
INTEGRATION: `ContentCampaignAndEventLinkHttpIntegrationTest` (**sahte** event sunucusu: durumlar, süre, hata ve yönlendirme, token iletimi). Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): **gerçek** event-service ile bağlama `200`, olmayan ve süresi geçmiş (durumu hâlâ `PLANNED`) etkinlik `422`, Event kapalıyken `503`; organizatör hesabı gerçek Auth akışıyla silinince Event etkinliği `CANCELLED` yaptı, duyuru bağlı ve yayında kaldı, yeni bağlama `422`. Dağıtılmış dev ortamında doğrulama: NOT VERIFIED.

### CONTENT — Etkinlik Bağını Kaldır

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/event

#### Yetkilendirme
Yalnız `ADMIN`; taslak ya da yayımlanmış resmî duyuru. Bağ yoksa etkisizdir. Event sorulmaz.

#### Path Parameters
- contentId: UUID

#### Response — 200
`ContentResponse` (`eventId: null`).

#### Hata Durumları
- 400: İçerik resmî duyuru değil
- 401: Kimlik yok ya da token geçersiz
- 403: `ADMIN` değil
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/event

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION: `ContentCampaignAndEventLinkHttpIntegrationTest`. Gerçek servis yığınında kaldırma ucu denenmedi (NOT VERIFIED).

### CONTENT — Moderasyon Geçmişi

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (moderasyon ekranı)

#### Endpoint
GET /api/v1/content/moderation/contents/{contentId}/actions

#### Yetkilendirme
Moderator / Admin (`MODERATOR` ya da `ADMIN`, yalnız doğrulanmış JWT'nin `roles` claim'i). **Salt okunurdur**; bu yolda yazma yöntemi yoktur (`POST`/`PUT`/`PATCH`/`DELETE` → `405`): yayından kaldırma ve geri alma yalnız admin-service olayıyla yapılır ("İç Olay Girişi"). Rol, içerik aranmadan önce denetlenir (rolsüz kullanıcı için `403`, içeriğin varlığı sızdırılmaz). Karar veren yetkilinin kimliği ve rolü yalnız bu uçta döner; içeriğin yazarına gösterilmez.

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 200
En yeni karar önce (boş olabilir):
```json
[
  {
    "id": "UUID (moderasyon kaydı)",
    "contentId": "UUID",
    "action": "REMOVE | RESTORE",
    "resultingStatus": "REMOVED | PUBLISHED",
    "actorId": "UUID (kararı veren moderatör/yönetici)",
    "actorRole": "MODERATOR | ADMIN (admin-service'in doğruladığı rol)",
    "source": "ADMIN_SERVICE",
    "reason": "string",
    "reportId": "UUID | null (bağlı rapor)",
    "createdAt": "ISO-8601 UTC"
  }
]
```

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Kimlik yok ya da token geçersiz (servis token'ı kullanıcı uçlarında geçmez)
- 403: `MODERATOR`/`ADMIN` rolü yok
- 404: İçerik yok ya da silinmiş
- 405: Yazma yöntemi denendi (doğrudan karar ucu yoktur)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/moderation/contents/{contentId}/actions

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (rol denetimi, yazma yöntemlerinin 405'i, geçmiş sırası ve alanları; izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): gerçek `ADMIN` token'ıyla geçmiş okundu (kayıt, aşağıdaki simüle moderasyon çağrısından). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): Gateway üzerinden `ADMIN` `200` (kaydı olmayan içerikte boş liste), oyuncu `403`.

### CONTENT — İç Olay Girişi (admin-service kararı)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Admin Service (üretici). 2026-12-20: Admin'in Content vakaları (V164) kararlarını bu uca gönderir (`CommunityModerationDelivery`, `ltz.admin.content.url`); Auth çifti `admin-service → content-service: events:ingest` eklendi.

#### Endpoint
POST /internal/events

#### Yetkilendirme
Internal. Gateway'de **route edilmez** (`/api/v1/...` altında değildir). Auth'un servis token'ı sözleşmesine (D4: `typ=svc+jwt`, RS256/JWKS, `iss=ltz-auth`, `aud=content-service`, `jti`, ömür ≤ 60 sn) uyan token ve `SCOPE_events:ingest` kapsamı gerekir; token'ın `sub` değeri zarftaki `producer` ile **tam olarak `svc:<producer>`** olmalıdır (bir servis başkası adına olay yayınlayamaz). Kimlik yoksa/geçersizse 401 (kullanıcı token'ı dahil), kapsam ya da çağıran uyuşmazsa 403. Auth'ta `admin-service → content-service: events:ingest` çifti 2026-12-20'de eklendi (önceki talep: `docs/service-docs/docs-content/auth-service/talep/req-01.md`). **Karar yetkisi iki katmanda denetlenir:** admin-service kararı veren kullanıcının rolünü doğrular ve yüke `moderatorRole` olarak yazar; servis token'ı çağrıyı yapan servisin admin-service olduğunu kanıtlar, bu yüzden content-service yükteki doğrulanmış role güvenir. Content-service ayrıca içerik türünü **kendi veritabanından** okuyup yetkiyi içerik türüne göre denetler (aşağıdaki tablo). İstemci/kullanıcı hiçbir şekilde karar veremez.

#### Request Body (olay zarfı, docs/architecture.md §6.2)
```json
{
  "eventId": "UUID (tekilleştirme anahtarı)",
  "eventType": "ModerationActionTaken",
  "eventVersion": 1,
  "occurredAt": "ISO-8601 UTC",
  "producer": "admin-service",
  "aggregateId": "UUID",
  "payload": {
    "targetType": "CONTENT (haber) | NEWS_COMMENT (haber yorumu, 2026-12-20)",
    "targetId": "UUID (içerik ya da yorum)",
    "action": "REMOVE | RESTORE | DISMISS",
    "moderatorId": "UUID (REMOVE/RESTORE için zorunlu: kararı veren yetkili)",
    "moderatorRole": "MODERATOR | ADMIN (REMOVE/RESTORE için zorunlu: kararı veren kullanıcının admin-service tarafından doğrulanmış rolü)",
    "reason": "string (REMOVE/RESTORE için zorunlu, 1-500 karakter)",
    "reportId": "UUID (opsiyonel; bağlı rapor)"
  }
}
```
Zarfta tanımsız alan reddedilir. `ModerationActionTaken` yalnız `admin-service` üreticisinden kabul edilir. Diğer olay türleri başarıyla yok sayılır (`IGNORED`). `DISMISS` içeriği değiştirmez (yalnız olay kaydedilir). `HIDE` gibi tanınmayan eylem `400`'dür. Karar uygulandığında içerik durumu ve değişmez moderasyon kaydı (karar veren, rolü, gerekçe, `eventId`, `reportId`, zaman; `source=ADMIN_SERVICE`) aynı transaction'da yazılır. `REMOVE` yalnız yayımlanmış içeriği kaldırır ve öne çıkarmayı sona erdirir; `RESTORE` yalnız kaldırılmış içeriği yayına alır.

**Haber yorumu (`NEWS_COMMENT`, 2026-12-20):** `REMOVE` görünür yorumu `REMOVED` yapar (metin saklanır, okuma yollarında gösterilmez) ve `commentCount` bir düşer; `RESTORE` yalnız moderasyonla kaldırılmış yorumu görünür yapar ve sayaç bir artar (yazarın sildiği yorum geri gelmez). Karar `content_comment_moderation_actions` tablosuna yazılır. Yorum kararı `MODERATOR` ya da `ADMIN` ile verilir.

**Raporlara etkisi:** `REMOVE` hedefin açık raporlarını `RESOLVED`, `DISMISS` `DISMISSED` yapar; `RESTORE` raporlara dokunmaz.

**Karar yetkisi matrisi** (içerik türü content-service veritabanından okunur):

| İçerik türü | `moderatorRole=MODERATOR` | `moderatorRole=ADMIN` |
| --- | --- | --- |
| `NEWS`, `USER_CONTENT` | `REMOVE` ve `RESTORE` uygulanır | `REMOVE` ve `RESTORE` uygulanır |
| `ANNOUNCEMENT` (resmî duyuru) | **reddedilir (403)** | `REMOVE` ve `RESTORE` uygulanır |

Yetersiz yetki **reddedilir**: içerik durumu ve moderasyon geçmişi değişmez, olay işlenmiş olarak **kaydedilmez** (aynı `eventId` daha yetkili bir kararla yeniden gönderilebilir). Rol eksik ya da `MODERATOR`/`ADMIN` dışındaysa yük geçersizdir (400). Başarılı bir olay yeniden teslim edilirse `DUPLICATE` döner; ikinci bir durum değişikliği ya da denetim kaydı oluşmaz. Aynı karar yeni bir `eventId` ile gelip durum zaten uygunsa (ör. kaldırılmış içeriğe ikinci `REMOVE`) etkisizdir ve ikinci denetim kaydı yazılmaz; ancak yetki içerik varsa her zaman önce denetlenir.

#### Response — 200
```json
{ "eventId": "UUID", "outcome": "PROCESSED | DUPLICATE | IGNORED" }
```
`PROCESSED`: olay işlendi (içerik yoksa ya da durum karara zaten uygunsa etkisiz; üretici yeniden denemesin diye başarı döner). `DUPLICATE`: aynı `eventId` daha önce işlendi (inbox), hiçbir şey yapılmadı. Olay etkisiyle aynı transaction'da tekilleştirilir; geçersiz olay "işlendi" diye kaydedilmez.

#### Hata Durumları
- 400: Geçersiz zarf/yük, üretici–tür uyuşmazlığı, `targetType` `CONTENT` ya da `NEWS_COMMENT` değil, eksik `moderatorId`/`moderatorRole`/`reason`, `moderatorRole` `MODERATOR`/`ADMIN` değil, gerekçe 1-500 karakter dışı, tanınmayan `action`
- 401: Servis token'ı yok/geçersiz (süre, audience, issuer, `typ`, ömür > 60 sn, `jti`, `sub` biçimi), kullanıcı token'ı
- 403: `events:ingest` kapsamı yok, `sub` ile `producer` uyuşmuyor, tanımsız iç yol; karar yetkisi içerik için yetersiz (`ANNOUNCEMENT` için `MODERATOR` kararı); olay kaydedilmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Admin Service → Content Service (`POST /internal/events`, Auth servis token'ı). Admin tarafı (2026-12-20): `HIDE`→`REMOVE`, `RESTORE`, `DISMISS`; `NEWS`→`CONTENT`; `moderatorRole` Admin denetim kaydından okunur; Content `400/403/422` kalıcı red sayılır ve karar `FAILED` olur (vaka yeni karar alır). Aşağıdaki geçmiş not 2026-12-20 öncesidir: yük biçimi buradaki gibi ortaklaştırılmalıdır (docs/api.md COMMUNITY'deki `ModerationActionTaken` yükünden farkı: hedef `CONTENT`; `moderatorId`, **`moderatorRole`** ve `reason` zorunlu). **Admin-service'te gerekenler:** (1) kararı veren kullanıcının rolünü kendi yetkilendirmesinde doğrulayıp `moderatorRole` olarak yazmak; (2) `ANNOUNCEMENT` kararını yalnız `ADMIN` rolüyle vermek (content bunu ayrıca zorlar, 403 döner); (3) 403/400'ü kalıcı red saymak (yeniden denememek; durumu `PENDING_APPLY` yerine `REJECTED` benzeri bir durumla izlemek); (4) `DUPLICATE`/`PROCESSED` ve etkisiz sonuçları başarı saymak; (5) Auth'ta `admin-service → content-service` çifti için `events:ingest` servis token'ını almak.

#### Test Durumu
UNIT (gerçek RS256 servis token'ı ve yerel JWKS ile güvenlik zinciri, yük ve rol doğrulaması, yetki matrisi) + INTEGRATION (gerçek PostgreSQL: kaldırma/geri alma, duyuru yetkisi, reddedilen kararın içerik/geçmiş/inbox'ta iz bırakmaması ve aynı `eventId`'nin yetkili kararla işlenebilmesi, yeniden teslimde `DUPLICATE` ve ikinci kayıt oluşmaması). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): başka hedefe verilmiş gerçek servis token'ı ve gerçek yönetici kullanıcı token'ı `401`. **Simülasyon:** eksik Auth çifti yalnız o çalıştırmada komut satırı ayarıyla tanımlanıp gerçek Auth'un ürettiği token'la `REMOVE` (`PROCESSED`, içerik misafire `404`, yazar gerekçeyi görür), aynı `eventId` (`DUPLICATE`) ve duyuruya `MODERATOR` kararı (`403`) doğrulandı; olayı admin-service yerine test betiği gönderdi. Gerçek admin-service ve depodaki Auth yapılandırmasıyla teslim (2026-12-20 kodu): DEV'e dağıtıldı; DEV'de yönetici oturumu kullanılamadığı için karar teslimi NOT VERIFIED. `NEWS_COMMENT` ve rapor durumu için otomatik test yazılmadı (NOT IMPLEMENTED); `InboundEventServiceTest` yeni yapıcıya uyarlandı, henüz çalıştırılmadı. `ContentProductDecisionsHttpIntegrationTest`: Auth biçimindeki `AccountStatusChanged` (`BANNED`) olayı `IGNORED` döner; yazarın haberi yayında kalır ve moderasyon kaydı oluşmaz (olayı test gönderir; content Auth'un olay hedefi değildir).

### CONTENT — Hesap Verisi Silme (Internal, Auth → Content)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: auth-service (hesap silme koordinatörü)

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Auth'un servis token'ı (`docs/service-docs/docs-auth/servis-sozlesmeleri.md` §3.1): RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=content-service`, `jti`, `iat`, ömür ≤ 60 sn, `scope=account:erase`, `sub=svc:auth-service` (tam eşleşme) ve `account_id` = yoldaki `{accountId}`. Kullanıcı token'ı ve başka çağıranın servis token'ı kabul edilmez.

#### Path Parameters
- accountId: UUID, zorunlu

#### Response — 204
Gövde yok. Tek transaction'da: yazarın tüm içerikleri (taslak, yayımlanmış, moderatörce kaldırılmış, silme işaretli) ve bağlı kayıtları (çeviri, görsel, kategori bağlantısı, kaynak, moderasyon kaydı) kalıcı silinir. Başkasının içeriğindeki `featured_by`, `removed_by` ve moderasyon `actor_id` referansları nil UUID (`00000000-0000-0000-0000-000000000000`) olur; içerik, öne çıkarma/kaldırma durumu, karar, karar rolü, zaman ve gerekçe korunur (moderasyon geçmişi ucu bu kayıtlarda `actorId` olarak nil UUID döndürür). Hesabın verisi yoksa ve tekrar çağrıda da `204`.

Denetim kaydındaki (`audit_logs`) `actor_id` referansı da nil UUID olur; kayıtlar silinmez (metin ve kişisel veri taşımazlar).

Haber etkileşimleri (V200, 2026-12-19): hesabın başkalarının içeriklerindeki oyları silinir ve sayaçlardan düşülür, yukarı oy bildirim kayıtları silinir; yorumlarının metni temizlenir, yazarı nil UUID olan yer tutucuya dönüşür (başkalarının yanıtları korunur, yorum sayaçları düşer). Bekleyen bildirim olayı bu hesaba yeni bildirim açmaz (notification-service silinmiş hesabı yok sayar). Raporlar (2026-12-20): hesabın raporları silinir; hedef yazarı olduğu raporlarda ve verdiği yorum moderasyon kararlarında kimliği nil UUID olur.

**Resmî duyuru saklama ayarı — KAPALI:** `ltz.content.erasure.retain-official-announcements` (varsayılan `false`). Açıldığında yazarın yayımlanmış ve moderatörce kaldırılmış resmî duyuruları silinmez, `authorId` nil UUID olur; taslaklar ve silme işaretli satırlar yine silinir. Onaylı silme politikasını değiştirdiği için **Auth sahibinin teyidi gelmeden açılmaz** (`docs/service-docs/docs-content/auth-service/talep/req-03.md`). Bugün geçerli davranış: yazarın duyuruları da silinir.

Not: Auth `ADMIN` rolündeki hesabın silinmesine izin vermez (`409 ADMIN_DELETION_FORBIDDEN`); duyuru yazarı için bu uç ancak rol kaldırıldıktan sonra çağrılır.

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Token yok ya da geçersiz (kullanıcı token'ı; yanlış `typ`/`iss`/`aud`; süresi dolmuş; ömür > 60 sn; `jti` ya da `iat` yok; RS256 dışı ya da bilinmeyen anahtar)
- 403: `account:erase` kapsamı yok, `sub` ≠ `svc:auth-service`, `account_id` yok ya da yoldakiyle farklı
- 500: Silme tamamlanamadı; hiçbir değişiklik kalmaz, Auth görevi bekletip yeniden dener

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
auth-service → content-service (`CONTENT_SERVICE_URL`, doğrudan; Auth hedef listesinde `content` tanımlıdır).

#### Test Durumu
UNIT (gerçek RS256 token + yerel JWKS) + INTEGRATION (gerçek PostgreSQL: veri etkisi, anonimleştirme, tekrar çağrı, hata halinde tam geri alma; gerçek HTTP portu). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): gerçek Auth hesap silme akışında (`AUTH_DELETION_GRACE_PERIOD=PT0S`) `content` görevi ilk denemede `CONFIRMED`; yazar silmesinde içerik ve bağlı satırlar kalmadı, başkasının içeriği durdu; moderatör referanslarının anonimleşmesi aynı gerçek akışla doğrulandı (moderasyon kaydı simüle çağrıyla oluşturuldu). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): 45 sn'lik bekleme süresinde User yazar profilini gizledi (`404`) ve haber yayında kaldı; süre sonunda `content` ve `user` görevleri `CONFIRMED`, yazarın içeriği kalmadı. Dağıtılmış dev ortamında doğrulama: NOT VERIFIED (`docs/service-docs/docs-content/auth-service/talep/req-03.md`). `AnnouncementRetentionHttpIntegrationTest` (ayar yalnız testte açık) ve `ContentManagementHttpIntegrationTest` (ayar kapalı: duyurular silinir, denetim aktörü anonimleşir). Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): `ADMIN` hesap Auth tarafından reddedildi (`409`); rol kaldırılıp destek talebi onaylandıktan sonra `content` görevi `CONFIRMED`, ayar kapalıyken duyurular silindi, denetim kayıtları nil aktörle kaldı.

### CONTENT — İçerik Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. **Silme istisnası:** yazar, yönetici rolü olmasa da kendi kampanya haberini silebilir (resmî duyuruda istisna yoktur). Silme politikası (LTZ-NIS-CONT-01 kararı): tek transaction'da (1) `contents` satırına **silme işareti** (`deleted_at`) konur, satır kalır ve hiçbir okuma yolunda (akış, detay, arama, görsel) görünmez; öne çıkarma kaldırılır; (2) metin ve çeviriler (`content_translations`), (3) görsel baytları (`content_images`), (4) kategori bağlantıları ve (5) kaynaklar **kalıcı olarak silinir**; silinen metin için saklama süresi **0 gün**, metinden türeyen parmak izi de nötr değerle değiştirilir. Silinmiş içeriğin görsel adresleri `404` döner. Silme saatlik oluşturma kotasını sıfırlamaz (silinen satırlar sayılmaya devam eder). Yayımlanmış içerik de sahibi tarafından silinebilir. Moderatörce kaldırılmış (`REMOVED`) içerik moderasyon kaydı olarak korunur ve sahibi tarafından silinemez. Hesap silindiğinde kullanıcının tüm içerik kayıtları kalıcı olarak silinir (kaldırılmış olanlar dahil): bkz. "Hesap Verisi Silme".

#### Path Parameters
- contentId: UUID, zorunlu

#### Response — 204
Gövde yok. Aynı içeriği ikinci kez silmek `404` döner.

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriğini silme girişimi; ya da `ADMIN` rolü olmayan birinin resmî duyuruyu silmesi
- 404: İçerik yok, zaten silinmiş ya da başkasının taslağı
- 409: Moderatörce kaldırılmış (`REMOVED`) içerik sahibi tarafından silinemez (moderasyon kaydı olarak korunur)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL: soft delete, metin/görsel/kategori/kaynak silinmesi, silme sonrası akış/detay/görsel erişiminin 404 olması; izole PostgreSQL ile çalıştırıldı ve geçti). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): yayımlanmış haber Gateway üzerinden `204`; sonrasında misafir `404`, akışta yok. `ContentManagementHttpIntegrationTest` (gerçek HTTP portu + PostgreSQL, yerel JWKS): başka yöneticinin duyurusunu yönetme, başkasının haberinde yöneticiye hak verilmemesi ve denetim kaydı.

### CONTENT — Görsel Ekle

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/content/contents/{contentId}/images

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak/yayın kuralı: taslak ve yayımlanmış içeriğe eklenir (`REMOVED`/`ARCHIVED` içeriğe eklenmez). Ayrı media-service yoktur: görsel baytları `content_db` içinde saklanır (community-service ile aynı depolama kararı).

#### Path Parameters
- contentId: UUID, zorunlu

#### Request Body
`multipart/form-data`, tek parça `file`. Sunucu tarafında doğrulanır: dosya adı ve istemcinin bildirdiği `Content-Type` güvenilmez, **içeriğin gerçek biçimine** bakılır; yalnız JPEG ve PNG kabul edilir (SVG, HTML, GIF ve diğer her şey reddedilir); en çok 2 MiB, kenar başına 6000 piksel, toplam 12 milyon piksel (çözmeden önce kontrol edilir); görsel yeniden kodlanır (EXIF/konum ve gömülü yükler atılır); içerik başına en çok 6 görsel; dosya adı saklanmaz.

#### Ek multipart alanları
- altTr, altEn: opsiyonel düz metin, kırpılır, en çok 300 karakter, kontrol karakteri yok; boş değer "yok" sayılır. Sonradan değiştirilemez (görsel silinip yeniden yüklenir).
- JPEG'in EXIF yön bilgisi, metadata atılmadan önce piksellere uygulanır; dönen `width`/`height` düzeltilmiş boyuttur. Aynı anda en çok 2 görsel işlenir.

#### Response — 201
```json
{
  "id": "UUID",
  "contentId": "UUID",
  "mimeType": "image/jpeg | image/png (sunucunun doğruladığı gerçek tür)",
  "sizeBytes": 0,
  "width": 0,
  "height": 0,
  "sortOrder": "0-5 (ilk boş yuva)",
  "contentUrl": "/api/v1/content/contents/{contentId}/images/{imageId}",
  "createdAt": "ISO-8601 UTC"
}
```

#### Hata Durumları
- 400: `file` parçası yok ya da dosya boş
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriğine ekleme girişimi
- 404: İçerik yok/silinmiş ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda; ya da görsel sınırı (6) doldu
- 413: Dosya 2 MiB'tan büyük
- 415: Desteklenmeyen biçim (SVG, HTML, GIF, JPEG/PNG olmayan her şey)
- 422: Bozuk görsel ya da piksel sınırı aşıldı
- 429: Görsel yükleme sınırı (30/saat) aşıldı; `Retry-After`
- 503: Görsel işleme sırası dolu (3 sn içinde yer açılmadı); `Retry-After: 3`
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/images

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (geçersiz/zararlı görsel senaryoları dahil; izole PostgreSQL ile çalıştırıldı ve geçti; 2026-11-06). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): Gateway üzerinden çerez→Bearer + CSRF ile yaklaşık 1,8 MB PNG `201`, 2 MiB üstü dosya `413`. `ImageSanitizerTest` ve `ExifOrientationTest` (sekiz yön değeri; düzeltmeden önce başarısız olduğu görüldü), `ContentSafeguardsHttpIntegrationTest` (alternatif metin, yükleme sınırı). Üçüncü yalıtılmış gerçek servis denemesi (2026-11-30; Auth, Content, Game, Event ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 32/32): yön 6 olan 80×40 fotoğraf 40×80 saklandı, EXIF kalmadı, alternatif metin döndü.

### CONTENT — Görsel Getir

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/content/contents/{contentId}/images/{imageId}

#### Yetkilendirme
Public (misafir dahil) — yalnız **yayımlanmış** içeriğin görseli için. Taslak görseline sahibi (resmî duyuruda her `ADMIN`) erişir; diğer herkes ve misafir için `404`; silinmiş/kaldırılmış içeriğin görseli kimseye verilmez.

#### Path Parameters
- contentId: UUID, zorunlu
- imageId: UUID, zorunlu

#### Response — 200
Görsel baytları (`image/jpeg` ya da `image/png`). Başlıklar: `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Content-Security-Policy: default-src 'none'; sandbox`. Önbellek: tüm görsel yanıtları `Cache-Control: no-store` ile döner (yayımlanmış ve taslak); her istekte bağlı içeriğin hâlâ yayımlanmış ve silinmemiş olduğu yeniden denetlenir, bu yüzden silinen, kaldırılan ya da yayından çekilen içeriğin görseli aynı URL'de hemen `404` döner.

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Gönderilen `Authorization` başlığı geçersiz
- 404: İçerik, görsel ya da erişim yok (silinmiş içeriğin görseli dahil)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/images/{imageId}. Gateway bu GET'i `Authorization` başlığı olmadan geçirir (2026-11-06'da doğrulandı). Yayımlanmış içeriğin görseli `<img>` etiketiyle doğrudan yüklenebilir (kimlik gerekmez); sahibinin taslak görseli için `Authorization: Bearer` gerekir ve tarayıcı `<img>` başlık gönderemediğinden çerezden Bearer'a çeviren Gateway akışı (docs/EKIP_AUTH_GATEWAY_ENTEGRASYON_NOTLARI.md) kullanılır.

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti). Yalıtılmış gerçek servis denemesi (2026-11-29; Auth, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit, dev ortamı ve `.env` kullanılmadan): sahibi taslak görselini Gateway üzerinden çerezle okudu (`200`), misafir `404` aldı.

### CONTENT — Görsel Sil

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/content/contents/{contentId}/images/{imageId}

#### Yetkilendirme
**Yönetebilen:** içeriğin yazarı; resmî duyuruda (`ANNOUNCEMENT`) ayrıca **her `ADMIN`** (taslaklar dahil). Resmî duyuru ve kampanya içeriği yalnız `ADMIN` rolüyle değiştirilir. Başkasının haber ya da kullanıcı içeriğinde yönetici rolü ek hak vermez. Taslak/yayın kuralı: taslak ve yayımlanmış içeriğin görseli silinir. Görsel baytları fiziksel olarak silinir; boşalan sıra numarası sonraki yüklemede yeniden kullanılır.

#### Path Parameters
- contentId: UUID, zorunlu
- imageId: UUID, zorunlu

#### Response — 204
Gövde yok.

#### Hata Durumları
- 400: Geçersiz UUID
- 401: Kimlik yok ya da token geçersiz
- 403: Başkasının yayımlanmış içeriğinin görselini silme girişimi
- 404: İçerik/görsel yok ya da başkasının taslağı
- 409: İçerik düzenlenemez durumda
- 422: Yayımlanmış içeriğin **son** görseli siliniyor ve gövdesi görselsiz yayın kuralını (en az 30 karakter) sağlamıyor (2026-12-19); görsel silinmez, `issues[]` (örn. `tr:BODY_TOO_SHORT`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/content/contents/{contentId}/images/{imageId}

Diğer mikroservisler:
-

#### Test Durumu
UNIT + INTEGRATION (izole PostgreSQL ile çalıştırıldı ve geçti; 2026-11-06). İkinci yalıtılmış gerçek servis denemesi (2026-11-29; Auth, User, Content, Game ve Gateway jar'ları, geçici PostgreSQL ve Mailpit; dev ortamı ve `.env` kullanılmadan; 33/33): taslakta yükleme `201`, silme `204`, detayda görsel kalmadı (Gateway üzerinden).

### CONTENT — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır. Game koordinatörü varsayılan **KAPALI** olduğundan bu uçlar canlı akışta çağrılmaz; gerçek Auth + Game + katılımcılar ortak kabulü ve dağıtım **NOT VERIFIED**.
Sorumlu: Nisa (servis sahibi). Bu katılımcı Hamza tarafından kullanıcının açık talimatıyla eklendi; Nisa'nın gözden geçirmesi bekleniyor.
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=content-service` (tek hedef), `sub=svc:game-service` (tam eşleşme), kısa ömürlü. Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`. Kullanıcı JWT'si, `ADMIN` rolü ve başka servis token'ı erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }`.
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "content-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`; finalize: `state` `COMMITTED | ABORTED` (idempotent, prepare'siz ABORTED tombstone yazar); status: durum, karar sürümü, referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION`
- 401/403: token, subject, audience, tür veya kapsam hatalı
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST`, `GAME_IDENTITY_OPERATION_IN_PROGRESS`, `GAME_IDENTITY_OPERATION_CONFLICT`, `GAME_IDENTITY_DECISION_CONFLICT`
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE`
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → content-service (doğrudan RestClient). Karar kaybolursa zamanlanmış çözücü Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular; karar doğrulanmadan engel kalkmaz.
Sayılan ilişkiler: `contents.game_id` (taslak, yayımlanmış, kaldırılmış, arşivlenmiş ve soft-delete dahil tüm satırlar).
Yazma engeli: oyun bağlama (`ContentMetadataService.linkGame`) aynı transaction içinde advisory kilidiyle denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. Bağlantı kaldırma ve hesap silme engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V198; kullanıcı onaylı numara).
ENV önerisi (onay bekliyor, değer yazılmaz): `AUTH_CONTENT_SERVICE_CLIENT_SECRET`. Tanımsızsa karar sorgusu kapalıdır; engel kendiliğinden kalkmaz (fail-closed), yalnız Game'in finalize çağrısıyla kalkar.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest` (17), `GameIdentityDecisionClientTest` (3), `AuthServiceTokenClientTest`. Modül `-Pci verify` izole PostgreSQL ile geçti (443 test). Gerçek Auth + Game + katılımcı ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.

## EVENT

Sorumlu: Nisa · Gateway: `/api/v1/event/**` · Görevler: EVT-

> **Güncel kapsam (2026-12-01):** mevcut entegrasyonlar ve başlangıç sözleşmesi korunur; takvim, güncelleme, organizatör iptali, katılımcı listesi, geçmiş ve oylama **yalnız yeni uç** olarak eklendi. Ceza (EVT-10/11) ve otomatik durum geçişi (EVT-16) **uygulanmadı** (PLANNED). **2026-12-15:** katılımcı bildirimleri (NOT-EVT-01 hatırlatma, NOT-EVT-02 iptal, NOT-EVT-03 güncelleme) outbox ile Notification'a eklendi; DEV teslimi Auth izni bekliyor ([req-02](service-docs/docs-event/auth-service/talep/req-02.md)). Bkz. [kapsam ve entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md), [hesap silme](service-docs/docs-event/event-service/hesap-silme-entegrasyonu.md).

### EVENT — Etkinlik Oluşturma (EVT-01)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: oluşturma formu `/events/new`)

> İstek, yanıt ve kurallar başlangıç sözleşmesiyle aynıdır.

#### Endpoint
POST /api/v1/event/events

#### Yetkilendirme
Authenticated + rol: `PLAYER`, `MODERATOR` veya `ADMIN` (Auth `roles` claim'i). Karar KD-1 (Nisa, 2026-11-09): kayıtlı oyuncular, moderatörler ve yöneticiler etkinlik oluşturabilir. Auth'ta `PLAYER` temel roldür ve geri alınamaz; pratikte kimliği doğrulanmış her aktif hesap oluşturabilir. `PLAYER` taşımayan ve yalnız `CONTENT_CREATOR`/`GAME_DEVELOPER` gibi rollerle gelen token → 403. Kural tek yerde: `EventRoles`. Bu karar yalnız oluşturmayı kapsar; güncelleme ve iptal yalnız organizatöre aittir (ilgili kayıtlar).
Etkinlik sahibi (`organizerId`) yalnız doğrulanmış token'ın `sub` değerinden atanır; istekteki hiçbir kimlik alanı/başlığı (`X-User-Id`, `X-Role`) kullanılmaz.

#### Request Body
```json
{
  "type": "TOURNAMENT | GAME_NIGHT | COMMUNITY | POLL | OTHER (zorunlu, büyük harf; POLL = oylama)",
  "title": "metin, zorunlu, boş olamaz, en çok 120 karakter, kontrol karakteri içermez",
  "description": "metin, zorunlu, boş olamaz, en çok 4000 karakter, satır sonu/sekme dışında kontrol karakteri içermez",
  "startsAt": "UTC ISO-8601 zaman, zorunlu, şimdiden sonra olmalı (örn. 2026-12-05T18:00:00Z)",
  "endsAt": "UTC ISO-8601 zaman, zorunlu, startsAt'ten sonra olmalı",
  "gameId": "UUID, opsiyonel (EVT-17); verilirse Game Service'te yayında (ACTIVE) bir oyun olmalı",
  "platforms": "opsiyonel dizi, en çok 6 (yinelenenler birleşir): PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | VR (EVT-06); etkinliğin KENDİ platformları, bağlı oyundan türetilmez",
  "capacity": "tam sayı, opsiyonel, 1..100000 (EVT-13); yoksa/null ise kapasite SINIRSIZDIR; 0 ve negatif 400"
}
```
Bilinmeyen alanlar (ör. `organizerId`, `status`) 400 ile reddedilir. Tanımsız veya farklı yazılmış `type` (ör. `poll`, `VOTING`) 400 alır. Türe özel alan/kural henüz yoktur (EVT-02 yalnız türleri tanımlar; turnuva EVT-18, oyun gecesi EVT-19, oy verme EVT-20). 120 / 4000 sınırları ve "başlangıç gelecekte olmalı" şartı gereksinimlerden değil, geliştirici varsayımıdır (karar kaydı VR-1..VR-3).

Örnek:
```json
{
  "type": "GAME_NIGHT",
  "title": "Cuma Oyun Gecesi",
  "description": "Birlikte co-op oynuyoruz.",
  "startsAt": "2026-12-05T18:00:00Z",
  "endsAt": "2026-12-05T21:00:00Z",
  "gameId": "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66",
  "platforms": ["PC", "XBOX"]
}
```

#### Response — 201
```json
{
  "id": "UUID",
  "organizerId": "UUID (token sub)",
  "type": "GAME_NIGHT",
  "gameId": "UUID | null (oyun adı döndürülmez/saklanmaz)",
  "platforms": ["PC", "XBOX"],
  "title": "Cuma Oyun Gecesi",
  "description": "Birlikte co-op oynuyoruz.",
  "startsAt": "2026-12-05T18:00:00Z",
  "endsAt": "2026-12-05T21:00:00Z",
  "status": "PLANNED",
  "createdAt": "2026-11-09T10:00:00Z",
  "updatedAt": "2026-11-09T10:00:00Z",
  "capacity": "int | null (null = sınırsız)",
  "participantCount": 0,
  "remainingCapacity": "int | null (kapasite yoksa null)",
  "viewerParticipation": null,
  "joinable": false
}
```
Yeni etkinliğin organizatörü kendi etkinliğine katılamaz; bu yüzden oluşturma yanıtında `joinable` her zaman `false`'tur.

#### Hata Durumları
- 400: Zorunlu alan eksik/boş, uzunluk veya karakter kuralı ihlali, tanımsız/çok fazla `platforms` değeri, geçersiz `type`/tarih biçimi, bilinmeyen alan; `startsAt` geçmişte (`reason: STARTS_IN_THE_PAST`) veya `endsAt` ≤ `startsAt` (`reason: ENDS_NOT_AFTER_START`)
- 401: Token yok/geçersiz/süresi dolmuş (imza, `iss`, `aud`, `typ=at+jwt` doğrulaması)
- 403: Token'da `PLAYER`, `MODERATOR` veya `ADMIN` rolü yok
- 422: `gameId` Game Service'te yok veya yayında değil (EVT-17)
- 503: Veritabanı veya (gameId verildiyse) Game Service geçici olarak erişilemiyor; etkinlik kaydedilmez, "oyun yok" gibi gösterilmez
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events

Diğer mikroservisler:
Auth Service JWKS (`GET /api/v1/auth/.well-known/jwks.json`) ile token doğrulama (Spring `JwtDecoder`; mevcut `AUTH_SERVICE_URL`, `JWT_ISSUER`, `JWT_AUDIENCE`, yeni ENV yok). `gameId` verilirse Game Service'in herkese açık `POST /api/v1/game/games/batch` ucu RestClient ile çağrılır (servis kimliği/secret gerekmez; `GAME_SERVICE_URL` mevcut). Outbox olayı yoktur. Tanımsız her yol kapalıdır; `/internal/**` yalnız Auth servis token'ıyla hesap silme ucuna açıktır (bkz. "Hesap Silme Hedefi").

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Detayı (EVT-03)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detay `/events/[eventId]` ve düzenleme formu `/events/[eventId]/edit`), Recommendation (REC-15, liste ucu); **content-service** (resmî duyuruyu etkinliğe bağlarken, çağıran yöneticinin kendi token'ıyla; yalnız `id`, `status`, `endsAt` okunur, `404` "etkinlik yok" sayılır. Bu alanların adı ve anlamı kırıcı biçimde değiştirilirse content etkilenir)

> Yanıt alanları başlangıç sözleşmesiyle aynıdır. `status` zaman geçince kendiliğinden değişmez (EVT-16 uygulanmadı). Content bu uçtan yalnız `id`, `status`, `endsAt` okur.

#### Endpoint
GET /api/v1/event/events/{eventId}

#### Yetkilendirme
Authenticated. Geçerli bir kullanıcı token'ı yeterlidir; oluşturma rolü (`PLAYER`/`MODERATOR`/`ADMIN`) aranmaz. Karar KD-4 (Nisa, 2026-11-09): etkinlik detayını şimdilik **yalnız giriş yapan kullanıcılar** görür; **misafir 401 alır**. Görünürlük alanı yoktur: kimliği doğrulanmış her kullanıcı her etkinliği görür.

#### Path Parameters
- eventId: UUID, zorunlu

#### Response — 200
```json
{
  "id": "UUID",
  "organizerId": "UUID (etkinliği oluşturan hesap)",
  "type": "TOURNAMENT | GAME_NIGHT | COMMUNITY | POLL | OTHER",
  "gameId": "UUID | null (oyun adı döndürülmez; ad için Game Service)",
  "platforms": ["PC", "XBOX"],
  "title": "Cuma Oyun Gecesi",
  "description": "Birlikte co-op oynuyoruz.",
  "startsAt": "2026-12-05T18:00:00Z",
  "endsAt": "2026-12-05T21:00:00Z",
  "status": "PLANNED | ACTIVE | COMPLETED | CANCELLED",
  "createdAt": "2026-11-09T10:00:00Z",
  "updatedAt": "2026-11-09T10:00:00Z",
  "capacity": "int | null (null = sınırsız)",
  "participantCount": 3,
  "remainingCapacity": "int | null (kapasite yoksa null; dolu ise 0)",
  "viewerParticipation": "ACTIVE | ATTENDED | null (çağıran kullanıcının KENDİ güncel katılımı; yoksa null)",
  "joinable": true
}
```
İptal edilmiş (`CANCELLED`) ve tamamlanmış etkinlikler de döner; durum `status` alanındadır. Yanıt `Cache-Control: private` taşır (kullanıcıya özel alanlar).

`joinable` = çağıranın aktif katılımı yok **ve** etkinlik açık (`PLANNED`/`ACTIVE` ve bitmemiş) **ve** dolu değil **ve** çağıran organizatör değil. Katılım sınırsız kapasitede `participantCount` yine sayılır.

`organizerId`, düzenleyicinin hesabı silinmişse `null` olur; bu durumda `title` ve `description` sabit metindir. İstemci `null`'a dayanıklı olmalıdır.

Katılım bilgileri (kapasite, katılımcı sayısı, kalan kontenjan, kullanıcının katılım durumu, `joinable`) EVT-13/EVT-08 ile eklendi; değerler gerçek veridir (`events.participant_count` ve `event_participations`). Katılım cezası (EVT-10/11) yoktur.

#### Hata Durumları
- 400: `eventId` geçerli bir UUID değil
- 401: Token yok/geçersiz/süresi dolmuş
- 404: Bu kimlikle etkinlik yok
- 503: Veritabanı geçici olarak erişilemiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events/{eventId}

Diğer mikroservisler:
Auth Service JWKS ile token doğrulama. Organizatör adı için istemci, `organizerId` ile User Service'ten profil bilgisi isteyebilir (bu serviste çağrı yoktur).

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL + yalıtılmış gerçek content-service ile. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Listesi (EVT-04)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: etkinlik listesi `/events`)

> Sözleşme başlangıçtakiyle aynıdır. Recommendation (REC-15) bu ucu değiştirilmeden kullanır.

#### Endpoint
GET /api/v1/event/events

#### Yetkilendirme
Authenticated (KD-4: yalnız giriş yapan kullanıcılar; misafir 401). Oluşturma rolü aranmaz.

#### Query Parameters
- page: int, opsiyonel, varsayılan 0, 0–1000
- size: int, opsiyonel, varsayılan 20, 1–50

- q: string, opsiyonel, en çok 100 karakter, kontrol karakteri yok — başlığa göre arama (EVT-05; ayrıntı aşağıdaki EVT-05 kaydında)

- type, gameId, from, to: filtreler (EVT-06; ayrıntı aşağıdaki EVT-06 kaydında)

Sıralama seçeneği yoktur; sıralama sabit: başlangıç zamanı artan, eşitlikte kimlik.

#### Davranış
Bir etkinlik, **bitiş zamanı şimdiden sonra** (`endsAt > şimdi`) ve durumu `PLANNED` veya `ACTIVE` ise listelenir: başlamamış olanlar *yaklaşan*, başlamış ve sürenler *mevcut*dir. `CANCELLED` ve `COMPLETED` etkinlikler ve süresi geçmiş etkinlikler listelenmez.

#### Response — 200
```json
{
  "items": [
    {
      "id": "UUID",
      "organizerId": "UUID",
      "type": "TOURNAMENT | GAME_NIGHT | COMMUNITY | POLL | OTHER",
      "gameId": "UUID | null (oyun adı döndürülmez; ad için Game Service)",
      "platforms": ["PC", "XBOX"],
      "title": "Cuma Oyun Gecesi",
      "startsAt": "2026-12-05T18:00:00Z",
      "endsAt": "2026-12-05T21:00:00Z",
      "status": "PLANNED | ACTIVE",
      "capacity": "int | null (null = sınırsız)",
      "participantCount": 3,
      "remainingCapacity": "int | null",
      "viewerParticipation": "ACTIVE | ATTENDED | null",
      "joinable": true
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1,
  "hasNext": false
}
```
Liste öğesinde açıklama yoktur (ayrıntı için `GET /api/v1/event/events/{eventId}`). Katılım alanları detaydakiyle aynı anlamdadır; kullanıcının katılım durumu sayfa için **tek toplu sorguyla** okunur (N+1 yok). Yanıt `Cache-Control: private` taşır. `organizerId` KD-3 (hesap silme) sonrası `null` olabilir; istemci buna dayanıklı olmalıdır. Recommendation (REC-15) uygunluğu için `joinable` alanını kullanır.

#### Hata Durumları
- 400: `page` veya `size` sayı değil ya da sınır dışı
- 401: Token yok/geçersiz/süresi dolmuş
- 503: Veritabanı geçici olarak erişilemiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events

Diğer mikroservisler:
Auth Service JWKS ile token doğrulama. `q` verilmezse başka servis çağrısı yoktur; `q` ile arama yapılırsa Game Service çağrısı için EVT-05 kaydına bakın.

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL + yalıtılmış gerçek recommendation-service ile. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Arama (EVT-05)

Durum: IMPLEMENTED (KISMEN KARŞILANDI — Game arama sınırları sürüyor)
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: liste araması `/events?q=`)

> Arama sözleşmesi başlangıçtakiyle aynıdır (KD-5/B). Sınırlar: yalnız önek, yalnız ana oyun, en çok 1000 eşleşme. Ayrıca yetişkin oyuna bağlı etkinlik oyun adıyla bulunamaz: Event aramayı token'sız yapar ve Game bu aramada yetişkin oyunları gizler; toplu doğrulama ise bağlamaya izin verir. Bu sınırlar teslimde bilinen eksikliktir ([req-01](service-docs/docs-event/game-service/talep/req-01.md)).

#### Endpoint
GET /api/v1/event/events?q={metin}

(EVT-04 liste ucunun isteğe bağlı parametresidir; ayrı bir arama ucu yoktur.)

#### Yetkilendirme
Authenticated (KD-4: yalnız giriş yapan kullanıcılar; misafir 401).

#### Query Parameters
- q: string, opsiyonel, en çok 100 karakter, kontrol karakteri (NUL dahil) içeremez; kırpılır, boşsa arama yapılmaz
- page: int, opsiyonel, varsayılan 0, 0–1000
- size: int, opsiyonel, varsayılan 20, 1–50

#### Davranış
Bir etkinlik, liste kapsamında (`endsAt > şimdi`, durum `PLANNED`/`ACTIVE`) ve şunlardan biri doğruysa döner: (a) **başlığı** `q`'yu büyük/küçük harf duyarsız **içeriyorsa** (Türkçe/Unicode dahil; `%`, `_`, `!` düz metin) **veya** (b) ilişkili oyunun **adı `q` ile başlıyorsa**: oyun adı Event DB'sinde saklanmaz; Game Service `GET /api/v1/game/games/search` ile (tüm sayfalar, sayfa başına 100) bulunan `gameId`'lerle `game_id` eşleştirilir. Her etkinlik **bir kez** döner. Açıklama aranmaz. Sıra ve sayfalama EVT-04 ile aynıdır. Arama, EVT-06 filtreleriyle (`type`, `gameId`, `from`/`to`) VE ile birleşir. Listelenen kapsamda oyuna bağlı hiç etkinlik yoksa Game Service çağrılmaz.

**Bilinen sınırlar (Game sözleşmesinden):** oyun adı eşleşmesi *önek* tabanlıdır (kelime ortası eşleşmez); yalnız **ana oyun** adları aranır (DLC'ye bağlı etkinlik oyun adıyla bulunamaz); `q` 1000'den fazla oyunla eşleşirse **422** döner (sonuç kırpılmaz).

#### Response — 200
EVT-04 liste yanıtıyla aynıdır (`items`, `page`, `size`, `totalItems`, `totalPages`, `hasNext`; öğeler özet, `gameId` dahil). Eşleşme yoksa `items` boş döner.

#### Hata Durumları
- 400: `q` 100 karakteri aşıyor veya kontrol karakteri içeriyor; `page`/`size` geçersiz
- 401: Token yok/geçersiz/süresi dolmuş
- 422: `q` Game Service'te 1000'den fazla oyunla eşleşiyor (`code: GAME_SEARCH_TOO_BROAD`); metni uzatın
- 503: Veritabanı veya Game Service geçici olarak erişilemiyor / Game yanıtı geçersiz (sonuç kırpılmaz, "bulunamadı" gibi gösterilmez)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events?q=

Diğer mikroservisler:
Game Service'in herkese açık `GET /api/v1/game/games/search` ucu RestClient ile (yalnızca oyuna bağlı açık etkinlik varken ve `q` verildiğinde; DB transaction'ı dışında). Servis kimliği/secret ve yeni ENV gerekmez (`GAME_SERVICE_URL` mevcut). Sınır `ltz.event.game-search.max-games` (varsayılan 1000).

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL + yalıtılmış gerçek game-service ile. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Filtreleme (EVT-06)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: liste ve takvim filtreleri)

> Platform etkinliğin kendi alanıdır (KD-6/A; sözlük KD-6a).

#### Endpoint
GET /api/v1/event/events?type=&platform=&gameId=&from=&to=

(EVT-04 liste ucunun isteğe bağlı parametreleridir; ayrı bir filtre ucu yoktur.)

#### Yetkilendirme
Authenticated (KD-4: yalnız giriş yapan kullanıcılar; misafir 401).

#### Query Parameters
- type: `TOURNAMENT | GAME_NIGHT | COMMUNITY | POLL | OTHER`, opsiyonel, tekrarlanabilir (`type=A&type=B`) veya virgüllü (`type=A,B`), en çok 5 değer; kümeden biri (VEYA)
- platform: `PC | PLAYSTATION | XBOX | NINTENDO_SWITCH | MOBILE | VR`, opsiyonel, tekrarlanabilir veya virgüllü, en çok 6 değer; etkinliğin **kendi** platformlarından en az biri verilenlerden biriyse eşleşir (VEYA). **Platformu belirtilmemiş etkinlikler platform filtresiyle eşleşmez.** Platform belirtilmezse filtre yoktur ve platformsuz etkinlikler de listelenir.
- gameId: UUID, opsiyonel; etkinliğin bağlı olduğu oyun (oyunun varlığı denetlenmez)
- from: UTC ISO-8601 an, opsiyonel; to: UTC ISO-8601 an, opsiyonel — etkinlik süresi `[from, to)` ile kesişiyorsa döner (`startsAt < to` ve `endsAt > from`); ikisi verilirse `to > from`; değerler 1970–9999 arası
- q, page, size: EVT-04/EVT-05 kayıtlarındaki gibi

#### Davranış
Tüm filtreler birbirine ve `q` aramasına **VE** ile bağlanır; liste kapsamı (`endsAt > şimdi`, `PLANNED`/`ACTIVE`) her zaman uygulanır (geçmiş bir `from`, bitmiş/tamamlanmış etkinlikleri geri getirmez). Sıra sabit (başlangıç artan, kimlik); `totalItems` filtrelenmiş sayıdır; birden çok platformu eşleşen etkinlik **bir kez** döner. Eski etkinliklere platform atanmamıştır (platformu belirtilmemiş sayılırlar). Yalnız filtre kullanan istek başka servisi çağırmaz.

#### Response — 200
EVT-04 liste yanıtıyla aynıdır; öğelerde `platforms` (enum sırasında dizi, belirtilmemişse `[]`) bulunur. Eşleşme yoksa `items` boş döner.

#### Hata Durumları
- 400: `type`/`platform` tanımsız veya çok fazla (ör. `platform=PS5`, `platform=pc`), `gameId` UUID değil, `from`/`to` geçerli UTC an değil veya aralık dışı, `to <= from`; `q`/`page`/`size` geçersiz (`ProblemDetail`)
- 401: Token yok/geçersiz/süresi dolmuş
- 503 / 422: yalnız `q` ile oyun adı araması yapılırken (bkz. EVT-05)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events?type=&platform=&gameId=&from=&to=

Diğer mikroservisler:
Yok (filtreler Event DB'sinde çalışır; platform Game'den okunmaz/türetilmez).

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik–Oyun Bağlantısı (EVT-17)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: oluşturma/düzenleme formundaki oyun seçici)

> Bağlantı oluşturmada kurulur; organizatör başlamadan önce güncellemeyle (EVT-14) değiştirebilir ya da kaldırabilir.

#### Endpoint
POST /api/v1/event/events (alan: `gameId`)

#### Yetkilendirme
EVT-01 ile aynı (`PLAYER`, `MODERATOR` veya `ADMIN`).

#### Davranış
`gameId` verilirse Event Service, Game Service'in herkese açık `POST /api/v1/game/games/batch` ucuyla oyunun yayında (ACTIVE, ana oyun veya DLC) olduğunu doğrular; yoksa **422**, Game Service erişilemezse **503** (kayıt yapılmaz). Yalnız `gameId` saklanır (`events.game_id`, REF, FK yok); **oyun adı kopyalanmaz**. Zaman kuralları Game çağrısından önce denetlenir.

#### Hata Durumları
- 422: `gameId` Game Service'te yok veya yayında değil
- 503: Game Service geçici olarak erişilemiyor veya geçersiz yanıt verdi
- (diğerleri EVT-01 kaydında)

#### Bağlantı
Diğer mikroservisler:
Game Service `POST /api/v1/game/games/batch` (RestClient, herkese açık). Servis kimliği/secret gerekmez.

#### Test Durumu
UNIT + gerçek PostgreSQL + yalıtılmış gerçek game-service ile. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinliğe Katılma (EVT-08)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detaydaki Katıl düğmesi)

> Katılma kuralları başlangıçtakiyle aynıdır (süren etkinliğe katılınabilir; ayrılan yeniden katılabilir). Ceza (EVT-10/11) yoktur. Eklenen tek şey `409` yanıtında `reason` ile aynı değeri taşıyan `code` alanıdır.

#### Endpoint
POST /api/v1/event/events/{eventId}/participations

#### Yetkilendirme
Authenticated (kullanıcı token'ı). Katılımcı yalnız token `sub`'ından alınır; istekte kimlik alanı yoktur. Gövde yoktur.

#### Path Parameters
- eventId: UUID, zorunlu

#### Davranış
Katılım tek transaction'da kaydedilir; kontenjan tek bir koşullu `UPDATE` ile ayrılır (`participant_count < capacity`), bu yüzden eşzamanlı isteklerde kapasite aşılmaz (DB `CHECK` de korur). Aynı kullanıcı aynı etkinliğe ikinci kez katılamaz (kısmi UNIQUE indeks; yarış durumunda da `ALREADY_JOINED`).

#### Response — 201
```json
{
  "id": "UUID",
  "eventId": "UUID",
  "status": "ACTIVE",
  "joinedAt": "2026-11-18T10:00:00Z",
  "cancelledAt": null
}
```

#### Hata Durumları
- 400: `eventId` geçerli UUID değil
- 401: Token yok/geçersiz
- 404: Etkinlik yok
- 409 (`reason` ve aynı değerle `code`): `ALREADY_JOINED`, `EVENT_NOT_OPEN` (iptal/tamamlanmış/bitmiş), `EVENT_FULL`, `ORGANIZER_CANNOT_JOIN`
- 503: Veritabanı geçici olarak erişilemiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events/{eventId}/participations

Diğer mikroservisler:
Yok. Outbox olayı yoktur.

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL (eşzamanlı kapasite; silme, iptal ve güncellemeyle birlikte) + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Katılımdan Ayrılma (EVT-09)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detaydaki "Kaydımı iptal et" (onaylı))

> Yalnız kullanıcının **kendi** katılımını iptal eder; yasak/ceza yoktur. Süren etkinlikten ayrılınabilir. **Hata düzeltmesi:** bitmiş etkinlikten artık ayrılınamaz.

#### Endpoint
DELETE /api/v1/event/events/{eventId}/participations/me

#### Yetkilendirme
Authenticated. Yalnız çağıranın kendi `ACTIVE` katılımı etkilenir (başka kullanıcının kaydı adreslenemez; IDOR yok).

#### Path Parameters
- eventId: UUID, zorunlu

#### Response — 200
`ParticipationResponse` (`status: CANCELLED_BY_USER`, `cancelledAt` dolu). Kontenjan tek `UPDATE` ile geri verilir (`participant_count` 0'ın altına inmez).

#### Hata Durumları
- 400: `eventId` geçerli UUID değil
- 401: Token yok/geçersiz
- 404: Kullanıcının bu etkinlikte aktif katılımı yok
- 409 (`reason`/`code`: `EVENT_NOT_OPEN`): etkinlik bitmiş; kayıt değişmez
- 503: Veritabanı geçici olarak erişilemiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/event/events/{eventId}/participations/me

Diğer mikroservisler:
Yok.

#### Test Durumu
UNIT + SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Hesap Silme Hedefi (KD-3, internal)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Auth Service

> Gateway'de **route edilmez**. Auth'un hesap silme akışındaki Event hedefidir; Auth tarafı hazırdır. Anonim saklama biçimi Auth sahibine ayrıca teyit ettirilmedi.

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Servis token'ı: `typ=svc+jwt`, `aud=event-service`, `sub=svc:auth-service`, `scope` ⊇ `account:erase`, `account_id` = path'teki `accountId`, `jti` zorunlu, ömür ≤ 60 sn. Kullanıcı token'ı 401; kapsam/sub/`account_id` uyuşmazlığı 403; tanımsız her `/internal/**` yolu 403.

#### Path Parameters
- accountId: UUID, zorunlu

#### Davranış
İdempotent, tek transaction. Hesabın düzenlediği **bitmemiş** açık etkinliklerin katılımları `CANCELLED_BY_EVENT` olur ve etkinlikler iptal edilir; **bitmiş etkinlikler iptal edilmez**, katılımları korunur. Hesabın tüm etkinliklerinde başlık ve açıklama sabit metne döner, `organizer_id` `NULL` olur; oylama soru ve seçenekleri de sabit metne döner. Hesabın oyları ve katılım satırları silinir, kontenjanı geri verilir. Veri yoksa ve ikinci çağrıda da 204.

#### Response — 204
Gövde yok.

#### Hata Durumları
- 400: `accountId` UUID değil
- 401: Token yok/geçersiz (kullanıcı token'ı dahil)
- 403: Kapsam yok; `sub` ≠ `svc:auth-service`; `account_id` ≠ path
- 503: Veritabanı geçici olarak erişilemiyor
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
Yok (internal).

Diğer mikroservisler:
Auth Service (çağıran). Token'lar Auth JWKS ile doğrulanır.

#### Test Durumu
SLICE + gerçek PostgreSQL (bitmiş etkinlik, anonimleştirme, eşzamanlı katılım ve ayrılma) + yalıtılmış gerçek Auth silme koordinatörü ile. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Takvimi (EVT-07)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: takvim `/events/calendar`)

#### Endpoint
GET /api/v1/event/events/calendar

#### Yetkilendirme
Authenticated.

#### Query Parameters
- from, to: UTC ISO-8601, zorunlu; `to > from`, aralık en çok 62 gün
- type, platform, gameId: EVT-06 ile aynı

#### Response — 200
`{ "from": "…", "to": "…", "items": [ …liste öğesiyle aynı biçim… ] }`. Aralıkla kesişen yaklaşan ve süren etkinliklerin tamamı, başlangıca göre; sayfalanmaz.

#### Hata Durumları
- 400: parametre eksik/geçersiz ya da aralık kuralı
- 401: token yok/geçersiz
- 422 (`code: CALENDAR_TOO_BUSY`): 200'den fazla etkinlik; sonuç kırpılmaz

#### Bağlantı
Frontend: API Gateway üzerinden aynı yol. Diğer mikroservisler: yok.

#### Test Durumu
SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik Güncelleme (EVT-14)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: düzenleme formu `/events/[eventId]/edit`)

> Gerçek bir alan değiştiyse geçerli katılımcılara tek bir `EventUpdated` bildirimi, aynı transaction'da outbox'a yazılır (NOT-EVT-03; bkz. "Giden olaylar").

#### Endpoint
PUT /api/v1/event/events/{eventId}

#### Yetkilendirme
Authenticated; yalnız organizatör (başkası, `ADMIN` dahil, 403). Yalnız etkinlik başlamadan önce.

#### Path Parameters
- eventId: UUID, zorunlu

#### Request Body
Tam yerine koyma: `title`, `description`, `startsAt`, `endsAt` zorunlu; `gameId`, `platforms`, `capacity` verilmezse kaldırılır. Alan kuralları oluşturmayla aynıdır. `type`, `organizerId`, `status` ve bilinmeyen alanlar 400.

#### Response — 200
Etkinlik detayıyla aynı biçim.

#### Hata Durumları
- 400: alan kuralı; zaman kuralı (`reason`)
- 401, 403, 404
- 409 (`reason`/`code`): `EVENT_ALREADY_STARTED`, `EVENT_ENDED`, `EVENT_CANCELLED`, `CAPACITY_BELOW_PARTICIPANTS`; `GAME_IDENTITY_OPERATION_IN_PROGRESS` (GAME-26: yeni `gameId` için açık kimlik operasyonu; oyun değişmiyor ya da kaldırılıyorsa engellenmez)
- 422: yeni `gameId` yayında değil
- 503: veritabanı ya da Game Service erişilemiyor; `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (oyun kilidi zamanında alınamadı; güvenle yeniden denenebilir)

#### Bağlantı
Frontend: API Gateway üzerinden aynı yol. Diğer mikroservisler: yeni `gameId` için Game `POST /api/v1/game/games/batch`; değişiklikte outbox → Notification `EventUpdated`.

#### Test Durumu
SLICE + gerçek PostgreSQL (eşzamanlı katılımla kapasite dahil) + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Etkinlik İptali (EVT-15)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detaydaki düzenleyici "Etkinliği iptal et" (onaylı)); durum değişikliğini mevcut detay ve liste uçları gösterir

> Yönetici/moderatör iptali ortak Admin aşamasındadır. İptal anındaki geçerli katılımcılara `EventCancelled` bildirimi aynı transaction'da outbox'a yazılır (NOT-EVT-02; bkz. "Giden olaylar").

#### Endpoint
POST /api/v1/event/events/{eventId}/cancel

#### Yetkilendirme
Authenticated; yalnız organizatör.

#### Path Parameters
- eventId: UUID, zorunlu

#### Response — 200
Etkinlik detayıyla aynı biçim, `status: CANCELLED`. Geçerli katılımlar `CANCELLED_BY_EVENT` olur ve sayaç sıfırlanır (hesap silmenin ürettiği durumun aynısı). Tekrar istek aynı yanıtı verir. İptal geri alınamaz.

#### Hata Durumları
- 401, 403, 404
- 409 (`reason`/`code`: `EVENT_ENDED`): etkinlik bitmiş
- 503

#### Bağlantı
Frontend: API Gateway üzerinden aynı yol. Diğer mikroservisler: outbox → Notification `EventCancelled`.

#### Test Durumu
SLICE + gerçek PostgreSQL (eşzamanlı katılma ve ayrılmayla) + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Katılımcı Listesi (EVT-12)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detaydaki katılımcı bölümü)

#### Endpoint
GET /api/v1/event/events/{eventId}/participants

#### Yetkilendirme
Authenticated; organizatör, etkinliğin geçerli kaydı olanlar, `MODERATOR`, `ADMIN`. Diğerleri 403.

#### Query Parameters
- page (0–1000, varsayılan 0), size (1–50, varsayılan 20)

#### Response — 200
`{ "items": [ { "userId": "UUID", "joinedAt": "…" } ], "page", "size", "totalItems", "totalPages", "hasNext" }`. Ad ve avatar istemci tarafından User `POST /api/v1/user/profiles/batch` ile alınır. `Cache-Control: no-store, private`.

#### Hata Durumları
- 400, 401, 403, 404, 503

#### Bağlantı
Frontend: API Gateway üzerinden aynı yol. Diğer mikroservisler: Event, User'ı çağırmaz.

#### Test Durumu
SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis (kimlikler User toplu ucunda çözüldü). Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Katılım Geçmişi (EVT-23)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: katılımlarım `/events/mine`)

#### Endpoint
GET /api/v1/event/me/participations

#### Yetkilendirme
Authenticated; yalnız isteği yapanın kendi kayıtları.

#### Query Parameters
- eventState: `ALL` (varsayılan; süren etkinlikler dahil hepsi), `UPCOMING` (`PLANNED` ve henüz başlamamış), `COMPLETED` (iptal edilmemiş; `COMPLETED` ya da bitiş zamanı gelmiş), `CANCELLED` (etkinliğin kendisi iptal; kullanıcının kendi kaydını iptal etmesi bu filtreyi belirlemez)
- page, size

#### Response — 200
`{ "items": [ { "participationId", "status", "joinedAt", "cancelledAt", "event": …liste öğesi… } ], sayfalama alanları }`. `status` **kayıt** durumudur, doğrulanmış fiilî katılım değildir. `eventState` etkinliğin zamana göre türetilen durumuna göredir (`Event.statusAt` ile aynı kural): başlamış ama bitmemiş (süren) etkinlik yalnız `ALL` içinde görünür (2026-12-15: önceden `UPCOMING` içinde de dönüyordu). `event.status` saklanan değerdir ve otomatik geçişler (EVT-16) olmadığından başlayınca/bitince `PLANNED` kalır; `totalItems` aynı filtreyle sayılır. Ayrılıp yeniden katılan kullanıcıda aynı etkinlik birden çok kayıtla görünür.

#### Hata Durumları
- 400, 401, 503

#### Bağlantı
Frontend: API Gateway üzerinden aynı yol. Diğer mikroservisler: yok.

#### Test Durumu
SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11). Süren etkinliğin filtre dağılımı ve `totalItems`: `EventAddedFeaturesIntegrationTest.historyListsOnlyTheViewersRecordsByEventTiming` (2026-12-15).

### EVENT — Topluluk Oylaması (EVT-20)

Durum: IMPLEMENTED
Sorumlu: Nisa
Tüketici servisler: Frontend (`features/event`: detaydaki oylama bölümü (oluşturma, oy verme, sonuç))

#### Endpoint
- GET /api/v1/event/events/{eventId}/poll
- PUT /api/v1/event/events/{eventId}/poll
- PUT /api/v1/event/events/{eventId}/poll/vote

#### Yetkilendirme
Authenticated. Oylamayı yalnız organizatör yazar; her kullanıcı oy verebilir.

#### Path Parameters
- eventId: UUID, zorunlu

#### Request Body
- Oylama: `{ "question": "en çok 200", "options": ["2–10 seçenek, her biri en çok 100, birbirinden farklı"] }`
- Oy: `{ "optionId": "UUID" }`

#### Response — 200
`{ "eventId", "question", "options": [ { "id", "label" } ], "myVoteOptionId", "votingOpen", "results": null | { "totalVotes", "options": [ { "optionId", "votes" } ] } }`. Yalnız `POLL` türündeki etkinlikte. İlk oydan sonra oylama değiştirilemez. Oy yalnız etkinlik sürerken (`startsAt ≤ şimdi < endsAt`) verilir ve bitene kadar değiştirilebilir. Sonuçlar yalnız bitince görünür; kimin ne oy verdiği dönmez.

#### Hata Durumları
- 400, 401, 403 (organizatör değil), 404 (etkinlik ya da oylama yok)
- 409 (`reason`/`code`): `NOT_A_POLL_EVENT`, `POLL_LOCKED`, `VOTING_NOT_OPEN`, `EVENT_CANCELLED`, `EVENT_ENDED`
- 422 (`code`): `POLL_OPTIONS_NOT_UNIQUE`, `INVALID_POLL_OPTION`
- 503

#### Bağlantı
Frontend: API Gateway üzerinden aynı yollar. Diğer mikroservisler: yok.

#### Test Durumu
SLICE + gerçek PostgreSQL + yalıtılmış gerçek servis. Doğrulama ve sonuçlar: [entegrasyon raporu](service-docs/docs-event/event-service/evt-entegrasyon-raporu-2026-12-01.md) §4 (2026-12-11).

### EVENT — Internal: oyun kimliği operasyonu hazırlama / bitirme / durum (GAME-26)

Durum: IMPLEMENTED — kod ve izole PostgreSQL testleri hazır; gerçek çok servisli koşu `ops/game26-integration.mjs` ile yapılır. Game koordinatörü varsayılan **KAPALI** olduğundan (`ltz.game.identity.coordination.enabled=false`) bu uçlar canlı akışta çağrılmaz; paylaşılan DEV etkinleştirmesi ayrı onaya bağlıdır ve **NOT VERIFIED**. event-service sahibinin (insan) incelemesi BEKLİYOR; bu kayıt Hamza tarafından, kullanıcının açık yetkisiyle yazıldı.
Sorumlu: Nisa (servis sahibi); GAME-26 katılımcı kodu Hamza tarafından yazıldı
Tüketici servisler: game-service (koordinatör)

#### Endpoint
POST /internal/v1/game-identity/operations/{operationId}/prepare
POST /internal/v1/game-identity/operations/{operationId}/finalize
GET /internal/v1/game-identity/operations/{operationId}

#### Yetkilendirme
Internal; Gateway'de route edilmez. Yalnız Game'in servis token'ı: RS256/JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud=event-service` (tek hedef; çoklu alıcılı token reddedilir), `jti`, `iat`, ömür ≤ 60 sn, `sub=svc:game-service` (tam eşleşme). Kapsam uç başınadır: `game-identity:prepare`, `game-identity:finalize`, `game-identity:read`; bir uç başka ucun kapsamını kabul etmez. Kullanıcı JWT'si, `ADMIN` rolü, başka servis token'ı ve `scp` yedeği erişim vermez.

#### Path Parameters
- operationId: UUID, zorunlu (Game üretir; tüm denemelerde aynıdır).

#### Request Body
prepare: `{ "contractVersion": 1, "kind": "REASSIGN | SPLIT", "sourceGameId": "uuid", "targetGameId": "uuid" }` (kaynak ≠ hedef; bilinmeyen alan reddedilir).
finalize: aynı gövde + `"decision": "COMMITTED | ABORTED"`, `"decisionVersion": ≥ 1`.
status: gövde yok.

#### Response — 200
prepare: `{ "contractVersion": 1, "operationId": "uuid", "participant": "event-service", "state": "PREPARED", "references": [ { "gameId": "uuid", "count": 0 }, { "gameId": "uuid", "count": 0 } ] }`. Aynı operationId + aynı gövde aynı sonucu verir.
finalize: `{ ..., "state": "COMMITTED | ABORTED" }`; aynı karar tekrarında 200 (idempotent). ABORTED, prepare hiç gelmemiş olsa da kabul edilir ve terminal kayıt (tombstone) yazar; gecikmiş prepare sonradan engel koyamaz.
status: operasyon durumu, karar sürümü ve kaydedilmiş referans sayıları.

#### Hata Durumları
- 400: `INVALID_GAME_IDENTITY_OPERATION` (UUID/gövde/contractVersion/kind geçersiz)
- 401: eksik, geçersiz ya da süresi geçmiş token
- 403: yanlış subject/kapsam
- 404: `GAME_IDENTITY_OPERATION_NOT_FOUND` (yalnız status)
- 409: `GAME_REFERENCES_EXIST` (REJECTED kaydı saklanır, engel bırakılmaz), `GAME_IDENTITY_OPERATION_IN_PROGRESS` (başka açık operasyon aynı oyunlara dokunuyor; kullanıcı uçlarında da bu kodla döner), `GAME_IDENTITY_OPERATION_CONFLICT` (aynı operationId, farklı gövde), `GAME_IDENTITY_DECISION_CONFLICT` (karşıt/uygunsuz karar; COMMITTED yalnız PREPARED katılımcıda)
- 503: `GAME_IDENTITY_COORDINATION_UNAVAILABLE` (DB/kilit zaman aşımı)
Yanıtlar ProblemDetail biçimindedir.

#### Bağlantı
Frontend: Yok.
Diğer mikroservisler: game-service → event-service (doğrudan RestClient). Karar kaybolursa event zamanlanmış çözücüyle Game'in `GET /internal/v1/game-identity/operations/{id}/decision` ucunu sorgular (`game-identity:decision:read`, `aud=game-service`). PENDING, 404, erişilemeyen Game/Auth ya da uyuşmayan gövde/katılımcı listesi engeli KALDIRMAZ.
Sayılan ilişkiler: `events` (tüm durumlar: PLANNED, ACTIVE, COMPLETED, CANCELLED; `game_id` boş olanlar sayılmaz). `event_participations` oyun taşımaz.
Yazma engeli: `EventWriter.save` (etkinlik oluşturma) ve etkinlik güncellemede yeni oyuna bağlama (`EventManagementService.updateEvent`, EVT-14) aynı transaction içinde, oyun başına PostgreSQL advisory kilidiyle (prepare özel, yazma paylaşımlı) denetlenir; engelli oyunda 409 `GAME_IDENTITY_OPERATION_IN_PROGRESS`. `game_id` boş etkinlik, oyunu değişmeyen ya da oyun bağlantısı kaldırılan güncelleme engellenmez.
Kalıcı tablo: `game_identity_operations` (migration V118; mevcut `ix_events_game_id` yeniden kullanılır).
ENV: yeni değişken `AUTH_EVENT_SERVICE_CLIENT_SECRET` (Event → Auth `game-service` token'ı; boşsa istemci kapalı, karar sorgusu yapılmaz ve engel kalkmaz). `.env.example`, `docker-compose.yml` (auth-service ve event-service) ve `ops/dev.mjs` anahtar üreticisi güncellendi; gerçek değer repoda yoktur. Çözücü işçi: `ltz.event.game-identity.resolver.*`.

#### Test Durumu
UNIT + INTEGRATION — `GameIdentityParticipantTest` (gerçek PostgreSQL/Flyway ve güvenlik zinciri; yazma-hazırlık yarışı ×25, eşzamanlı prepare ×15), `GameIdentityDecisionClientTest`, `AuthServiceTokenClientTest`. Gerçek Auth + Game + diğer katılımcılarla ortak koşu `node ops/game26-integration.mjs`. Sonar ve DEV dağıtımı NOT VERIFIED.

### EVENT — Giden olaylar: katılımcı bildirimleri (NOT-EVT-01/02/03)

Durum: IMPLEMENTED · DEV uçtan uca doğrulandı (2026-12-15)
Sorumlu: Nisa
Tüketici servisler: notification-service (`POST /internal/events`)

> Yeni kullanıcı ucu yoktur. Olaylar iş işlemiyle **aynı transaction'da** `outbox_events`'e yazılır (V120) ve zamanlanmış relay ile teslim edilir. Ceza (EVT-10/11), yeni etkinlik duyurusu, katılım/ayrılma ve oylama bildirimleri kapsam dışıdır.

#### Endpoint
Outbox → POST /internal/events (notification-service)

#### Yetkilendirme
Internal. Her çağrı `AuthServiceTokenClient` ile Auth'tan alınan `aud=notification-service`, `scope=events:ingest` servis token'ıyla yapılır. Çift Auth'ta tanımlı (`servis-sozlesmeleri.md` §3.5 satır 17; [req-02](service-docs/docs-event/auth-service/talep/req-02.md), Kerem onayı 2026-12-15).

#### Request Body
Ortak zarf (`producer=event-service`, `aggregateId`=etkinlik, `eventVersion=1`). Yük:
```json
{
  "EventReminderDue": { "eventId": "UUID", "title": "…", "startsAt": "ISO", "recipientIds": ["UUID"] },
  "EventCancelled": { "eventId": "UUID", "title": "…", "actorId": "UUID", "recipientIds": ["UUID"] },
  "EventUpdated": { "eventId": "UUID", "title": "yeni ad", "actorId": "UUID", "startsAt": "ISO", "endsAt": "ISO", "changedFields": ["title", "startsAt"], "recipientIds": ["UUID"] }
}
```

#### Response — 204
notification-service gövdesiz 204 döner (tekrar teslim de 204); 2xx → `SENT`.

#### Hata Durumları
- Token alınamaz (Auth kapalı / çift yok): olay `PENDING` kalır, deneme sayısı **tüketilmez**, relay 60 sn bekler.
- Bağlantı/zaman aşımı/5xx/401/403: üstel geri çekilme (10 sn × 2^n, en çok 1 saat), 30 denemede `FAILED`.
- 400: kalıcı red → `FAILED`.
- 422 `UNSUPPORTED_EVENT` (bilinmeyen tür/sürüm): kabul edilmemiş sayılır, olay kaybolmaz; 5xx gibi yeniden denenir.
- Teslim anında geçersiz hatırlatma (etkinlik iptal/başlamış/başlangıcı değişmiş ya da alıcı artık katılımcı değil) → gönderilmeden `DISCARDED`.

#### Bağlantı
Kurallar:
- **Alıcılar:** yalnız o anki `ACTIVE` katılımcılar; işlemi yapan (`actorId`) hariç. 500'den fazla alıcı birden çok olaya bölünür.
- **İptal (EVT-15):** alıcılar toplu `CANCELLED_BY_EVENT` güncellemesinden ÖNCE, etkinlik satırı kilitliyken belirlenir; tekrar iptal ve başarısız iptal olay üretmez.
- **Güncelleme (EVT-14):** yalnız `title, description, startsAt, endsAt, game, platforms, capacity` gerçekten değiştiyse tek olay; değişiklik yoksa ya da işlem geri alınırsa olay yok.
- **Hatırlatma:** dakikada bir; başlangıcına ≤ 3 saat kalan, iptal edilmemiş etkinliklerin geçerli katılımcıları için `(event_id, user_id, starts_at)` başına bir kez (`event_reminders`, V120). Başlangıç değişirse yeni zamana göre yeniden planlanır. Kalan süre Notification'da teslim anına göre hesaplanır.
- **Hesap silme (EVT-24):** silinen hesabın hatırlatma kayıtları silinir ve kimliği outbox yüklerinden çıkarılır (`recipientIds`, `actorId`); alıcısı kalmayan bekleyen olay `DISCARDED` olur, silinen hesaba sonradan bildirim yazılmaz.
- Yapılandırma: `ltz.event.notifications.*`, `ltz.clients.notification-service.url=${NOTIFICATION_SERVICE_URL}` (yeni ENV yok).

#### Test Durumu
INTEGRATION — `EventNotificationFlowTest` (gerçek PostgreSQL; iptal/güncelleme/hatırlatma kuralları, yeniden planlama, teslimde düşürme, token yokken bekletme, geçici/kalıcı hata, hesap silme), `NotificationEventClientTest`, `NotificationSchedulersTest`. DEV canlı (2026-12-15, izole test hesapları ve `NTF-TEST` etkinlikleri): V120 uygulandı; değişiklik olmayan güncelleme outbox kaydı üretmedi, başlık değişikliği tek `EventUpdated` (`changedFields=["title"]`), iki kez iptal tek `EventCancelled`, 3 saatten az kala katılım tek `EventReminderDue` + `event_reminders` satırı üretti (her biri 1 alıcı; organizatör hariç). Auth izni yokken relay bekledi (`PENDING`, `attempts=0`); izin tanımlanıp auth-service yeniden başlatılınca üç olay ilk denemede `SENT` oldu, Notification inbox'ına yazıldı ve katılımcıya 3 bildirim düştü. Ek canlı senaryolar: 4 alan birden değişen güncelleme tek `EventUpdated` (`scheduleChanged=true`); başlangıç değişince hatırlatma yeni saate göre yeniden planlandı; katılıp ayrılan kullanıcıya ve hemen iptal edilen etkinliğe hatırlatma üretilmedi; mükerrer bildirim yok. Frontend menüsünde 6 bildirim, sayaç, tıklayınca detay, okundu/tümünü okundu ve yenileme sonrası kalıcılık doğrulandı. Başlamış etkinlik hatırlatması canlıda kurulamadı (geçmiş başlangıçlı etkinlik oluşturulamaz); entegrasyon testleriyle doğrulandı.

## HARDWARE

**Güncel Auth sözleşmesi — 2026-10-29:** Kullanıcı uçları gerçek Auth JWKS'i ile
RS256/kid/at+jwt/issuer/audience/ham exp–nbf–iat ve UUID sub doğrular; typed actor
yalnız doğrulanmış subject'ten oluşur. ADMIN katalog/kampanya yazma izni,
ADMIN veya MODERATOR kaynak yorum moderasyon izni üretir. Roller ownership'i aşmaz.
Yalnız health anonimdir. Cookie doğrudan Hardware'da kimlik oluşturmaz;
Gateway cookie → Bearer öncesinde CSRF + Origin uygular. Hardware CSRF bütünüyle
kapatılmadı; özel CSRF ignore matcher yoktur. Resource Server'ın standart açık Bearer
davranışı uygulanır. D4'te Bearer taşımayan CSRF reddi controller'a ulaşmadan 401 döner.
Silinen hesap fence'i etkinse kullanıcı ve cihaz işlemleri 401 ile reddedilir.
Kullanıcı token ömrü en çok 60 sn, tolerans 30 sn'dir; 15 dakikalık token artık reddedilir.
Cihaz kimliği ayrı `dev+jwt` doğrulayıcısıyla yalnız snapshot POST'unda kabul edilir;
2026-11-06 itibarıyla User gizlilik ve Performance aktif cihaz tüketici adapter'ları uygulanmıştır.
User güvenilir Social yansıması yokken non-owner paylaşımı reddeder.
PR #67 REVIEW_AUTHOR sözleşmesiyle yorum UGC tüketicisi uygulanmıştır;
[güncel yorum bağlantısı ve sınırlar](../docs-hardware/integration/user-review-integration.md).
[Güncel tüketici bağlantıları ve doğrulama](../docs-hardware/integration/hardware-user-performance.md).
[Güncel kapsam](../docs-hardware/integration/auth/auth-integration-05.md),
[güncel test/kalite kanıtı](../docs-hardware/integration/auth/auth-integration-06.md).
Önceki paketli Auth/Gateway/Hardware izole HTTP kabulü 16 kontrol PASS: kayıt/giriş,
SMTP doğrulama, cookie/CSRF/Origin, owner/IDOR ve gerçek Auth worker → Hardware D4
204/CONFIRMED, tekrar ve eski JWT ile yeniden yazma reddi.
[Runtime kabulü](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-04.md).
Ortak Compose/TLS/tarayıcı ve bütün Saga NOT_VERIFIED. Repoda 11 silme ucu eksiktir;
yalnız Hardware'ı çalıştıran izole fixture 15 PENDING ACK bekler.
Önceki tarihlerdeki test sayıları ve DEFERRED_AUTH ifadeleri teslim tarihçesidir;
aşağıdaki Yetkilendirme alanları bu güncel kullanıcı JWT kuralıyla birlikte geçerlidir.


Sorumlu: Alper · Gateway: `/api/v1/hardware/**` · Görevler: HW-

LTZ-ALP-HW-01: dokuz protected iş endpoint'i. Tüm POST/PUT gövdelerinde **16 KiB**
sınırı vardır (Content-Length olmasa da uygulanır); aşılırsa 413 `REQUEST_TOO_LARGE`
ProblemDetail döner. 2026-10-21 son pre-push: 58 PASS, JaCoCo %96,69.
Son kod Sonar analizi: A/A/A, Quality Gate PASS (bütün backend scope; overall %84,3).
Teslim kanıtı: [LTZ-ALP-HW-01](../docs-hardware/reports/LTZ-ALP-HW-01-delivery.md).
2026-10-21 tesliminde gerçek Auth/JWT/E2E DEFERRED_AUTH idi; güncel kullanıcı JWT
uygulaması ve kalan canlı E2E sınırı yukarıdaki 2026-10-24 kaydındadır.

LTZ-ALP-HW-02: 15 yeni katalog/kampanya endpoint'i, ürün listesinde geriye uyumlu
HW-11 filtreleri ve profil seçiminde ACTIVE katalog kontrolü. Son kod pre-push
134 PASS / %98,02; Sonar A/A/A + Quality Gate PASS, overall %89,2 / duplication %0.
Yeni kod coverage %92,3, issue 0. [HW-02 teslimi](../docs-hardware/reports/LTZ-ALP-HW-02-delivery.md).
2026-10-21'de ertelenen Auth rol/claim eşlemesi artık ADMIN → hardware:catalog:write
olarak uygulanır; güncel ortak JWT/RBAC sözleşmesi geçerlidir.

LTZ-ALP-HW-03: 7 yeni endpoint; profil/alan/kategori gizliliği, owner teknik
karşılaştırmalar ve Performance/Recommendation için owner batch DTO sözleşmesi.
Yerel testler 174 PASS / JaCoCo %98,44; full dev 192 backend testi + 18 HTTP PASS /
SAFE TO COMMIT; Sonar A/A/A + Quality Gate PASS, açık issue/hotspot 0.
Final kanıt [HW-03 kalite kaydında](../docs-hardware/testing/LTZ-ALP-HW-03-quality.md).
Bu teslimde User/Social policy ertelenmişti. 2026-11-06 User tüketici adapter'ı
uygulanmıştır; gerçek User/Social paylaşım E2E'si NOT_VERIFIED, aşağıdaki güncel HW-08 kaydı geçerlidir.

LTZ-ALP-HW-04: 10 yeni yorum/rapor/kaynak moderasyon endpoint'i; toplam 41 iş ucu.
Hardware 239 PASS (65 yeni), JaCoCo %98,66; nihai full dev 257 backend testi,
%95,98 ve 18 HTTP PASS / SAFE TO COMMIT. Nihai Sonar A/A/A + Quality Gate PASS,
overall %92,7 / new %94,7 / duplication %0, açık issue/hotspot 0/0.
[HW-04 kalite kanıtı](../docs-hardware/testing/LTZ-ALP-HW-04-quality.md).
Üretim User/Social UGC policy başkalarını deny eder; gerçek Auth DEFERRED_AUTH,
Admin/Notification/User-Social UGC kontrat/E2E DEFERRED_CONTRACT / NOT_VERIFIED.
Yerel PENDING outbox, rapor/bildirim teslim edildiği anlamına gelmez.

LTZ-ALP-HW-05: açık onaylı preview ve profil/cihaz bazlı grant–revoke/idempotent
snapshot için beş yeni endpoint; toplam 46 business uç. Donanım detay ve owner
batch DTO'larında component.source MANUAL/DESKTOP_SYNC ayrılır; profilin MANUAL
oluşturulma kökeni korunur. Manuel PUT synced kaydı MANUAL'a ayırır.
Nihai hardware 293 PASS/%98,75; tüm backend full dev 311 PASS/%96,51,
18 HTTP PASS ve SAFE TO COMMIT. Sonar A/A/A + gate PASS; overall %93,4/new %95,0,
duplication %0, açık issue/hotspot 0/0. [HW-05 kalite](../docs-hardware/testing/LTZ-ALP-HW-05-quality.md),
[final servis envanteri](../docs-hardware/reports/HARDWARE_SERVICE_FINAL_REPORT.md).
Gerçek kullanıcı/cihaz Auth DEFERRED_AUTH; PERF aktif cihaz/pairing/iptal kontratı
ve desktop E2E onaylı DEFERRED_CONTRACT / NOT_VERIFIED. Production cihaz policy deny.

**Güncel geliştirme şeması (2026-10-21):** Kullanıcı onaylı temizlikle eski V1–V10
zinciri, boş DB için 7 ilişkili CREATE migration'ına dönüştürüldü. Bağlantı alanları
güncel dosyalara işaret eder; aşağıdaki eski tarihli test/sürüm sayıları teslim
tarihçesidir. Endpoint, DTO ve erişim sözleşmesi değişmedi.
[Güncel SQL envanteri](../docs-hardware/progress/hardware-migration-cleanup.md),
[yeniden doğrulama](../docs-hardware/testing/hardware-migration-cleanup-quality.md).

### HARDWARE — HW-01 Profil oluşturma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/profiles

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner. Yalnız güvenilir `AuthenticatedActor` üzerinden owner alınır; body/header kimliği
kabul edilmez.
CSRF etkin; açık Bearer ve Gateway cookie/CSRF/Origin protokolü uygulanır. Yeni public API yok.

#### Request Body
`CreateHardwareProfileRequest`: `name` zorunlu, 1..100 karakter, boş/kontrol/HTML ayraçları
reddedilir; `deviceType` zorunlu DESKTOP/LAPTOP/OTHER. `caseColor` (2026-11-08, V193) opsiyonel
BLACK/WHITE/GRAPHITE/RED; gönderilmezse BLACK. Geçersiz renk 400. Bilinmeyen alanlar reddedilir.

```json
{"name":"Oyun PC","deviceType":"DESKTOP","caseColor":"WHITE"}
```

#### Response — 201
`HardwareProfileResponse`: id, name, deviceType, caseColor, source (MANUAL), version, createdAt, updatedAt.
Owner UUID dönmez. `caseColor` geriye uyumlu ek alandır (LTZ Atölyesi kasa rengi). `Location: /api/v1/hardware/profiles/{id}`; `Cache-Control: no-store, private`.

```json
{"id":"00000000-0000-0000-0000-000000000001","name":"Oyun PC","deviceType":"DESKTOP","caseColor":"WHITE","source":"MANUAL","version":0,"createdAt":"2026-10-21T00:00:00Z","updatedAt":"2026-10-21T00:00:00Z"}
```

#### Hata Durumları
- 400 INVALID_REQUEST: validation, bozuk JSON, bilinmeyen alan.
- 401 AUTHENTICATION_REQUIRED: doğrulanmış aktör yok.
- 403 ACCESS_DENIED: CSRF eksik/geçersiz veya güvenilmeyen principal.
- 409 DATA_CONFLICT: veri bütünlüğü çakışması.
- 500 INTERNAL_ERROR: güvenli genel hata; iç detay dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path; gateway değiştirilmedi.
İş akışında başka servis çağrısı yok; Auth JWKS ortak doğrulama katmanında tüketilir.
Canlı Auth/Gateway E2E NOT_VERIFIED.
Flyway: V1__create_hardware_profiles_and_privacy.sql; `case_color` V193__add_hardware_profile_case_color.sql.

#### Test Durumu
UNIT + INTEGRATION — HardwareProfileControllerTest + HardwareProfileTest;
2026-10-21 modül testleri 19 PASS, exit 0. Gerçek PostgreSQL 17 + Flyway + JPA + MockMvc.
2026-11-08 caseColor: varsayılan BLACK, açık renk, geçersiz renk 400, DB CHECK ve V7/V10 yükseltme testleri;
hedefli 8 sınıf 127 test PASS. Canlı Auth/E2E doğrulanmadı.

### HARDWARE — HW-02 Bileşen ekleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/profiles/{profileId}/components

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; HW-01 ile aynı onaylı güvenlik sınırı/CSRF/JWT doğrulaması.
Başkasına ait profil ile olmayan profil aynı 404 yanıtını verir.

#### Path Parameters
- profileId: UUID, zorunlu.

#### Request Body
`SaveHardwareComponentRequest`: profileVersion (>=0, zorunlu), category, quantity (1..128).
Manuel giriş: modelName (1..160), opsiyonel brandName (1..100); productId/brandId yok.
Katalog seçimi: productId; opsiyonel, modele bağlı brandId; manuel adlar gönderilemez.
HW-10 sonrası arşivli ürün/marka yeni seçim ve bileşen değiştirmede 404 ile reddedilir;
önceki profil snapshot'ları korunur.
Markasız genel model desteklenir. Kategori ürünle aynı olmalıdır.
Kategoriler: CPU, GPU, RAM, MOTHERBOARD, STORAGE, COOLING, PSU, MONITOR, KEYBOARD, MOUSE, HEADSET, OTHER.
Opsiyonel specifications: capacityGb (1..1048576), clockMhz (1..20000), coreCount (1..1024),
powerWatts (1..10000), memoryType/socket/interfaceType/formFactor (1..32, kontrol/HTML ayraçları yok).
Teknik değerler gönderilmezse seçilen katalog modelinin kayıtlı değerleri kullanılır;
olmayan veri null kalır. İstemci source/owner/version alanlarını atayamaz.

#### Response — 201
`ComponentMutationResponse`: profileVersion (yeni aggregate sürümü), component
(`HardwareComponentResponse`: id, category, productId?, brandId?, modelName, brandName?, quantity,
source=MANUAL, version, specifications?). Location yeni bileşen yolu, cache private/no-store.

```json
{"profileVersion":1,"component":{"id":"00000000-0000-0000-0000-000000000003","category":"RAM","productId":null,"brandId":null,"modelName":"DDR5 RAM","brandName":null,"quantity":2,"source":"MANUAL","version":0,"specifications":{"capacityGb":16,"clockMhz":6000,"coreCount":null,"powerWatts":null,"memoryType":"DDR5","socket":null,"interfaceType":null,"formFactor":null}}}
```

#### Hata Durumları
- 400 INVALID_REQUEST: kategori/marka uyuşmazlığı, karışık manuel/katalog alanları, validation.
- 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED: HW-01 güvenlik sınırı.
- 404 HARDWARE_NOT_FOUND: olmayan/başkasına ait profil veya bulunamayan ürün.
- 409 DATA_CONFLICT: eski profileVersion veya DB kısıtı.
- 500 INTERNAL_ERROR: güvenli genel hata.

#### Bağlantı
Frontend: Gateway üzerinden yukarıdaki tam path. Diğer mikroservisler: çağrı yok.
Flyway: V2__create_hardware_catalog.sql + V3__create_hardware_profile_components.sql; aktif katalog seçimi
V2 status sınırına uyar. Tam katalog yönetimi/arama HW-10/HW-11 kayıtlarındadır.

#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest; modül 42 test PASS, exit 0 (2026-10-21).
12 kategori, markasız/markalı katalog seçimi, manuel giriş, teknik validation, IDOR,
eski profileVersion ve marka bağımsız genel model tekilliği PostgreSQL 17 ile doğrulandı.

### HARDWARE — HW-03 Profil güncelleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/profiles/{profileId}
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; HW-01 ile aynı CSRF/JWT doğrulaması sınırı. Başka owner kaynağı 404 ile gizlenir.

#### Path Parameters
- profileId: UUID, zorunlu.
#### Request Body
`UpdateHardwareProfileRequest`: profileVersion >=0, name ve deviceType zorunlu;
ad/tür kuralları HW-01 ile aynı. `caseColor` (V193) opsiyonel BLACK/WHITE/GRAPHITE/RED;
gönderilmezse kayıtlı renk korunur (eski istemciler etkilenmez). Owner/source değiştirilemez.

```json
{"profileVersion":0,"name":"Oyun PC","deviceType":"DESKTOP","caseColor":"RED"}
```
#### Response — 200
`HardwareProfileResponse`; yeni version, private/no-store.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (eski profil sürümü); 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. V1; `case_color` için V193.
#### Test Durumu
UNIT + INTEGRATION — HardwareProfileControllerTest güncelleme/owner/stale version PASS;
modül toplamı 47 test PASS, exit 0 (2026-10-21). 2026-11-08: renk korunması, renk değiştirme ve
geçersiz renk 400 testleri PASS.

### HARDWARE — HW-03 Bileşen değiştirme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/profiles/{profileId}/components/{componentId}
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; CSRF ve HW-01 güvenlik sınırı. Bileşenin URL'deki profile ait olması ayrıca doğrulanır.

#### Path Parameters
- profileId, componentId: UUID, zorunlu.
#### Request Body
`SaveHardwareComponentRequest`; HW-02 ile aynı kurallar. Tam değiştirme:
gönderilmeyen opsiyonel alanlar temizlenir; katalogda specs gönderilmezse katalog değerleri kullanılır.
#### Response — 200
`ComponentMutationResponse`; parent profileVersion ve bileşen version artar; kimlik/createdAt korunur.
HW-07: Owner DESKTOP_SYNC kaydını bu manuel PUT ile değiştirirse source=MANUAL
ve sync key=null olur. Sonraki snapshot bu kaydı ezmez; aynı tarama key'i için
ayrı bir otomatik kayıt oluşturabilir. İstemciden source/key alınmaz.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT; 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. Mevcut V1–V3; yeni migration yok.
#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest güncelleme/IDOR/rollback ve paralel
writer testleri PASS; modül toplamı 47 PASS, exit 0 (2026-10-21).
HW-07 manualOverrideDetachesSourceAndSubsequentScanPreservesIt testi PASS;
V10 source CHECK'iyle son 293 test / %98,75 (20:36:36 +03) doğrulandı.

### HARDWARE — HW-03 Bileşen kaldırma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/hardware/profiles/{profileId}/components/{componentId}
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; CSRF ve HW-01 güvenlik sınırı.

#### Path Parameters
- profileId, componentId: UUID, zorunlu.
#### Query Parameters
- profileVersion: long >=0, zorunlu.
#### Response — 204
Gövdesiz; `X-Profile-Version` yeni profil sürümüdür. Profil silinmez; private/no-store.
HW-07: İzin aktifken silinen DESKTOP_SYNC kaydı sonraki snapshot'ta yeniden
oluşabilir; sürekli otomatik güncellemeyi durdurmak için sync-consent iptal edilir.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT; 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. Mevcut V1–V3; yeni migration yok.
#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest silme/owner/stale version PASS;
modül toplamı 47 PASS, exit 0 (2026-10-21).

### HARDWARE — HW-04 Bilgisayarları listeleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend
#### Endpoint
GET /api/v1/hardware/profiles
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; yalnız doğrulanmış aktörün profilleri. HW-01 güvenlik sınırı/JWT doğrulaması.

#### Query Parameters
- page: int >=0, varsayılan 0.
- size: int 1..100, varsayılan 20.
Sıralama sabit `createdAt ASC, id ASC`; istemci SQL/sort alanı gönderemez.
#### Response — 200
`HardwareProfilePageResponse`: items (`HardwareProfileResponse`, 2026-11-08'den beri `caseColor` dahil), page, size,
totalElements, totalPages. Başka owner profilleri/sayaçları dahil edilmez. Cache private/no-store.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED; 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. V1 owner/created_at/id indeksi.
#### Test Durumu
UNIT + INTEGRATION — HardwareProfileControllerTest sayfalama/izolasyon testleri PASS;
modül toplamı 52 PASS, exit 0 (2026-10-21).

### HARDWARE — HW-05 Donanım detayları

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend
#### Endpoint
GET /api/v1/hardware/profiles/{profileId}
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; HW-01 güvenlik sınırı/JWT doğrulaması. Diğer kullanıcıların profilleri 404.

#### Path Parameters
- profileId: UUID, zorunlu.
#### Query Parameters
- page: int >=0, varsayılan 0 (bileşen sayfası).
- size: int 1..100, varsayılan 20.
#### Response — 200
`HardwareProfileDetailResponse`: profile, components, page, size, totalComponents, totalPages.
Profil HW-01 yanıtı (`caseColor` dahil), bileşenler HW-02 DTO'sudur. Eksik teknik alanlar null kalır;
seri numarası, owner, FPS/sıcaklık/tahmin dönmez. Kayıtlı teknik değerler ve birimleri
HW-02 sözleşmesindedir. Sabit createdAt/id sıralaması ve REPEATABLE_READ snapshot kullanılır.
HW-07 sonrası components.source MANUAL veya DESKTOP_SYNC olabilir; profilin
source=MANUAL değeri oluşturulma kökeni olarak korunur. Sync key/cihaz kimliği dönmez.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 500 INTERNAL_ERROR. Cache private/no-store.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. V1–V3; yeni migration yok.
#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest detay/null/sayfalama/IDOR PASS;
modül toplamı 54 PASS, exit 0 (2026-10-21).
HW-07 otomatik/manuel küme koruma testi ve 293 test / %98,75 PASS (20:36:36 +03).

### HARDWARE — HW-15 Donanım profil istatistikleri

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend
#### Endpoint
GET /api/v1/hardware/profiles/statistics
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; HW-01 güvenlik sınırı/JWT doğrulaması. Kullanıcı kimliği parametre alınmaz.

#### Response — 200
`HardwareStatisticsResponse`: totalProfiles, profilesByDeviceType,
totalComponentEntries, totalComponentUnits, componentsByCategory (entries/units),
recordedRamCapacityGb, ramUnitsWithoutCapacity, recordedStorageCapacityGb,
storageUnitsWithoutCapacity. Yalnız kayıtlı capacityGb * quantity toplanır;
eksik kapasite ayrıca sayılır, gerçek toplam kapasite iddiası yapılmaz. Boş kayıtlar
sıfır sayaç döndürür; benchmark/FPS tahmini yoktur. Cache private/no-store.
#### Hata Durumları
401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED; 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: yok. SQL aggregation owner filtresi
ve REPEATABLE_READ snapshot kullanır; V1–V3, yeni migration yok.
#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest owner/kayıtlı kapasite/eksik veri PASS;
modül toplamı 55 PASS, exit 0 (2026-10-21).

### HARDWARE — HW-16 Profil silme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend
#### Endpoint
DELETE /api/v1/hardware/profiles/{profileId}
#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner; CSRF ve HW-01 güvenlik sınırı/JWT doğrulaması. Admin/header bypass yoktur.

#### Path Parameters
- profileId: UUID, zorunlu.
#### Query Parameters
- profileVersion: long >=0, zorunlu; güncel profil sürümüyle eşleşmeli.
#### Response — 204
Gövdesiz. Profil ve ilişkili bileşenler transaction + FK CASCADE ile kalıcı silinir.
Diğer profiller ve katalog/marka kayıtları korunur. Cache private/no-store.
#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan/başkasına ait/önceden silinmiş profil);
409 DATA_CONFLICT (eski sürüm); 500 INTERNAL_ERROR.
#### Bağlantı
Frontend: Gateway tam path. Diğer mikroservisler: çağrı/event yok; Performance/Recommendation
entegrasyonu bu ana taskta uygulanmaz. V1–V3; veri silen migration eklenmedi.
#### Test Durumu
UNIT + INTEGRATION — HardwareComponentControllerTest owner/CSRF/sürüm/CASCADE/izolasyon PASS;
son modül clean verify 58 PASS, exit 0 (2026-10-21). Gerçek Auth/E2E DEFERRED_AUTH.


### HARDWARE — HW-10 Marka oluşturma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/catalog/brands

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Request Body
CreateHardwareBrandRequest: name (1..100), reason (1..500), zorunlu düz metin.
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 201
HardwareBrandResponse: id, name, status=ACTIVE, version=0; Location marka yolu.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Marka güncelleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/catalog/brands/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
UpdateHardwareBrandRequest: version >=0, name (1..100), reason (1..500), zorunlu.
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 200
HardwareBrandResponse; güncel version. Arşivli kayıt değiştirilemez.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Marka arşivleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/hardware/catalog/brands/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
ArchiveCatalogEntryRequest: JSON body version >=0, reason (1..500), zorunlu.
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 204
gövdesiz; fiziksel silme yok, eski ürün/profil referansları korunur.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Marka detayı

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/catalog/brands/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed AuthenticatedActor.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Response — 200
HardwareBrandResponse; yalnız ACTIVE marka, kişisel veri/audit dönmez.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Marka listesi

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/catalog/brands

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed AuthenticatedActor.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Query Parameters
- page: 0..10000, varsayılan 0.
- size: 1..100, varsayılan 20.
Sıralama sabit normalizedName/id veya normalizedModel/id ASC.

#### Response — 200
HardwareCatalogPageResponse<HardwareBrandResponse>: items, page, size, totalElements, totalPages; yalnız ACTIVE.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Genel model oluşturma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/catalog/products

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Request Body
CreateHardwareProductRequest: category (12 mevcut kategori), model (1..160), opsiyonel brandIds (en fazla 100 aktif UUID), opsiyonel SpecificationsRequest, reason (1..500).
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 201
HardwareProductResponse: id, category, model, brands[], specifications?, status=ACTIVE, version=0; Location model yolu.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Genel model güncelleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/catalog/products/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
UpdateHardwareProductRequest: version >=0, model, opsiyonel brandIds/specifications, reason. Tam değiştirme; gönderilmeyen opsiyonel alanlar temizlenir. category değiştirilemez.
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 200
HardwareProductResponse; version artar. Kullanılan ürün/marka bağını kaldırmak FK nedeniyle 409; mevcut profil snapshot'ları değişmez.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Genel model arşivleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/hardware/catalog/products/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — doğrulanmış typed actor + hardware:catalog:write uygulama izni; normal kullanıcı yazamaz. CSRF zorunlu; gerekçeli audit aynı transaction'da.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
ArchiveCatalogEntryRequest: JSON body version >=0, reason (1..500), zorunlu.
Bilinmeyen alanlar, HTML ayraçları/kontrol karakterleri reddedilir; gövde en fazla 16 KiB.

#### Response — 204
model ARCHIVED; profil referansları/teknik snapshot'ları ve marka bağları korunur.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (aktör başına dakikada 60 başarılı yönetim mutasyonu);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-10 Genel model detayı

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/catalog/products/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed AuthenticatedActor.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Path Parameters
- id: UUID, zorunlu.

#### Response — 200
HardwareProductResponse; yalnız ACTIVE model ve ACTIVE opsiyonel markalar.
2026-11-07: Mevcut nullable `source` alanı doğrulanmış kaynak kaydıyla doldurulur.
PC Part Dataset için provider=PC_PART_DATASET, externalProductId=teknik SHA-256,
brand=kaynak adından ayrılmış marka, manufacturerPartNumber=null, gtins=[],
locale=und, sourceUpdatedAt=null, lastSuccessfulSync=son aktarım zamanı,
quality=VERIFIED (teknik doğrulama), typedSpecifications=Value(number,text,unit,featureId),
featureGroups=[], images=[]. Fiyat/stok/mağaza/satın alma verisi yoktur.
2026-11-08 GPU eklemesi: source.typedSpecifications içinde chipset, capacityGb
(VRAM GB), clockMhz, boostClockMhz, lengthMm ve color bulunur; null değerler korunur.
GPU bellek türü/güç değeri kaynakta yoksa doldurulmaz. GET sözleşmesi değişmez.
Kaynağı olmayan manuel ürünlerde source=null kalır. Ortak specifications korunur;
kesirli GB teknik JSON'da tam, integer ortak capacityGb alanında null'dır.
V9 itibarıyla model tekilliği category/normalized_model/catalog_variant'tır;
aşağıdaki V2 kaydı önceki sözleşmenin tarihçesidir.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Diğer mikroservisler: çağrı yok.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.
2026-11-07: PcPartImportIntegrationTest PostgreSQL17/MockMvc yetkili test aktörüyle
ürün detayı ve source/specification okuması PASS. Gerçek DEV HTTP/Auth sonucu
[aktarım raporunda](../docs-hardware/reports/pc-part-dataset-import.md) ayrı tutulur.
2026-11-08: GPU detayındaki VRAM/boost frekansı/uzunluk da PcPartImportIntegrationTest
ile PASS; [GPU aktarım kanıtı](../docs-hardware/reports/pc-part-gpu-import.md).

### HARDWARE — HW-10/HW-11 Genel model listesi, arama ve filtreleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/catalog/products

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed AuthenticatedActor.

Public iş endpoint'i yok. Tüm yanıtlar private/no-store.

#### Query Parameters
- page: 0..10000, varsayılan 0.
- size: 1..100, varsayılan 20.
- discovery: opsiyonel boolean (varsayılan false). true, keşif kategorileri ve ürün başına değerlendirme özeti döndürür.
- q: opsiyonel 0..160; NFKC/Locale.ROOT normalizasyonundan sonra boşluklarla jetonlara bölünür (en çok 8) ve her jeton
model adında ya da ürünün aktif üretici adında bulunmalıdır (AND). 3 karakterden kısa jeton yalnız kelime başında eşleşir
(`r` → Ryzen, `ryzen 98` → Ryzen 7 9800X3D; kelime başı boşluk ya da `-` sonrasıdır); 3+ karakterli jeton kelime içinde de eşleşir
(`x3d`, `14700`); `amd ryzen` üretici adıyla da eşleşir. Harf/rakamla başlamayan jeton düz alt metin aranır.
- category: mevcut 12 ComponentCategory değerinden biri.
- brandId: opsiyonel UUID, **çoklu** (`brandId=a&brandId=b`, en çok 50); modele bağlı aktif üreticilerden herhangi biri.
Tek UUID eski sözleşmeyle aynı çalışır; geçersiz UUID 400.
- brand: opsiyonel 0..100; aynı aktif üreticinin adı içinde literal arama.
- minCapacityGb/maxCapacityGb: 1..1048576.
- minClockMhz/maxClockMhz: 1..20000.
- minCoreCount/maxCoreCount: 1..1024.
- minPowerWatts/maxPowerWatts: 1..10000.
- memoryType/socket/interfaceType/formFactor: opsiyonel, **çoklu** (parametre tekrarlanır, en çok 50), her değer 1..32,
büyük/küçük harf duyarsız tam eşleşme; değerler arası VEYA.
chipset: çoklu, değer başına 1..100 (GPU modeli); storageType: çoklu, değer başına 1..32 — ikisi de kaynak (VERIFIED) typedSpecs
üzerinde büyük/küçük harf duyarsız tam eşleşme. `<`, `>` ve kontrol karakterleri 400.
Liste parametrelerinde tek bir değer virgül içerse bile bölünmez (yonga adı `GeForce RTX 4060, Founders` tek değerdir).
maximumMemoryGb: 1..1048576; memorySlots: 1..1024; casLatency: 1..200 — çoklu, kaynak typedSpecs sayısal değerinde tam eşleşme.
- capacityGb (1..1048576), clockMhz (1..20000), coreCount (1..1024): **çoklu** tam değer; ürün kolonunda değerlerden birine eşit olmalı.
Mevcut min/max aralık parametreleri ile birlikte kullanılabilir (hepsi AND).
- gpuVendor: çoklu, `NVIDIA` | `AMD` | `INTEL` (en çok 3; başka değer 400). Çip üreticisi kayıtlı `chipset` adının başından türetilir
(NVIDIA: GeForce/NVIDIA/Quadro/Titan/Tesla/NVS/RTX/GTX/GT; AMD: Radeon/AMD/FirePro/RX; INTEL: Arc/Intel/Iris/UHD). Kart markası (ASUS, MSI)
ile aynı şey değildir. Seçilen çip üreticilerinden herhangi biri yeterlidir; `chipset` ile birlikte verilirse ikisi de sağlanmalıdır.
integratedGraphics: opsiyonel boolean (CPU onay kutusu). Yalnız `true` filtreler: VERIFIED kaynağın typedSpecs.integratedGraphics.text
değeri dolu ve `false` değildir. `false`/boş filtre uygulamaz; boolean olmayan değer 400.
QUARANTINED kaynak kayıtları bu filtrelerle hiçbir zaman eşleşmez.
Farklı alanlar AND, aynı alandaki çoklu değerler VEYA ile birleşir; aynı üretici brandId + brand koşullarını sağlamalıdır.
Alt sınır üst sınırı geçerse 400. Teknik alan null ise filtreyi sağlamaz.
Boş q/brand filtresizdir; marka filtresi yokken markasız genel modeller listelenir.
LIKE %, _ ve ! literal escape edilir; SQL parametreli Criteria ile üretilir.
Sıralama sabit normalizedModel/id ASC; istemci sıralama veya SQL alanı seçemez.

#### Response — 200
HardwareCatalogPageResponse<HardwareProductResponse>; marka bilgileri sayfa başına toplu yüklenir, collection fetch ile sayfalama yapılmaz.
2026-11-07: Kaynak bilgileri de sayfa başına toplu yüklenir; kaynak başına ek sorgu yoktur.
Her ürünün nullable source sözleşmesi yukarıdaki ürün detayıyla aynıdır.
PC Part Dataset CPU/GPU/MOTHERBOARD/RAM/STORAGE filtrelerini ve mevcut ortak teknik
filtreleri kullanır. Varyantlar aynı model adını taşıyabilir, id/specifications/source
ile ayrılır; tekillik V9'dan beri category/normalized_model/catalog_variant'tır.
Aşağıdaki V2 tekillik açıklaması önceki sözleşmenin tarihçesidir.
`discovery=true` artık beş kategoriyi (GPU dahil) kapsar. GPU `category`, marka,
kapasite ve frekans filtreleri mevcut sözleşmeyle çalışır.
Keşif yanıtındaki her ürünün `reviewSummary` alanı `{reviewCount, averageRating}` içerir.
`reviewCount` puansız olanlar da dahil izleyicinin görebildiği VISIBLE değerlendirmeleri sayar.
`averageRating` görünür puanların 0,5–5 aralığındaki ortalamasıdır, puan yoksa null döner.
Aday yazarlar sayfa için birleştirilir. REVIEW_AUTHOR kararı geçersiz veya aday sayısı 1000'i aşarsa
yalnız izleyicinin kendi VISIBLE değerlendirmeleri sayılır. Özette yazar veya yorum gövdesi dönmez.
Keşif dışı yanıtlarda `reviewSummary` alanı bulunmaz.
Sayfa ve toplam sayaç aynı filtre/REPEATABLE_READ snapshot'ını kullanır.
HW-11 filtreleri HardwareCatalogSearchTest içindeki 27 yeni senaryoda PASS;
modül 117 PASS, exit 0, 2026-10-21 01:47:00 +03:00, PostgreSQL 17/Flyway V1–V4/JPA validate.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (tekillik, eski sürüm veya korunmuş ilişki);
500 INTERNAL_ERROR. İç hata/SQL veya audit içeriği dönmez.

#### Bağlantı
Frontend: API Gateway üzerinden tam path. Keşif özeti Auth `privacy:read` servis kimliğiyle
User REVIEW_AUTHOR kararını mevcut HW-12 adaptörü üzerinden toplu alır.
Flyway V2__create_hardware_catalog.sql.
İsim tekilliği NFKC, boşluk normalizasyonu ve Locale.ROOT küçük harfle korunur;
model tekilliği category/normalized_model olup marka bağımsızdır.

#### Test Durumu
HW-12 keşif özeti, gizli/engelli ve puansız değerlendirmeler ile keşif dışı sözleşme için HardwareReviewControllerTest kapsamındadır.
INTEGRATION — HardwareCatalogControllerTest: 32 yeni senaryo PASS; modül 90 PASS, exit 0, 2026-10-21 01:44:06 +03:00. PostgreSQL 17/Flyway V1–V3/JPA validate; gerçek Auth DEFERRED_AUTH.
2026-11-08: PcPartImportIntegrationTest beş kategori (GPU dahil), discovery, kapasite filtresi,
source.typedSpecifications ve anonim 401 senaryoları PASS. Import için yeni HTTP
endpoint'i yoktur; yalnız dev CLI vardır. [Güncel kanıt](../docs-hardware/reports/pc-part-dataset-import.md).
2026-11-08: chipset, storageType, maximumMemoryGb, memorySlots ve casLatency filtreleri
HardwareCatalogSearchTest içinde (toplam 36 senaryo) PASS; PostgreSQL 17/Testcontainers.
2026-11-08: integratedGraphics filtresi (dolu / boş / "false" / eksik / QUARANTINED kaynak, aralık filtresiyle birleşim,
false ve geçersiz değer) HardwareCatalogSearchTest içinde (toplam 37 senaryo) PASS; PostgreSQL 17/Testcontainers.
2026-11-08: q jetonlu kelime-öneki araması (r / ryzen / ryzen 98 / amd ryzen / x3d / arşivli üretici / kısa jeton orta eşleşmez)
HardwareCatalogSearchTest içinde (toplam 38 senaryo) PASS; PostgreSQL 17/Testcontainers.
2026-11-08: Çoklu seçim (tekrarlanan parametre: soket / form faktörü / bellek yuvası / marka / kapasite / çekirdek / frekans),
virgül içeren tek değer, gpuVendor ve gpuVendor+chipset birleşimi, geçersiz değer 400 senaryoları
HardwareCatalogSearchTest içinde (toplam 42 senaryo) PASS; PostgreSQL 17/Testcontainers.


### HARDWARE — HW-11 Katalog filtre seçenekleri (facets)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (katalog filtre paneli açılır listeleri)

#### Endpoint
GET /api/v1/hardware/catalog/facets

#### Yetkilendirme
Authenticated — doğrulanmış typed AuthenticatedActor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Public iş endpoint'i yoktur.

#### Query Parameters
- category: zorunlu; ComponentCategory değerlerinden biri.

#### Response — 200
HardwareCatalogFacetsResponse: { category, facets: { <anahtar>: [ { value, label, count } ] } }.
Değerler yalnız aktif ürünlerde kayıtlı gerçek değerlerdir; uydurma/varsayılan seçenek yoktur.
Aynı değerin büyük/küçük harf farkları tek seçenekte toplanır; sayısal değerler artan sıralıdır.
Kategori başına anahtarlar:
- CPU: brandId, coreCount
- GPU: brandId, chipset, capacityGb, gpuVendor (yonga adından türetilir; value/label `NVIDIA`|`AMD`|`INTEL`, count yonga sayılarının toplamı)
- MOTHERBOARD: brandId, socket, formFactor, maximumMemoryGb, memorySlots
- RAM: brandId, memoryType, capacityGb, clockMhz, casLatency
- STORAGE: brandId, storageType, capacityGb, interfaceType
Diğer kategorilerde facets boş nesnedir. brandId seçeneklerinde value marka UUID'si, label marka adıdır.
Cache-Control: private, max-age=300.

#### Hata Durumları
400 INVALID_REQUEST (category eksik/geçersiz); 401 AUTHENTICATION_REQUIRED;
500 INTERNAL_ERROR. İç hata/SQL dönmez.

#### Bağlantı
Frontend: `features/hardware/services/hardware-api.ts` → `filterOptions`. Seçilen değerler
GET /api/v1/hardware/catalog/products filtre parametreleri olarak gönderilir. Diğer
mikroservislerden çağrı yoktur. Yeni migration gerekmez (mevcut hardware_product_sources.typed_specs).

#### Test Durumu
INTEGRATION — HardwareCatalogSearchTest.facetsListOnlyRecordedActiveValuesPerCategory PASS
(modül testi 36 PASS, PostgreSQL 17). Frontend: hardware-api.test.ts, catalog-filters.test.tsx ve
Playwright e2e (hardware, catalog-visual, catalog-categories: 77 PASS).


### HARDWARE — HW-14 Ortak kampanya veri sözleşmesi

Kullanıcı onaylı yerel kayıtlar; dış API/scraping/fiyat çekme/URL doğrulama çağrısı yoktur.
SaveHardwareCampaignRequest ortak zorunlu alanları: title (1..160), sourceName (1..100),
sourceUrl (en fazla 2048 ASCII karakter; HTTPS, host gerekli; userinfo/fragment yok),
originalPrice ve salePrice (pozitif numeric(12,2), salePrice < originalPrice), currency
(geçerli ISO 4217 kodu; XXX gibi parasal olmayan kodlar reddedilir), startsAt/endsAt
(UTC Instant, bitiş başlangıçtan sonra), observedAt (UTC, gelecekte olamaz), reason (1..500).
Ürün aktif olmalı; bilinmeyen JSON alanları reddedilir. Mutasyon gövdesi en fazla 16 KiB.

HardwareCampaignResponse: id, productId, title, sourceName, sourceUrl, originalPrice,
salePrice, currency, discountPercent (fiyatlardan hesaplanır, iki basamak HALF_UP),
startsAt, endsAt, observedAt, status, version. Aktör UUID ve audit gerekçesi dönmez.
Kur dönüşümü ve anlık fiyat garantisi yoktur; gözlem zamanı kaynağın kayıtlı zamanıdır.
Kampanya henüz başlamadıysa/bittiyse/arşivliyse veya ürün arşivliyse normal okumada gizlenir.

### HARDWARE — HW-14 Kampanya oluşturma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/campaigns

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — typed actor + hardware:catalog:write uygulama izni; CSRF ve gerekçeli atomik audit zorunlu.
 Public uç yok.

#### Request Body
SaveHardwareCampaignRequest: productId zorunlu UUID; version gönderilmez. Aşağıdaki ortak kampanya alanları zorunlu.

#### Response — 201
HardwareCampaignResponse; version=0; Location kampanya yolu.
Cache-Control: no-store, private.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan veya normal okumada geçersiz kampanya/ürün);
409 DATA_CONFLICT (eski sürüm/arşivli kayıt/veri kuralı);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (tüm yönetim yazmalarıyla ortak aktör limiti);
500 INTERNAL_ERROR. Güvenli ProblemDetail; iç SQL/URL hata detayı dönmez.

#### Bağlantı
Frontend: tam Gateway path. Diğer mikroservisler/harici sağlayıcı: çağrı yok.
Flyway V4__create_hardware_campaigns.sql; hardware_products gerçek FK, para numeric(12,2),
currency char(3), UTC zamanlar, @Version, CHECK ve active-window indeksleri.

#### Test Durumu
INTEGRATION — HardwareCampaignControllerTest 15 senaryo PASS; modül 134 PASS, exit 0, 2026-10-21 01:53:29 +03:00. PostgreSQL 17/Flyway V1–V5/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-14 Kampanya güncelleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/campaigns/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — typed actor + hardware:catalog:write uygulama izni; CSRF ve gerekçeli atomik audit zorunlu.
 Public uç yok.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
SaveHardwareCampaignRequest: version >=0 zorunlu, productId gönderilmez (ürün referansı değişmez); diğer alanlar ortak sözleşmeyle tam değiştirilir.

#### Response — 200
HardwareCampaignResponse; version artar; eski sürüm 409.
Cache-Control: no-store, private.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan veya normal okumada geçersiz kampanya/ürün);
409 DATA_CONFLICT (eski sürüm/arşivli kayıt/veri kuralı);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (tüm yönetim yazmalarıyla ortak aktör limiti);
500 INTERNAL_ERROR. Güvenli ProblemDetail; iç SQL/URL hata detayı dönmez.

#### Bağlantı
Frontend: tam Gateway path. Diğer mikroservisler/harici sağlayıcı: çağrı yok.
Flyway V4__create_hardware_campaigns.sql; hardware_products gerçek FK, para numeric(12,2),
currency char(3), UTC zamanlar, @Version, CHECK ve active-window indeksleri.

#### Test Durumu
INTEGRATION — HardwareCampaignControllerTest 15 senaryo PASS; modül 134 PASS, exit 0, 2026-10-21 01:53:29 +03:00. PostgreSQL 17/Flyway V1–V5/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-14 Kampanya arşivleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/hardware/campaigns/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Admin — typed actor + hardware:catalog:write uygulama izni; CSRF ve gerekçeli atomik audit zorunlu.
 Public uç yok.

#### Path Parameters
- id: UUID, zorunlu.

#### Request Body
ArchiveCatalogEntryRequest: JSON body version >=0 ve reason (1..500) zorunlu.

#### Response — 204
fiziksel silme yok; kampanya/audit kanıtları korunur.
Cache-Control: no-store, private.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan veya normal okumada geçersiz kampanya/ürün);
409 DATA_CONFLICT (eski sürüm/arşivli kayıt/veri kuralı);
413 REQUEST_TOO_LARGE; 429 RATE_LIMITED + Retry-After: 60 (tüm yönetim yazmalarıyla ortak aktör limiti);
500 INTERNAL_ERROR. Güvenli ProblemDetail; iç SQL/URL hata detayı dönmez.

#### Bağlantı
Frontend: tam Gateway path. Diğer mikroservisler/harici sağlayıcı: çağrı yok.
Flyway V4__create_hardware_campaigns.sql; hardware_products gerçek FK, para numeric(12,2),
currency char(3), UTC zamanlar, @Version, CHECK ve active-window indeksleri.

#### Test Durumu
INTEGRATION — HardwareCampaignControllerTest 15 senaryo PASS; modül 134 PASS, exit 0, 2026-10-21 01:53:29 +03:00. PostgreSQL 17/Flyway V1–V5/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-14 Kampanya detayı

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/campaigns/{id}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed actor.
 Public uç yok.

#### Path Parameters
- id: UUID, zorunlu.

#### Response — 200
HardwareCampaignResponse; yalnız aktif ürüne bağlı ACTIVE kampanya ve startsAt <= şimdi < endsAt.
Cache-Control: no-store, private.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan veya normal okumada geçersiz kampanya/ürün);
409 DATA_CONFLICT (eski sürüm/arşivli kayıt/veri kuralı);
500 INTERNAL_ERROR. Güvenli ProblemDetail; iç SQL/URL hata detayı dönmez.

#### Bağlantı
Frontend: tam Gateway path. Diğer mikroservisler/harici sağlayıcı: çağrı yok.
Flyway V4__create_hardware_campaigns.sql; hardware_products gerçek FK, para numeric(12,2),
currency char(3), UTC zamanlar, @Version, CHECK ve active-window indeksleri.

#### Test Durumu
INTEGRATION — HardwareCampaignControllerTest 15 senaryo PASS; modül 134 PASS, exit 0, 2026-10-21 01:53:29 +03:00. PostgreSQL 17/Flyway V1–V5/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-14 Geçerli kampanya listesi

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/campaigns

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Authenticated — doğrulanmış typed actor.
 Public uç yok.

#### Query Parameters
- productId: opsiyonel UUID, belirli ürünün geçerli kampanyalarını filtreler.
- page: 0..10000, varsayılan 0.
- size: 1..100, varsayılan 20.
Sıralama startsAt/id ASC; filtre/sayaç REPEATABLE_READ snapshot'ında.

#### Response — 200
HardwareCatalogPageResponse<HardwareCampaignResponse>: items, page, size, totalElements, totalPages; detail ile aynı geçerlilik filtresi.
Cache-Control: no-store, private.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED;
404 HARDWARE_NOT_FOUND (olmayan veya normal okumada geçersiz kampanya/ürün);
409 DATA_CONFLICT (eski sürüm/arşivli kayıt/veri kuralı);
500 INTERNAL_ERROR. Güvenli ProblemDetail; iç SQL/URL hata detayı dönmez.

#### Bağlantı
Frontend: tam Gateway path. Diğer mikroservisler/harici sağlayıcı: çağrı yok.
Flyway V4__create_hardware_campaigns.sql; hardware_products gerçek FK, para numeric(12,2),
currency char(3), UTC zamanlar, @Version, CHECK ve active-window indeksleri.

#### Test Durumu
INTEGRATION — HardwareCampaignControllerTest 15 senaryo PASS; modül 134 PASS, exit 0, 2026-10-21 01:53:29 +03:00. PostgreSQL 17/Flyway V1–V5/JPA validate; gerçek Auth DEFERRED_AUTH.

### HARDWARE — HW-08 Gizlilik kurallarını okuma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/profiles/{profileId}/privacy

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor ve owner-only; katalog yazma izni başka profil için erişim sağlamaz.

#### Path/Query Parameters
profileId: UUID. Query yok.

#### Request Body
Yok.

#### Response — 200
HardwarePrivacyResponse: profileId, profileVersion, visibility, fields, categories.
visibility PRIVATE/FRIENDS/PUBLIC. Eksik map anahtarı PRIVATE; yeni/eski profiller
PRIVATE başlar. fields anahtarları PROFILE_NAME, DEVICE_TYPE, COMPONENT_MODEL,
COMPONENT_BRAND, COMPONENT_QUANTITY, TECHNICAL_SPECIFICATIONS; categories 12 mevcut
ComponentCategory değerinden oluşur. no-store, private.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED,
404 HARDWARE_NOT_FOUND (olmayan ve başkasına ait kaynak aynı), 500 INTERNAL_ERROR.

#### Bağlantı
V1__create_hardware_profiles_and_privacy.sql; User/Social global karar sözleşmesi
DEFERRED_CONTRACT / NOT_VERIFIED; owner okuması dış karar gerektirmez.

#### Test Durumu
INTEGRATION — HardwarePrivacyControllerTest; PostgreSQL 17 + Flyway + MockMvc.
2026-10-21 ilk modül verify 150 PASS, coverage 776/790=%98,23.

### HARDWARE — HW-08 Gizlilik kurallarını değiştirme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/profiles/{profileId}/privacy

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner-only typed actor; CSRF zorunlu. JWT doğrulaması zorunlu.

#### Path/Query Parameters
profileId: UUID. Query yok.

#### Request Body
UpdateHardwarePrivacyRequest: profileVersion >=0, visibility, fields (en fazla 6),
categories (en fazla 12), hepsi zorunlu; map değerleri null olamaz. Bilinmeyen alan,
enum, userId ve rol reddedilir. PUT iki map'i tamamen değiştirir; çıkarılan kural
PRIVATE olur. 16 KiB üst sınır. Sentetik örnek:

```json
{"profileVersion":0,"visibility":"PUBLIC","fields":{"DEVICE_TYPE":"PUBLIC","COMPONENT_QUANTITY":"FRIENDS"},"categories":{"RAM":"PUBLIC"}}
```

#### Response — 200
HardwarePrivacyResponse; artırılmış profileVersion ve kaydedilen kurallar.
Parent pessimistic write lock + aggregate @Version; component/profil değişiklikleri
ile aynı sürüm sınırı. no-store, private.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED (CSRF dahil),
404 HARDWARE_NOT_FOUND, 409 DATA_CONFLICT (eski sürüm), 413 REQUEST_TOO_LARGE,
500 INTERNAL_ERROR. ProblemDetail güvenli kodlarla döner.

#### Bağlantı
HardwarePrivacyService; V1 kural tabloları profil silindiğinde CASCADE temizlenir.
Yeni Auth rolü/claim, ENV veya dış servis URL'si tanımlanmaz.

#### Test Durumu
INTEGRATION — HardwarePrivacyControllerTest: ownership, validation, CSRF,
replace/default semantics, version conflict ve rollback. Gerçek Auth NOT_VERIFIED.

### HARDWARE — HW-08 Filtrelenmiş profil paylaşımı

Durum: IMPLEMENTED — yerel kurallar ve User tüketicisi; gerçek User/Social E2E NOT_VERIFIED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/profiles/{profileId}/shared

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Anonim erişim yok. Owner kendi önizlemesinde bütün kayıtlı alanlarını görür.
Non-owner için profile visibility, alan ve kategori kurallarının hepsi izin
vermelidir. PUBLIC yalnız doğrulanmış kullanıcı; FRIENDS güvenilir arkadaşlık kararı
gerektirir. HardwareVisibilityPolicy ayrıca global User görünürlüğü ve Social
ilişki/engel kararını onaylamalıdır. Engelli, bilinmeyen, null veya erişilemeyen
dış karar 404. Üretim UserServiceHardwareVisibilityPolicy, Auth'tan privacy:read
servis token'ı alıp User kararını çağırır. User güvenilir Social yansıması yokken
allowed=false verir. Eksik credential veya kesintide kapalı kalır.
Owner detail/mutation uçları owner-only kalır.

#### Path/Query Parameters
profileId UUID; page 0..10000 varsayılan 0; size 1..100 varsayılan 20.
Sıralama createdAt,id ASC. Sayfalama kategori filtresinden sonra veritabanında yapılır.

#### Request Body
Yok.

#### Response — 200
SharedHardwareProfileResponse: profileId; izinli ise name/deviceType; components;
page {number,size,totalElements,totalPages}. Component yalnız category ve izinli
modelName,brandName,quantity,specifications içerir. Gizli alanlar JSON'dan çıkarılır.
Owner UUID, bileşen/model/marka kimlikleri, sürümler, tarihler ve gizlilik kuralları
bu DTO'da bulunmaz. Bütün component alanları gizliyse bileşen ve sayacı da gizlenir.
Toplam yalnız görünür kategorileri sayar; gizli kategoriler toplamı etkilemez.
no-store, private.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED,
404 HARDWARE_NOT_FOUND (gizli/olmayan profil aynı), 500 INTERNAL_ERROR.

#### Bağlantı
V1; HardwareVisibilityPolicy → UserServiceHardwareVisibilityPolicy → Auth
POST /internal/v1/service-tokens (aud=user-service, accountId yok) → User
POST /internal/v1/privacy/decisions (field=HARDWARE, doğrulanmış viewer, tek owner).
64 KiB yanıt sınırı; yönlendirme/retry/cache yok. User/Social kaynakları değiştirilmez.

#### Test Durumu
INTEGRATION — HardwarePrivacyControllerTest: PRIVATE/FRIENDS/PUBLIC, non-owner
IDOR, dış deny/null/error, filtrelenmiş sayfa/sayaç, alan/ID sızıntısı, owner önizleme.
İlk verify 150 PASS; gerçek User/Social ve Auth E2E NOT_VERIFIED.
2026-11-06 HardwareServiceClientsTest: 69 PASS (User/Performance istemci negatifleri dahil).
Gerçek User/Social ortak ortam kabulü NOT_VERIFIED.

### HARDWARE — HW-09 Bilgisayar profillerini karşılaştırma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/comparisons/profiles

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor; iki profil de aynı aktöre ait olmalı. PUBLIC paylaşım veya katalog
yazma izni başka owner'ın profilini karşılaştırma hakkı vermez. CSRF zorunlu;
JWT doğrulaması zorunlu. Read-only REPEATABLE_READ transaction.

#### Path/Query Parameters
Yok.

#### Request Body
CompareHardwareIdsRequest: leftId, rightId zorunlu UUID; aynı UUID kabul edilir.
Bilinmeyen alanlar reddedilir, 16 KiB body sınırı korunur.

#### Response — 200
HardwareComparisonResponse {left,right}; her HardwareProfileComparisonItem
profileId,deviceType,categories,ram,storage içerir. 12 kategorinin her biri
entries/kayıt ve units/adet gösterir; boş kategori sıfır. ram/storage alanları
knownCapacityGb (kayıtlı kapasite x adet) ve unitsWithoutCapacity içerir. Bilinmeyen
kapasite uydurulmaz; sıfır bilinen toplam yanında bilinmeyen adet açıkça gösterilir.
Kişisel profil adı/owner UUID, FPS, puan, kazanan veya uyumluluk önerisi yok.
no-store, private. SQL aggregate yalnız iki doğrulanmış owner profiliyle sınırlıdır.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED (CSRF dahil),
404 HARDWARE_NOT_FOUND (başkasına ait/olmayan profil aynı), 413 REQUEST_TOO_LARGE,
500 INTERNAL_ERROR.

#### Bağlantı
HardwareComparisonService; mevcut V1–V3 teknik verileri, yeni migration yok.
Auth gerçek E2E NOT_VERIFIED; başka servise çağrı yapılmaz.

#### Test Durumu
INTEGRATION — HardwareComparisonControllerTest; PostgreSQL 17/Flyway/MockMvc:
owner izolasyonu, public profil IDOR, bilinmeyen kapasite, adet/toplam, aynı profil.

### HARDWARE — HW-09 Profil bileşenlerini karşılaştırma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/comparisons/components

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor, iki profil ve iki bileşen owner-only; her componentId belirtilen
profileId'ye ait olmalı. CSRF, no-store ve JWT doğrulaması korunur.

#### Path/Query Parameters
Yok.

#### Request Body
CompareHardwareComponentsRequest: left ve right zorunlu; her biri
{profileId: UUID, componentId: UUID}. İç içe Bean Validation; aynı kategori zorunlu.

#### Response — 200
HardwareComparisonResponse {left,right}; HardwareTechnicalComparisonItem:
id,category,modelName,quantity,specifications. SpecificationsResponse sekiz kayıtlı
alanı içerir: capacityGb,clockMhz,coreCount,powerWatts,memoryType,socket,interfaceType,
formFactor. Veri yoksa null; tüm değerleri yoksa specifications null.
Farkın performans/FPS veya öneri olduğu iddia edilmez. no-store, private.

#### Hata Durumları
400 INVALID_REQUEST (farklı kategori dahil), 401 AUTHENTICATION_REQUIRED,
403 ACCESS_DENIED, 404 HARDWARE_NOT_FOUND (yanlış profil/bileşen veya owner),
413 REQUEST_TOO_LARGE, 500 INTERNAL_ERROR.

#### Bağlantı
HardwareComparisonService; yalnız hardware_db, gerçek Auth NOT_VERIFIED.

#### Test Durumu
INTEGRATION — HardwareComparisonControllerTest: cross-owner/cross-profile,
eksik bileşen, kategori uyuşmazlığı, bilinmeyen teknik alanlar, CSRF/typed actor.

### HARDWARE — HW-09 Genel katalog modellerini karşılaştırma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/comparisons/catalog-products

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor; katalog yazma izni gerekmez. İki model ACTIVE ve aynı kategoride
olmalı. Kullanıcı profili paylaşım yolu değildir. CSRF, JWT doğrulaması korunur.

#### Path/Query Parameters
Yok.

#### Request Body
CompareHardwareIdsRequest: leftId,rightId zorunlu UUID; genel model kimlikleri.

#### Response — 200
HardwareComparisonResponse {left,right}; HardwareTechnicalComparisonItem;
model teknik değerleri ve null quantity. Marka seçimi gerektirmez. Eksik veri null;
otomatik benchmark/FPS/uyumluluk/performans önerisi yok. no-store, private.

#### Hata Durumları
400 INVALID_REQUEST (farklı kategori), 401 AUTHENTICATION_REQUIRED,
403 ACCESS_DENIED, 404 HARDWARE_NOT_FOUND (arşivli/olmayan model aynı),
413 REQUEST_TOO_LARGE, 500 INTERNAL_ERROR.

#### Bağlantı
HardwareComparisonService; V2 genel katalog. Dış sağlayıcı/servis çağrısı yok.

#### Test Durumu
INTEGRATION — HardwareComparisonControllerTest: aktif/markasız model, arşiv,
olmayan kimlik, kategori, nested validation/mass assignment; üç uçta auth ve CSRF.
2026-10-21 modül verify 160 PASS; gerçek Auth E2E NOT_VERIFIED.

### HARDWARE — HW-09 Katalog modelleri karşılaştırma içgörüsü

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/comparisons/catalog-products/insights

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor; katalog yazma izni gerekmez. Tüm modeller ACTIVE ve aynı kategoride olmalı.
CSRF ve JWT doğrulaması zorunlu; yol `/api/v1/hardware/comparisons/**` altında olduğundan
yalnız doğrulanmış kullanıcıya açıktır. Read-only REPEATABLE_READ transaction.

#### Path/Query Parameters
Yok.

#### Request Body
CompareProductInsightsRequest: `productIds` zorunlu, 2..4 TEKİL UUID (genel model kimlikleri).
Sınırlar frontend `MIN_COMPARISON`/`MAX_COMPARISON` (comparison-provider.tsx) ile aynıdır.
Tekrarlı kimlik, null eleman, bilinmeyen alan ve 16 KiB üstü gövde reddedilir.

```json
{"productIds":["00000000-0000-0000-0000-000000000001","00000000-0000-0000-0000-000000000002"]}
```

#### Response — 200
ComparisonInsightsResponse {category, productIds (istek sırası), overall, criteria}.
Her CriterionInsight {criterion, unit, preference, status, leaderProductIds, missingProductIds, values};
values her ürün için {productId, number, text}. Metin/cümle üretilmez; frontend anahtarlardan yazar.
Genel kazanan, puan, FPS veya öneri alanı YOKTUR. `overall`: en az bir ölçüt LEADER veya TIE ise
`NO_SINGLE_WINNER`, aksi halde `INSUFFICIENT_DATA`. `unit` birimsiz ölçütlerde null.
`preference`: HIGHER, LOWER veya MATCH. Yanıt no-store, private.

`status` değerleri: `LEADER` (herkesin güvenilir değeri var, değerler farklı; `leaderProductIds` en iyi
değerdeki tüm ürünler), `TIE` (tüm değerler eşit, lider yok), `INCOMPLETE` (en az bir ürünün güvenilir değeri
yok; `missingProductIds` dolu, lider yok), `CONFLICT` (aynı ürünün VERIFIED kaynakları çelişiyor; o ürünün
`values` alanı null, lider yok), `MATCH` / `MISMATCH` (yalnız MATCH ölçütlerde; hepsi aynı / farklı).
Eksik veri olan ürüne karşı hiçbir ürün üstün ilan edilmez.

Ölçütler (kanonik birim; kaynak anahtarları PC_PART_DATASET / OPEN_ICECAT):

| Kategori | criterion | Birim | Tercih | PC_PART_DATASET | OPEN_ICECAT |
| --- | --- | --- | --- | --- | --- |
| CPU | coreCount | - | HIGHER | coreCount | coreCount |
| CPU | baseClockMhz | MHz | HIGHER | clockMhz | baseClockMhz |
| CPU | boostClockMhz | MHz | HIGHER | boostClockMhz | boostClockMhz |
| CPU | tdpWatts | W | LOWER | powerWatts | powerWatts |
| CPU | microarchitecture | - | MATCH | microarchitecture | - |
| GPU | vramGb | GB | HIGHER | capacityGb | - |
| GPU | baseClockMhz | MHz | HIGHER | clockMhz | - |
| GPU | boostClockMhz | MHz | HIGHER | boostClockMhz | - |
| GPU | lengthMm | mm | LOWER | lengthMm (kasaya sığma) | - |
| GPU | chipset | - | MATCH | chipset | - |
| RAM | capacityGb | GB | HIGHER | capacityGb | capacityGb |
| RAM | dataRateMts | MT/s | HIGHER | clockMhz (yalnız featureId `speed[1]`; MHz etiketli ama MT/s) | transferRateMt |
| RAM | trueLatencyNs | ns | LOWER | casLatency + dataRateMts | casLatency + transferRateMt |
| RAM | memoryType | - | MATCH | memoryType | memoryType |
| STORAGE | capacityGb | GB | HIGHER | capacityGb | capacityGb |
| STORAGE | storageType, interfaceType, formFactor | - | MATCH | aynı adlar | aynı adlar |
| MOTHERBOARD | socket, formFactor | - | MATCH | aynı adlar | aynı adlar |
| MOTHERBOARD | maximumMemoryGb | GB | HIGHER | maximumMemoryGb | - |
| MOTHERBOARD | memorySlots | - | HIGHER | memorySlots | memorySlots |

Kurallar: GHz→MHz, TB→GB, MB→GB, cm→mm normalize edilir; tabloda olmayan birim güvenilmez (eksik) sayılır.
null, sıfır, negatif sayı eksiktir. Aynı ürünün birden fazla VERIFIED kaynağı yüzde 1'den fazla
ayrışırsa veya metinleri farklıysa CONFLICT olur. Metin eşleşmesinde büyük/küçük harf ve boşluk farkı yok sayılır.
Icecat `baseClockMhz` RAM hızı sayılmaz. Diğer kategorilerde (ör. COOLING) `criteria` boş,
`overall` INSUFFICIENT_DATA döner. CPU/GPU/STORAGE/MOTHERBOARD önbellek/rpm gibi bilgi amaçlı alanlar yoktur.

RAM gerçek gecikme: `trueLatencyNs = CL * 2000 / hız(MT/s)` (3 ondalık). Yalnız CL ve hız ikisi de güvenilirse
hesaplanır; CAS tek başına asla karşılaştırılmaz. Kaynakta `firstWordLatencyNs` varsa hesapla 0,05 ns'den fazla
ayrışması CONFLICT'tir. Ürünlerin `memoryType` değerleri bilinen biçimde farklıysa (DDR4/DDR5) `dataRateMts` ve
`trueLatencyNs` MISMATCH olur, lider çıkmaz; değerler bilgi amaçlı yine döner. Bütün ürünlerin bellek nesli
doğrulanmadan hız ve gecikme karşılaştırılmaz: bir ürünün `memoryType` değeri eksikse bu iki ölçüt INCOMPLETE,
kaynakları çelişiyorsa CONFLICT olur ve lider çıkmaz (`memoryType` ölçütü de aynı durumu gösterir). Nesli eksik ürün, hız ve CL değeri dolu olsa bile bu ölçütlerin `missingProductIds` listesinde yer alır. `MISMATCH` satırlarında da `unit` korunur; istemci değerleri MT/s ve ns birimiyle gösterir. İstemci
`trueLatencyNs` değerini en az 3 ondalıkla göstermelidir; aksi halde 10,001 ve 10,004 ns aynı görünür.

```json
{"category":"RAM","productIds":["00000000-0000-0000-0000-000000000001","00000000-0000-0000-0000-000000000002"],
 "overall":"NO_SINGLE_WINNER","criteria":[
 {"criterion":"capacityGb","unit":"GB","preference":"HIGHER","status":"LEADER",
  "leaderProductIds":["00000000-0000-0000-0000-000000000001"],"missingProductIds":[],
  "values":[{"productId":"00000000-0000-0000-0000-000000000001","number":32,"text":null},
            {"productId":"00000000-0000-0000-0000-000000000002","number":16,"text":null}]},
 {"criterion":"trueLatencyNs","unit":"ns","preference":"LOWER","status":"INCOMPLETE",
  "leaderProductIds":[],"missingProductIds":["00000000-0000-0000-0000-000000000002"],
  "values":[{"productId":"00000000-0000-0000-0000-000000000001","number":10,"text":null},
            {"productId":"00000000-0000-0000-0000-000000000002","number":null,"text":null}]},
 {"criterion":"memoryType","unit":null,"preference":"MATCH","status":"MATCH",
  "leaderProductIds":[],"missingProductIds":[],
  "values":[{"productId":"00000000-0000-0000-0000-000000000001","number":null,"text":"DDR4"},
            {"productId":"00000000-0000-0000-0000-000000000002","number":null,"text":"DDR4"}]}]}
```

#### Hata Durumları
400 INVALID_REQUEST (2'den az/4'ten fazla, tekrarlı veya null kimlik, bilinmeyen alan, farklı kategori),
401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED (CSRF dahil), 404 HARDWARE_NOT_FOUND (arşivli/olmayan model aynı),
413 REQUEST_TOO_LARGE, 500 INTERNAL_ERROR.

#### Bağlantı
HardwareComparisonInsightService + ComparisonInsightEvaluator; hardware_products ve
hardware_product_sources (yalnız quality=VERIFIED, tek toplu sorgu). Yeni migration yok; dış servis/sağlayıcı çağrısı yok.

#### Test Durumu
UNIT + INTEGRATION — ComparisonInsightEvaluatorTest, ComparisonUnitsTest (ölçüt kuralları, birim normalizasyonu,
eksik veri/lider yok, eşitlik, kaynak çelişkisi, RAM gerçek gecikme ve nesil uyuşmazlığı),
HardwareComparisonInsightServiceTest (PostgreSQL 17: boyut/tekrar/kategori/aktiflik, toplu kaynak okuma),
HardwareComparisonControllerTest (200, no-store, 400/404, auth/CSRF). 2026-12-17 modül `node pre-push/ci/backend.mjs --modules services/hardware-service`: 739 test PASS, BUILD SUCCESS, değişen satır kapsamı 193/193, Checkstyle/PMD yeni ihlal yok. 2026-12-17 dev ortamı (Gateway + gerçek oturum, rebuild sonrası): tarayıcıda RAM (3 ürün) ve CPU (2 ürün) karşılaştırmasında uç 200 döndü; gerçek gecikme ns, MT/s birimi ve eksik veride öneri üretmeme gözlendi; oturumsuz doğrudan istek 401.

### HARDWARE — HW-17 Owner teknik profillerini toplu okuma

Durum: IMPLEMENTED — yerel sözleşme; tüketici E2E DEFERRED_CONTRACT
Sorumlu: Alper
Tüketici servisler: Performance, Recommendation; gerçek tüketici çağrıları NOT_VERIFIED

#### Endpoint
POST /api/v1/hardware/profiles/batch

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Kullanıcı adına doğrulanmış typed actor, owner-only. Kullanıcı bağlamı olmayan yeni
servis-token erişimi açılmaz. userId/rol/servis kimliği body/header'dan alınmaz.
Her profil aynı aktöre ait olmalıdır; bir tane yanlış/olmayan kaynak bütün batch'i
404 yapar. Paylaşılan PUBLIC profil de başka owner ise reddedilir. CSRF korunur;

#### Path/Query Parameters
Yok.

#### Request Body
HardwareBatchRequest {profiles:[{profileId,page,size}]}. 1..20 tekil profil; her
profileId UUID, page 0..10000, size 1..100; üç alan da zorunlu. İstenen size
toplamı en fazla 200; sonuç az olsa bile daha büyük istek kabul edilmez. Aynı profil
için aynı istekte birden fazla sayfa 400. JSON bilinmeyen alanları reddeder; 16 KiB.

```json
{"profiles":[{"profileId":"00000000-0000-0000-0000-000000000001","page":0,"size":20}]}
```

#### Response — 200
HardwareBatchResponse profiles istek sırasındadır. Her profil profileId,
profileVersion,deviceType,components,page döndürür. Components mevcut teknik
HardwareComponentResponse sözleşmesidir: id,category,productId,brandId,modelName,
brandName,quantity,source,version,specifications. Seri numarası, owner UUID,
kişisel profil adı, gizlilik ayarları ve performans ölçümü yoktur.
Page {number,size,totalElements,totalPages,hasNext,nextPage}; son sayfada nextPage
null. Boş profil totalElements/totalPages=0; aralık dışı sayfa boş listeyle toplamı
korur. Her profil createdAt,id ASC sıralanır; devam ayrı istekle okunur.
no-store, private. Dört sınırlı DB sorgusu: tek owner sorgusu, toplu count, parametrik
parametrik array unnest + LATERAL ile ayrı sayfaların ID'leri, tek bileşen hydration sorgusu.
Boş bileşen sonucunda hydration sorgusu atlanır. REPEATABLE_READ snapshot;
N+1 sorgu, dış servis/DB erişimi veya sınırsız bileşen yüklemesi yapılmaz.

#### Hata Durumları
400 INVALID_REQUEST (limit/tekrar/nested validation/mass assignment),
401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED (CSRF dahil),
404 HARDWARE_NOT_FOUND (owner/eksik kaynak aynı), 413 REQUEST_TOO_LARGE,
500 INTERNAL_ERROR.

#### Bağlantı
HardwareBatchService + HardwareBatchQuery; mevcut V1–V3 component indeksi.
Performance/Recommendation gerçek consumer adapter ve E2E DEFERRED_CONTRACT /
NOT_VERIFIED; açık kullanıcı onayıyla ertelendi. Servisler değiştirilmedi.

#### Test Durumu
INTEGRATION — HardwareBatchControllerTest: owner izolasyonu, tüm isteği reddetme,
sayfa/sıra/devam, bilinmeyen/boş veri, 20/200 sınırları, nested validation, body limit,
CSRF/anonim/yanlış principal; 20 profil için sabit ORM sorgu sayısı ölçülür.
İlk modül verify 174 PASS; tüketici E2E ve gerçek Auth NOT_VERIFIED.

### HARDWARE — HW-12 Ortak yorum güvenlik sözleşmesi

Kimlikli yanıtlar no-store, private; tüm mutasyonlarda CSRF ve 16 KiB sınırı korunur.
Normal yazmalar actor başına 20/dakika, socket peer başına 120/dakika; hash bucket'ları
iki dakikayı aşınca dakikalık job ile temizlenir. X-Forwarded-For kimlik/IP kaynağı değildir.
Sayaçlar başarılı iş transaction'ına katılır; rollback olmuş denemeler kotayı tüketmez.
Bu, proxy zincirindeki gerçek son kullanıcı IP doğrulaması değildir (NOT_VERIFIED).
Kullanıcı JWT entegrasyonu uygulanmıştır. Üretim UserServiceReviewAudiencePolicy,
Auth privacy:read servis token'ıyla User'a REVIEW_AUTHOR kararı sorar. Yorumlar
profil HARDWARE ayarından bağımsızdır; hesap durumu/çift yönlü engel kararı geçerlidir.
User yansıması güvenilir değilse dış izin kapanır. Liste aynı REPEATABLE_READ
snapshot'ında VISIBLE yorumların distinct yazarlarını sayfa öncesinde çıkarır;
adaylar 100'lük gruplarla sorulur. Eksik/bozuk tek grup bütün dış izni kapatır.
blockedAuthors üst sınırı korunur; tam karar için aday sayısı da en fazla 1000'dir.
Bu sınır aşılırsa yalnız owner yorumları kalır; kısmi izin yok.
Detay ve mevcut rapor erişimi yalnız hedef yazarı sorar. SQL audience filtresi
sayfa/toplam/ortalama için ortaktır; sonradan eleme yapılmaz. Yeni public/anonim uç yok.
[Uygulama, sözleşme farkı ve test kaydı](../docs-hardware/integration/user-review-integration.md).

### HARDWARE — HW-12 Yorum oluşturma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/hardware/catalog/products/{productId}/reviews

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor; aktif genel ürün. Katalog yazma izni gerekmez; yazar UUID'si yalnız CurrentActor'dan gelir. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
productId zorunlu UUID; query yok.

#### Request Body
CreateHardwareReviewRequest: body zorunlu düz metin 1..5000; rating opsiyonel ondalık sayı: 1.0..5.0 aralığında 0,5 adımlı (1, 1.5, … 5; 0, 0.5, 5.5, 4.3 ve 4.25 400 INVALID_REQUEST). Kayıt `numeric(2,1)` saklanır ve yanıtta tek ondalıkla döner (ör. 4.0, 4.5). Bilinmeyen alan reddedilir. HTML açı ayraçları/kontrol karakterleri ham ve NFKC sonrası reddedilir; satır sonu/tab desteklenir.

#### Response
201 HardwareReviewResponse; Location /api/v1/hardware/reviews/{id}. Alanlar id,productId,authorId,body,rating,status,version,ownedByActor,createdAt,updatedAt,product. authorId yazarın (çağıranın) UUID'sidir; istemci ad/avatarı User `POST /api/v1/user/profiles/batch` ile çözer. product bu uçta her zaman null'dır (yalnız `reviews/mine` doldurur). Hash, IP ve rapor sayısı dönmez. İlk status VISIBLE/version 0.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED/CSRF; 404 HARDWARE_NOT_FOUND (ürün yok/arşivli); 409 DATA_CONFLICT (aynı ürün/yazar veya aynı yazarın normalize kopyası); 413 REQUEST_TOO_LARGE; 429 RATE_LIMITED (Retry-After 60); 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
Başka servise/DB'ye çağrı yok; gerçek Auth ve User/Social E2E NOT_VERIFIED.

#### Test Durumu
2026-11-08 (V192 yarım yıldız): HardwareReviewControllerTest 30 test PASS (4,5 kabul; 0,5/5,5/4,3/4,25 ve 2,7 güncellemesi 400; ortalama 3,33; CHECK 4,3 ve 0,5 reddeder) + HardwareReviewTextTest + PcPartImportIntegrationTest; pre-push/Sonar bu değişiklikte çalıştırılmadı.
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

### HARDWARE — HW-12 Görünür yorumları listeleme ve puan özeti

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/catalog/products/{productId}/reviews

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor; aktif ürün. VISIBLE yorumlar, owner veya User REVIEW_AUTHOR
hesap/iki yönlü engel kararıyla filtrelenir. Güvenilir yansıma yoksa yalnız owner
yorumları kalır. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
productId UUID; page 0..10000 varsayılan 0; size 1..100 varsayılan 20. Sıralama: çağıranın kendi görünür (VISIBLE) yorumu varsa ilk sayfanın en başında gelir, kalanlar createdAt,id ASC. Sıralama SQL'de (`CASE userId = çağıran`) yapıldığından sayfalama/toplam değişmez; sayım sorgusunda sıralama yoktur.

#### Request Body
Yok.

#### Response
200 HardwareReviewPageResponse: items,page,size,totalElements,totalPages,summary {ratedReviews,averageRating}. Her item HardwareReviewResponse'tur (id,productId,authorId,body,rating,status,version,ownedByActor,createdAt,updatedAt,product=null); authorId yalnız audience/engel filtresinden geçmiş, zaten dönen yorumlarda bulunur. SQL audience/engel/status filtresi sayfa/toplam/AVG'den önce uygulanır. Yalnız dolu rating'ler ortalamaya girer; hiç puan yoksa averageRating null. Gizli/silinmiş/engelli yorum ve sayaçları sızmaz.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED; 404 HARDWARE_NOT_FOUND (ürün yok/arşivli); 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
UserServiceReviewAudiencePolicy, Auth privacy:read token ile User REVIEW_AUTHOR kararını tüketir.
Karar aynı SQL filtrelerine uygulanır; başka servisin DB'sine erişilmez.

#### Test Durumu
2026-12-17 (BE-07): HardwareReviewControllerTest.listReturnsViewerOwnReviewFirstOnPageZeroAndKeepsCreationOrderForTheRest ve authorId doğrulaması PASS; hardware-service backend.mjs EXIT 0, 744 test.
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

2026-11-06 güncel kabul: Hardware 503 test PASS (29 yeni), coverage %98,98;
REVIEW_AUTHOR 100'lük batch, eksik/bozuk grup, SQL sayfa/toplam/puan filtresi testli.
Gerçek User runtime sonucu [güncel kayıtta](../docs-hardware/integration/user-review-integration.md) izlenir.

### HARDWARE — HW-12 Kendi yorumlarını listeleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/reviews/mine

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner typed actor; yalnız CurrentActor'ın silinmemiş VISIBLE/HIDDEN yorumları. Arşivli ürün geçmişi korunur; dış audience kararı gerekmez. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
page 0..10000 varsayılan 0; size 1..100 varsayılan 20; createdAt,id ASC.

#### Request Body
Yok.

#### Response
200 HardwareOwnReviewPageResponse: items,page,size,totalElements,totalPages. DELETED hariç; tüm items ownedByActor=true ve authorId çağıranın kendi UUID'sidir; IP dönmez. Her item `product` taşır (ReviewProductSummary):
```json
{ "id": "uuid", "productId": "uuid", "authorId": "uuid", "body": "string", "rating": 4.5, "status": "VISIBLE",
  "version": 0, "ownedByActor": true, "createdAt": "instant", "updatedAt": "instant",
  "product": { "productName": "string", "brandName": "string|null", "category": "CPU" } }
```
`productName` ürün modelidir; `brandName` katalogdaki ilk aktif markadır (ada göre) ve markasız üründe null'dır; `category` ComponentCategory değeridir. Arşivli ürün için de dolar; ürün satırı bulunamazsa `product` null'dır (500 dönmez). Sayfadaki tüm ürünler tek toplu sorguyla (`findWithBrands`, marka fetch join) yüklenir; N+1 yoktur.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED; 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
Başka servise/DB'ye çağrı yok; gerçek Auth ve User/Social E2E NOT_VERIFIED.

#### Test Durumu
2026-12-17 (BE-07): HardwareReviewControllerTest (mineCarriesProductSummaryWithBrandForBrandedAndNullForBrandlessProducts, mineStillReturnsHistoryForArchivedProductWithoutFailing) + HardwareReviewServiceMineTest (tek toplu ürün sorgusu) PASS; hardware-service backend.mjs EXIT 0, 744 test.
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

### HARDWARE — HW-12 Yorum detayı

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/hardware/reviews/{reviewId}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor. Owner HIDDEN/arşivli geçmişini görebilir; non-owner yalnız VISIBLE + aktif ürün + güvenilir audience izinli ise. DELETED her durumda 404. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
reviewId UUID; query yok.

#### Request Body
Yok.

#### Response
200 HardwareReviewResponse (authorId dahil, product=null). Body yalnız izinli hedef için döner; gizli/engelli/olmayan kaynak aynı güvenli 404. Yalnız `authorId` UUID'si döner; profil verisi dönmez (ad/avatar User batch ucundan çözülür).

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED; 404 HARDWARE_NOT_FOUND; 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
UserServiceReviewAudiencePolicy, Auth privacy:read token ile User REVIEW_AUTHOR kararını tüketir.
Karar aynı SQL filtrelerine uygulanır; başka servisin DB'sine erişilmez.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

2026-11-06 güncel kabul: Hardware 503 test PASS (29 yeni), coverage %98,98;
REVIEW_AUTHOR 100'lük batch, eksik/bozuk grup, SQL sayfa/toplam/puan filtresi testli.
Gerçek User runtime sonucu [güncel kayıtta](../docs-hardware/integration/user-review-integration.md) izlenir.

### HARDWARE — HW-12 Kendi yorumunu düzenleme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
PUT /api/v1/hardware/reviews/{reviewId}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner typed actor + CSRF; yalnız VISIBLE ve aktif ürüne bağlı yorum. HIDDEN sahibi bile metin güncellemesiyle moderasyonu aşamaz. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
reviewId UUID; query yok.

#### Request Body
UpdateHardwareReviewRequest: reviewVersion zorunlu >=0, body zorunlu 1..5000 düz metin, rating opsiyonel 1.0..5.0 aralığında 0,5 adımlı (oluşturma ile aynı kural). Eksik rating puanı kaldırır; body/hash değişimi atomik tekillik kontrolüne katılır.

#### Response
200 HardwareReviewResponse (authorId çağıranın kendi UUID'si); artırılmış version. Pessimistic review kilidi + @Version. Gerekçesi sabit USER_REVIEW_UPDATED olan append-only audit aynı transaction'da.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED/CSRF; 404 HARDWARE_NOT_FOUND (yabancı/olmayan/silinmiş hedef veya arşivli ürün); 409 DATA_CONFLICT (eski sürüm/HIDDEN/kopya); 413 REQUEST_TOO_LARGE; 429 RATE_LIMITED; 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
Başka servise/DB'ye çağrı yok; gerçek Auth ve User/Social E2E NOT_VERIFIED.

#### Test Durumu
2026-11-08 (V192 yarım yıldız): HardwareReviewControllerTest 30 test PASS (4,5 kabul; 0,5/5,5/4,3/4,25 ve 2,7 güncellemesi 400; ortalama 3,33; CHECK 4,3 ve 0,5 reddeder) + HardwareReviewTextTest + PcPartImportIntegrationTest; pre-push/Sonar bu değişiklikte çalıştırılmadı.
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

### HARDWARE — HW-12 Kendi yorumunu silme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend

#### Endpoint
DELETE /api/v1/hardware/reviews/{reviewId}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner typed actor + CSRF; VISIBLE/HIDDEN ve arşivli ürün geçmişi silinebilir. Yabancı hedef 404. Ortak HW-12 güvenlik sözleşmesi geçerlidir.

#### Path/Query Parameters
reviewId UUID; reviewVersion zorunlu query >=0.

#### Request Body
Yok.

#### Response
204; soft-delete status DELETED/deletedAt, body/rating/hash temizlenir, version artar. Unique aktif yorum/kopya anahtarları serbest kalır; yeni yorum yazılabilir. Audit korunur; silinen yorum okunamaz/geri açılamaz.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED/CSRF; 404 HARDWARE_NOT_FOUND; 409 DATA_CONFLICT (eski sürüm); 429 RATE_LIMITED; 500 INTERNAL_ERROR. ProblemDetail iç detay içermez.

#### Bağlantı
HardwareReviewService; V5__create_hardware_reviews.sql.
Başka servise/DB'ye çağrı yok; gerçek Auth ve User/Social E2E NOT_VERIFIED.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewControllerTest + HardwareReviewTextTest;
2026-10-21 18:40:14 +03 verify exit 0: 206 PASS, 0 failure/error/skipped;
JaCoCo 1044/1060=%98,49; gerçek PostgreSQL 17/Flyway V1–V8/JPA/MockMvc.

### HARDWARE — HW-13 Ortak moderasyon/teslim sözleşmesi

Tüm yanıtlar no-store, private; mutasyonlarda 16 KiB + CSRF korunur.
Normal raporlar actor 20/dakika; moderasyon actor 60/dakika; socket peer ortak
120/dakika sınırındadır. X-Forwarded-For güven kaynağı değildir. Body/reason/detail
HTML olarak işlenmez; log/audit/event'e hedef UGC metni veya ham IP kopyalanmaz.
V6 rapor/outbox şemasını, V5 review audit'in nihai action CHECK'ini oluşturur.
Yerel ContentReported/HardwareReviewModerated v1 zarfı actual consumer kontratı değildir.
Producer/UUID/version/UTC metadata ve gerekli kimlik/enum payload'ı; 4 KiB/event,
PENDING+FAILED toplamı en fazla 10000. Transaction advisory kilidi kapasite yarışını
korur. Relay, broker ve uydurma servis URL/token modeli yok; olaylar PENDING kalır.
Admin/Notification/User-Social gerçek sözleşme ve E2E DEFERRED_CONTRACT / NOT_VERIFIED,
açık kullanıcı onaylı. Kullanıcı Auth JWT doğrulaması uygulanır; gerçek dış policy
ve teslim sözleşmesi olmayan akışlar production fail-closed kalır.

### HARDWARE — HW-13 Yorumu raporlama

Durum: IMPLEMENTED — yerel kaynak sözleşmesi; gerçek entegrasyon DEFERRED_CONTRACT
Sorumlu: Alper
Tüketici servisler: Frontend, Admin (gerçek consumer NOT_VERIFIED)

#### Endpoint
POST /api/v1/hardware/reviews/{reviewId}/reports

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor + CSRF; yalnız okunabilen, VISIBLE/aktif ürüne bağlı yabancı yorum. Owner kendi yorumunu raporlayamaz; global UGC/engel kararı bilinmiyorsa yabancı hedef 404.

#### Path/Query Parameters
reviewId UUID; query yok.

#### Request Body
CreateHardwareReviewReportRequest: reason zorunlu SPAM/HARASSMENT/HATE_SPEECH/SEXUAL_CONTENT/PERSONAL_DATA/OTHER; details opsiyonel 1..500 düz metin. Bilinmeyen alan, boş/zararlı details reddedilir.

#### Response
201 HardwareReviewReportResponse: id,reviewId,reason,details,createdAt,outboxStatus=PENDING,deliveryStatus=NOT_DELIVERED. Location /api/v1/hardware/review-reports/{id}. Reporter/author UUID ve hedef metni dönmez. Doğal (reviewId,reporterId) tekilliği; tekrar 409, ikinci event/audit yok.

#### Hata Durumları
400 INVALID_REQUEST (self report dahil), 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED/CSRF, 404 HARDWARE_NOT_FOUND, 409 DATA_CONFLICT (tekrar), 413 REQUEST_TOO_LARGE, 429 RATE_LIMITED (Retry-After 60), 503 MODERATION_DELIVERY_UNAVAILABLE (outbox dolu), 500 INTERNAL_ERROR. ProblemDetail güvenli ve iç detaysızdır.

#### Bağlantı
HardwareReviewReportService / HardwareReviewModerationService;
V6__create_hardware_review_reports_and_outbox.sql. Hedef yazara erişim User REVIEW_AUTHOR ile doğrulanır;
Admin ve Notification teslimi doğrulanmadı. Yerel PENDING kayıt teslim kanıtı değildir.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewModerationControllerTest +
SecurityContextHardwareReviewModerationAccessTest. PostgreSQL 17/Flyway V1–V9/JPA,
239 PASS / exit 0, 2026-10-21 18:56:40 +03; JaCoCo 1176/1192=%98,66.
Permission/IDOR, rollback, doğal tekillik, global kapasite yarışı, orphan/purge,
stale/concurrent edit ve yalnız PENDING notice testli. Gerçek consumer E2E NOT_VERIFIED.

2026-11-06 güncel kabul: Hardware 503 test PASS (29 yeni), coverage %98,98;
REVIEW_AUTHOR 100'lük batch, eksik/bozuk grup, SQL sayfa/toplam/puan filtresi testli.
Gerçek User runtime sonucu [güncel kayıtta](../docs-hardware/integration/user-review-integration.md) izlenir.

### HARDWARE — HW-13 Kendi raporunun yerel durumunu okuma

Durum: IMPLEMENTED — yerel kaynak sözleşmesi; gerçek entegrasyon DEFERRED_CONTRACT
Sorumlu: Alper
Tüketici servisler: Frontend, Admin (gerçek consumer NOT_VERIFIED)

#### Endpoint
GET /api/v1/hardware/review-reports/{reportId}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Yalnız reporter typed actor; hedef yorumun yazarı veya katalog yöneticisi olması erişim vermez. Yabancı/olmayan rapor aynı 404.

#### Path/Query Parameters
reportId UUID; query yok.

#### Request Body
Yok.

#### Response
200 HardwareReviewReportResponse. Gerçek consumer E2E doğrulanmaz. PENDING ise NOT_DELIVERED; yerel SENT/FAILED kaydı dahi NOT_VERIFIED. Event purge edilmişse outboxStatus=NOT_AVAILABLE ve deliveryStatus=NOT_VERIFIED. Event FK ON DELETE SET NULL raporu korur.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED, 404 HARDWARE_NOT_FOUND, 500 INTERNAL_ERROR. ProblemDetail güvenli ve iç detaysızdır.

#### Bağlantı
HardwareReviewReportService / HardwareReviewModerationService;
V6__create_hardware_review_reports_and_outbox.sql. Gerçek servis/DB çağrısı yok;
Admin ve Notification teslimi doğrulanmadı. Yerel PENDING kayıt teslim kanıtı değildir.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewModerationControllerTest +
SecurityContextHardwareReviewModerationAccessTest. PostgreSQL 17/Flyway V1–V9/JPA,
239 PASS / exit 0, 2026-10-21 18:56:40 +03; JaCoCo 1176/1192=%98,66.
Permission/IDOR, rollback, doğal tekillik, global kapasite yarışı, orphan/purge,
stale/concurrent edit ve yalnız PENDING notice testli. Gerçek consumer E2E NOT_VERIFIED.

### HARDWARE — HW-13 Yetkili kaynak moderasyon detayı

Durum: IMPLEMENTED — yerel kaynak sözleşmesi; gerçek entegrasyon DEFERRED_CONTRACT
Sorumlu: Alper
Tüketici servisler: Frontend, Admin (gerçek consumer NOT_VERIFIED)

#### Endpoint
GET /api/v1/hardware/moderation/reviews/{reviewId}

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor + hardware:reviews:moderate uygulama izni hem HTTP hem service sınırında zorunlu. Katalog izni/ROLE_ADMIN/X-Role tek başına kabul edilmez.

#### Path/Query Parameters
reviewId UUID; page 0..10000 varsayılan 0; size 1..100 varsayılan 20; raporlar createdAt,id ASC.

#### Request Body
Yok.

#### Response
200 HardwareReviewModerationDetailResponse: review,reports,page,size,totalReports,totalPages. Yetkili kullanıcı HIDDEN hedefi ve rapor details'ını görür; DELETED metni null kalır. Reporter/author UUID ve ham IP dönmez (gömülü `review.authorId` moderasyon yanıtlarında her zaman null'dır). Event status'ları tek bounded sorguyla yüklenir; 25 rapor testinde üç ORM statement + tek JDBC status sorgusu, N+1 yok.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED, 404 HARDWARE_NOT_FOUND, 500 INTERNAL_ERROR. ProblemDetail güvenli ve iç detaysızdır.

#### Bağlantı
HardwareReviewReportService / HardwareReviewModerationService;
V6__create_hardware_review_reports_and_outbox.sql. Gerçek servis/DB çağrısı yok;
Admin ve Notification teslimi doğrulanmadı. Yerel PENDING kayıt teslim kanıtı değildir.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewModerationControllerTest +
SecurityContextHardwareReviewModerationAccessTest. PostgreSQL 17/Flyway V1–V9/JPA,
239 PASS / exit 0, 2026-10-21 18:56:40 +03; JaCoCo 1176/1192=%98,66.
Permission/IDOR, rollback, doğal tekillik, global kapasite yarışı, orphan/purge,
stale/concurrent edit ve yalnız PENDING notice testli. Gerçek consumer E2E NOT_VERIFIED.

### HARDWARE — HW-13 Kaynak yorumuna HIDE/RESTORE uygulama

Durum: IMPLEMENTED — yerel kaynak sözleşmesi; gerçek entegrasyon DEFERRED_CONTRACT
Sorumlu: Alper
Tüketici servisler: Frontend, Admin (gerçek consumer NOT_VERIFIED)

#### Endpoint
POST /api/v1/hardware/moderation/reviews/{reviewId}/actions

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Typed actor + hardware:reviews:moderate; service recheck + CSRF. Bu kaynak servis komutudur; merkezi Admin case/rol/hesap yönetimi burada kurulmaz.

#### Path/Query Parameters
reviewId UUID; query yok.

#### Request Body
ModerateHardwareReviewRequest: reviewVersion >=0, action HIDE/RESTORE, reason 1..500; hepsi zorunlu. Geçersiz action/rol/userId alanı reddedilir. HIDE VISIBLE->HIDDEN; RESTORE HIDDEN->VISIBLE yalnız aktif üründe. DELETED geri getirilemez.

#### Response
200 HardwareReviewModerationResponse: review (artan version),noticeEventId,notificationDeliveryStatus=NOT_DELIVERED. Review kilidi/@Version, gerekçeli immutable audit ve PENDING notice aynı transaction'da. HIDDEN yorum normal liste/puan özetinden çıkar; RESTORE geri dahil eder. Outbox doluysa flush edilmiş hedef/audit/quota bile rollback olur.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED/CSRF, 404 HARDWARE_NOT_FOUND (silinmiş/olmayan hedef, RESTORE için arşivli ürün), 409 DATA_CONFLICT (eski sürüm/yanlış transition), 413 REQUEST_TOO_LARGE, 429 RATE_LIMITED, 503 MODERATION_DELIVERY_UNAVAILABLE, 500 INTERNAL_ERROR. ProblemDetail güvenli ve iç detaysızdır.

#### Bağlantı
HardwareReviewReportService / HardwareReviewModerationService;
V6__create_hardware_review_reports_and_outbox.sql. Gerçek servis/DB çağrısı yok;
Admin ve Notification teslimi doğrulanmadı. Yerel PENDING kayıt teslim kanıtı değildir.

#### Test Durumu
UNIT + INTEGRATION — HardwareReviewModerationControllerTest +
SecurityContextHardwareReviewModerationAccessTest. PostgreSQL 17/Flyway V1–V9/JPA,
239 PASS / exit 0, 2026-10-21 18:56:40 +03; JaCoCo 1176/1192=%98,66.
Permission/IDOR, rollback, doğal tekillik, global kapasite yarışı, orphan/purge,
stale/concurrent edit ve yalnız PENDING notice testli. Gerçek consumer E2E NOT_VERIFIED.

### HARDWARE — HW-06 Açık onaylı donanım tarama önizlemesi

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend; gelecekte masaüstü istemci (gerçek E2E NOT_VERIFIED)

#### Endpoint
POST /api/v1/hardware/profiles/{profileId}/sync/preview

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner typed actor + CSRF; processingConsent=true bu tek isteğin açık onayıdır.
Sürekli sync izni vermez. Donanım/consent/source/profileVersion değiştirmez;
yalnız kısa ömürlü rate bucket'ları kaydedilir.  Bu uç cihaz doğrulamaz.

#### Path/Query Parameters
profileId zorunlu UUID; query yok.

#### Request Body
PreviewHardwareScanRequest: processingConsent=true ve scan zorunlu.
HardwareScanRequest: schemaVersion=1, capturedAt UTC (son 24 saat, en fazla 5 dakika
gelecek), components 1..32. ScannedHardwareComponentRequest: tekil opaque UUID
componentKey, mevcut kategori enum'u, modelName 1..160, opsiyonel brandName 1..100,
quantity 1..128 ve mevcut SpecificationsRequest alanları/range'leri.
Metinler ham/NFKC sonrası doğrulanır; body 16 KiB. source/userId/deviceId,
seri/MAC/hostname/telemetri, katalog UUID ve bilinmeyen alanlar kabul edilmez.

#### Response
200 HardwareScanPreviewResponse: profileVersion,schemaVersion,capturedAt,
componentCount,persisted=false,components. Her component key/category/normalize
modelName/brandName/quantity/specifications içerir; kaynak veya owner UUID dönmez.
capturedAt microsecond UTC'ye normalize edilir; components key'e göre stabil sıralıdır.
Yanıt no-store/private; preview gerçek donanım attestation'ı veya sync teslimi değildir.

#### Hata Durumları
400 INVALID_REQUEST; 401 AUTHENTICATION_REQUIRED; 403 ACCESS_DENIED/CSRF;
404 HARDWARE_NOT_FOUND (yabancı/olmayan profil); 413 REQUEST_TOO_LARGE;
429 RATE_LIMITED (Retry-After 60); 500 INTERNAL_ERROR. Güvenli ProblemDetail.
Fixed-minute user 20/dakika ve socket peer 120/dakika; XFF'a güvenilmez,
ham IP saklanmaz. Sayaçlar başarılı transaction'a katılır; rollback kota tüketmez.

#### Bağlantı
HardwareScanController/Service/Mapper, HardwareScan domain ve HardwareSyncLimits.
Yeni migration yok; mevcut V5 rate bucket altyapısı. Başka servise/DB'ye çağrı yok.
HW-07 kalıcı izin ve ayrı doğrulanmış cihaz apply sözleşmesi ayrıca uygulanacak.

#### Test Durumu
UNIT + INTEGRATION — HardwareScanControllerTest (28) ve HardwareScanTest (2);
2026-10-21 20:21:49 +03 verify exit 0: 269 PASS, failure/error/skipped 0;
JaCoCo 1243/1261=%98,57. Gerçek PostgreSQL 17/Flyway V1–V9/JPA/MockMvc.
Gerçek Auth/desktop E2E NOT_VERIFIED. Son kalite sonucu HW-05 kalite kaydında tutulur.

### HARDWARE — HW-07 Ortak sync güvenlik ve tekrar gönderim sözleşmesi

Kullanıcı JWT doğrulaması uygulanır. Auth cihaz token'ı için ayrı RS256/JWKS/kid,
tam typ=dev+jwt, issuer, aud içinde hardware-service, UUID sub=deviceId ve account_id,
scope içinde tam hardware:sync:write, dolu jti ve ham exp/nbf/iat kontrolü uygulanır.
Ömür en çok 60 sn, tolerans 30 sn'dir. Principal kullanıcıya veya yöneticiye dönüşmez.
Üretim PerformanceServiceHardwareSyncDevicePolicy, Auth'tan audience=performance-service
ve accountId=doğrulanmış owner ile devices:verify servis token'ı alır. Performance
GET /internal/v1/accounts/{accountId}/devices/{deviceId} yanıtı yalnız 204 ise izin verir.
Her grant/apply/receipt retry'da güncel karar alınır; token veya izin cache'lenmez.
Eksik credential, 404, 401/403/429/5xx, timeout veya başka yanıt grant/apply için 404 olur.
Gerçek masaüstü istemcisi MVP sonrası; test/kabul kapsamı güncel entegrasyon kaydındadır.
Parent profil kilidi tüm owner/consent/apply yarışlarını ve profileVersion'ı korur.
Yeni sıra kesin artar; eski capturedAt reddedilir. Aynı key/normalize hash 24 saat
önceki yanıtı döndürür; güncel cihaz ve izin her retry'da yeniden doğrulanır.
Profil başına 500 canlı receipt sınırı, saatlik expiry temizliği (yaklaşık 24–25 saat);
expiry sonrası lastSequence anti-replay koruması sürer. Snapshot/state/version/receipt
tek transaction, kapasite/validation hatasında rollback. Grant/revoke/preview user
ortak 20/dakika; apply user 30 + device 10/dakika; tümü socket peer 120/dakika.
Hash bucket'ları mevcut TTL job ile temizlenir; XFF'a güvenilmez, ham IP saklanmaz.
Manuel PUT, synced bileşeni MANUAL'a çevirip sync key'i ayırır; sonraki snapshot
manuel kaydı ezmez ve aynı tarama key'i için ayrı otomatik kayıt oluşturabilir.
İzin aktifken manuel silinen otomatik bileşen sonraki snapshot'ta geri gelebilir.

### HARDWARE — HW-07 Owner sync iznini okuma

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend; gelecekte masaüstü (gerçek E2E NOT_VERIFIED)

#### Endpoint
GET /api/v1/hardware/profiles/{profileId}/sync-consent

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner typed actor; yalnız kendi profili. Cihaz principal'ı kontrol API'sine giremez.

#### Path/Query Parameters
profileId UUID; query/body yok.

#### Request Body
Yok.

#### Response
200 HardwareSyncConsentResponse: profileVersion,status,deviceId,generation,grantedAt,revokedAt,lastSequence,lastCapturedAt,lastSyncedAt. Kayıt yoksa NOT_GRANTED ve null metadata. Yalnız owner; no-store/private.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED, 404 HARDWARE_NOT_FOUND. Güvenli ProblemDetail, iç detay yok; tüm yanıtlar no-store/private.

#### Bağlantı
HardwareSyncController, HardwareSyncConsentService/HardwareSyncService;
V7__create_hardware_desktop_sync.sql. İzin okuma ve iptal yereldir. Güncel grant/apply,
PerformanceServiceHardwareSyncDevicePolicy üzerinden Auth ve Performance API'lerini
tüketir; yalnız kendi DB'sine erişir. Gerçek masaüstü uygulaması MVP sonrası kalır.

#### Test Durumu
UNIT + INTEGRATION — HardwareSyncControllerTest (21), HardwareSyncDomainTest (2),
SecurityContextHardwareSyncDeviceAccessTest (1); 2026-10-21 20:36:36 +03 verify
exit 0: 293 PASS (54 yeni HW-05), failure/error/skipped 0; JaCoCo
1420/1438=%98,75. Gerçek PostgreSQL 17/Flyway V1–V10/JPA/MockMvc.
Gerçek Auth/PERF cihaz/desktop E2E NOT_VERIFIED; final kapılar ayrıca kaydedilir.

### HARDWARE — HW-07 Owner aktif cihaza sync izni verme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend; gelecekte masaüstü (gerçek E2E NOT_VERIFIED)

#### Endpoint
PUT /api/v1/hardware/profiles/{profileId}/sync-consent

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner + CSRF; Performance policy cihazın aktif ve owner'a bağlı olduğunu 204 yanıtıyla
doğrular. Client deviceId yalnız seçimdir (Auth deviceId). Bilinmeyen/erişilemeyen karar reddedilir.

#### Path/Query Parameters
profileId UUID; query yok.

#### Request Body
GrantHardwareSyncRequest: profileVersion >=0, deviceId UUID, accepted=true; hepsi zorunlu. Aktif izin varken ikinci grant 409; cihaz değişimi için önce revoke.

#### Response
200 HardwareSyncConsentResponse, yeni generation UUID ve artan profileVersion. Yeni generation lastSequence=0 ve son sync metadata'sını sıfırlar. Profil source/gizlilik/donanımı değişmez.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED/CSRF, 404 HARDWARE_NOT_FOUND (profil/cihaz), 409 DATA_CONFLICT, 413 REQUEST_TOO_LARGE, 429 RATE_LIMITED (izin değişikliği kullanıcı başına dakikada 20 ve bağlantı ucu başına dakikada 120; önizleme kotalarından ayrı `sync-consent` ve `sync-consent-peer` kovalarıdır). Güvenli ProblemDetail, iç detay yok; tüm yanıtlar no-store/private.

#### Bağlantı
HardwareSyncController, HardwareSyncConsentService/HardwareSyncService;
V7__create_hardware_desktop_sync.sql. İzin okuma ve iptal yereldir. Güncel grant/apply,
PerformanceServiceHardwareSyncDevicePolicy üzerinden Auth ve Performance API'lerini
tüketir; yalnız kendi DB'sine erişir. Gerçek masaüstü uygulaması MVP sonrası kalır.

#### Test Durumu
UNIT + INTEGRATION — HardwareSyncControllerTest (21), HardwareSyncDomainTest (2),
SecurityContextHardwareSyncDeviceAccessTest (1); 2026-10-21 20:36:36 +03 verify
exit 0: 293 PASS (54 yeni HW-05), failure/error/skipped 0; JaCoCo
1420/1438=%98,75. Gerçek PostgreSQL 17/Flyway V1–V10/JPA/MockMvc.
Gerçek Auth/PERF cihaz/desktop E2E NOT_VERIFIED; final kapılar ayrıca kaydedilir.

### HARDWARE — HW-07 Owner sync iznini iptal etme

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend; gelecekte masaüstü (gerçek E2E NOT_VERIFIED)

#### Endpoint
DELETE /api/v1/hardware/profiles/{profileId}/sync-consent

#### Yetkilendirme
Güncel kimlik: Auth RS256 at+jwt → doğrulanmış typed actor; üstteki ortak JWT/RBAC kuralı geçerlidir.
Owner + CSRF; iptal için dış cihazın online/aktif olması gerekmez.

#### Path/Query Parameters
profileId UUID; profileVersion zorunlu query >=0.

#### Request Body
Yok.

#### Response
200 HardwareSyncConsentResponse: REVOKED, revokedAt, artan profileVersion. Donanım korunur; yeni apply ve eski receipt retry'ı reddedilir. Zaten REVOKED veya kayıt yoksa güncel version ile değişikliksiz yanıt; mevcut version yine doğrulanır.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED/CSRF, 404 HARDWARE_NOT_FOUND, 409 DATA_CONFLICT, 429 RATE_LIMITED (iptal, önizleme kotasından bağımsız `sync-consent` ve `sync-consent-peer` kovalarını kullanır; aynı bağlantıdaki yoğun önizleme iptali engellemez). Güvenli ProblemDetail, iç detay yok; tüm yanıtlar no-store/private.

#### Bağlantı
HardwareSyncController, HardwareSyncConsentService/HardwareSyncService;
V7__create_hardware_desktop_sync.sql. İzin okuma ve iptal yereldir. Güncel grant/apply,
PerformanceServiceHardwareSyncDevicePolicy üzerinden Auth ve Performance API'lerini
tüketir; yalnız kendi DB'sine erişir. Gerçek masaüstü uygulaması MVP sonrası kalır.

#### Test Durumu
UNIT + INTEGRATION — HardwareSyncControllerTest (21), HardwareSyncDomainTest (2),
SecurityContextHardwareSyncDeviceAccessTest (1); 2026-10-21 20:36:36 +03 verify
exit 0: 293 PASS (54 yeni HW-05), failure/error/skipped 0; JaCoCo
1420/1438=%98,75. Gerçek PostgreSQL 17/Flyway V1–V10/JPA/MockMvc.
Gerçek Auth/PERF cihaz/desktop E2E NOT_VERIFIED; final kapılar ayrıca kaydedilir.

### HARDWARE — HW-07 İzinli cihaz snapshot kabulü

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend; gelecekte masaüstü (gerçek E2E NOT_VERIFIED)

#### Endpoint
POST /api/v1/hardware/profiles/{profileId}/sync/snapshots

#### Yetkilendirme
Auth RS256/JWKS doğrulanmış dev+jwt → AuthenticatedHardwareDevice(account_id, sub),
hardware:sync:write, aktif cihaz sahipliği policy'si ve aynı owner/device/generation için
GRANTED yerel izin. Kullanıcı/ADMIN token'ı 403; geçersiz cihaz veya svc+jwt 401 alır.
Cihaz token'ı kullanıcı ve D4 uçlarında kabul edilmez. CSRF korunur; üretimde Performance
policy'si her çağrıda aktif sahipli cihazı doğrular; yalnız 204 izin verir.
Geçerli cihaz kimliği tek başına apply yetkisi sağlamaz.

#### Path/Query Parameters
profileId UUID; zorunlu Idempotency-Key UUID header; query yok.

#### Request Body
ApplyHardwareSyncRequest: profileVersion >=0, consentGeneration UUID, sequence >=1 ve HW-06 ile aynı scan v1. Toplam gövde 16 KiB, snapshot 1..32 tekil componentKey. Caller userId/deviceId/source veya katalog UUID atayamaz.

#### Response
200 HardwareSyncReceiptResponse: idempotencyKey,profileVersion,sequence,capturedAt,appliedAt,receivedComponents,created,updated,removed. Version ilk uygulamanın sürümüdür; retry aynı asgari yanıtı döndürür, güncel profil görünümü değildir. Owner kimliği, cihaz kimliği veya model metni receipt'e kopyalanmaz. Yalnız DESKTOP_SYNC kümesi güncellenir; MANUAL korunur. Toplam profil kaydı apply sonrası <=200.

#### Hata Durumları
400 INVALID_REQUEST, 401 AUTHENTICATION_REQUIRED, 403 ACCESS_DENIED/CSRF, 404 HARDWARE_NOT_FOUND (owner/cihaz/policy), 409 DATA_CONFLICT (izin yok/iptal/eski generation/version/sequence/capture veya key-hash uyuşmazlığı), 413 REQUEST_TOO_LARGE, 429 RATE_LIMITED veya SYNC_RECEIPT_LIMIT_REACHED (Retry-After 3600). Güvenli ProblemDetail, iç detay yok; tüm yanıtlar no-store/private.

#### Bağlantı
HardwareSyncController, HardwareSyncConsentService/HardwareSyncService;
V7__create_hardware_desktop_sync.sql. İzin okuma ve iptal yereldir. Güncel grant/apply,
PerformanceServiceHardwareSyncDevicePolicy üzerinden Auth ve Performance API'lerini
tüketir; yalnız kendi DB'sine erişir. Gerçek masaüstü uygulaması MVP sonrası kalır.

#### Test Durumu
UNIT + INTEGRATION — 2026-10-29 Hardware Maven verify: 405 PASS, hata/atlama 0,
JaCoCo %98,90. HardwareDeviceJwtValidatorTest ve gerçek Auth üreticili
HardwareAuthIntegrationTest cihaz türü/claim/scope/zaman/hesap fence ve policy sınırını doğrular.
E2E — gerçek Auth/Gateway/Hardware izole HTTP kabulü 20/20 PASS; cihaz kimliğinin
policy'ye ulaşması ve Performance yokken 404 ile reddi dahil; bu tarihsel testtir.
2026-11-06 aktif Performance tüketicisi ve 69 istemci testi eklendi.
Gerçek dört servisli consent→apply→retry→iptal kabulünün sonucu
[güncel entegrasyon kaydında](../docs-hardware/integration/hardware-user-performance.md) izlenir.
[Güncel kanıt](../docs-hardware/integration/auth/auth-integration-06.md).

### HARDWARE — HW-AUTH D4 yerel hesap temizliği

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId} — INTERNAL ONLY, Gateway route'u yoktur.

#### Yetkilendirme
RS256, Auth JWKS, kid, typ=svc+jwt; iss=JWT_ISSUER, tek aud=hardware-service;
ham iat/nbf/exp, exp−iat≤60 saniye, 30 saniye tolerans ve jti zorunlu.
SCOPE_account:erase; tam sub=svc:auth-service; account_id string'i path UUID'ye eşit.
Kullanıcı token'ı iç uçta ve servis token'ı iş uçlarında reddedilir.
Cookie kabul edilmez. Özel CSRF istisnası tanımlanmaz; standart Resource Server
Bearer davranışı geçerlidir. Bearer taşımayan D4 CSRF reddi controller'a geçmeden 401 döner.

#### Path/Query Parameters
accountId zorunlu UUID. Query parametresi yoktur.

#### Request Body
Yok.

#### Response
204, gövdesiz, Cache-Control: private, no-store. Yalnız yerel transaction commit'i
tamamlanınca döner; hesap yoksa veya tekrar çağrıda da 204. İkinci bir Saga kurulmaz.
Kendi profilleri ve alt kayıtları; yorum/rapor/ilgili audit/outbox ve kişisel rate bucket'ları
silinir. Başka kullanıcıların ilgisiz kayıtları ve global katalog korunur.
Kerem'le onaylı istisna: SHA-256 hesap özeti + expiry fence'i 17 dakika etkin tutulur;
dakikalık purge ile kaldırılır. Bu pseudonymous metadata anonim diye gösterilmez.

#### Hata Durumları
400 bozuk UUID; 401 eksik/geçersiz kullanıcı veya servis JWT'si; 403 yanlış scope,
sub veya account_id binding. Yanlış method/başka internal path 403.
5xx transaction/DB/timeout hatası; temizlik ve fence rollback olur, 204 verilmez.
202/3xx dönülmez. Auth ileri yönlü retry yapar; başka servis çağrısı yapılmaz.
İstisna: `503 ACCOUNT_ERASURE_PENDING` / Retry-After: 60, sınırlı paketin başarıyla
commit olduğunu fakat hesabın henüz bitmediğini belirtir. Bu durumda ilerleme ve
fence korunur; sonraki çağrı kaldığı yerden temizler. Her çağrı en fazla 20 profil,
20 yorum ve ilgili audit/outbox/rapor türü başına 1000 satır işler. Yalnız son paket 204'tür.

#### Bağlantı
HardwareAccountErasureController → HardwareAccountErasureService → HardwareAccountErasure portu
→ HardwareAccountErasureRepository; V8__add_hardware_account_erasure.sql.
Auth mevcut AccountDeletionCoordinator → direct service RestClient çağrısı.
[Mutabakat](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-02.md).

#### Test Durumu
UNIT + INTEGRATION — HardwareAuthIntegrationTest: gerçek Auth ServiceTokenIssuer/JWKS,
ortak D4 17 senaryo, tüm tablolar, başka hesabı koruma, tekrar, rollback ve race/fence.
İzole PostgreSQL; canlı DEV Saga ve diğer 15 katılımcı E2E NOT_VERIFIED.
[Gerçek uygulama HTTP kabulü](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-04.md):
gerçek Auth worker → Hardware 204, Auth hardware görevi CONFIRMED; tekrar 204,
başka accountId 403 ve eski kullanıcı JWT'siyle yeniden yazma 401. İzole fixture'da
16 kontrol PASS; diğer 15 görev sahte ACK verilmeden PENDING kalır.
[Nihai kalite kanıtı](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-quality.md).

### HARDWARE — Owner profilinin performans özeti (HW-17 / PERF-21)

Durum: IMPLEMENTED — gerçek Auth/Hardware/Performance/Gateway tüketici HTTP kabulü PASS
Sorumlu: Alper
Tüketici servisler: Frontend / owner donanım profili tüketicileri

#### Endpoint
GET /api/v1/hardware/profiles/{profileId}/performance-summary

#### Yetkilendirme
Doğrulanmış kullanıcı (`at+jwt`); yalnız profil sahibi. Anonim 401, kullanıcı dışı principal 403;
yabancı/olmayan profil aynı 404. Sahiplik dış çağrıdan önce ve sonra kontrol edilir.
Hesap kimliği yalnız CurrentActor'dan alınır; istemci `accountId` göndermez.

#### Path/Query Parameters
- profileId: UUID, zorunlu; query parametresi yok.

#### Request Body
Yok.

#### Response — 200
```json
{
  "hardwareProfileId": "UUID",
  "sessionCount": 1,
  "sampleCount": 1,
  "lastMeasuredAt": "2026-01-01T10:00:00Z",
  "metrics": [{ "metric": "FPS", "unit": "FPS", "count": 1, "sessionCount": 1,
    "avg": 60.0, "min": 60.0, "max": 60.0,
    "firstAt": "2026-01-01T10:00:00Z", "lastAt": "2026-01-01T10:00:00Z" }]
}
```
Yalnız bu hesabın bu profille **tamamlanmış** oturumları. Ölçüm yoksa `sampleCount=0`, `metrics=[]`,
`lastMeasuredAt=null`; tamamlanmış ölçümsüz oturumlar `sessionCount` içinde kalır.
Ham örnek, oyun/oturum/cihaz/kullanıcı kimliği veya başlık dönmez. `Cache-Control: no-store, private`.
Performance yanıtında profil bağı, tipler, kanonik metrik/birim, sayaç toplamları ve zamanlar doğrulanır;
bozuk veya erişilemeyen yanıt boş başarıya çevrilmez.

#### Hata Durumları
- 400: Geçersiz UUID (`INVALID_REQUEST`).
- 401/403: Kimlik/yetki reddi; silinmiş hesap eski JWT ile devam edemez.
- 404: Yabancı/olmayan veya okuma sırasında silinen profil (`HARDWARE_NOT_FOUND`).
- 503: Auth/Performance kesintisi, eksik credential/scope, redirect veya bozuk/aşırı büyük yanıt
  (`PERFORMANCE_SERVICE_UNAVAILABLE`, `Retry-After: 30`).
- 500: Beklenmeyen yerel hata.

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/profiles/{profileId}/performance-summary`.
Diğer mikroservisler: Hardware → Auth `/internal/v1/service-tokens` (mevcut Hardware credential,
`audience=performance-service`, doğrulanmış `accountId`); ardından Performance
`GET /internal/v1/accounts/{accountId}/performance-summary?hardwareProfileId={profileId}`.
Her okumada yeni `summary:read` token'ı; token/veri önbelleği, redirect veya otomatik retry yok.
HTTP sırasında DB transaction tutulmaz. Yeni ENV/migration/bağımlılık yok.

#### Test Durumu
INTEGRATION — adapter loopback HTTP, owner/IDOR/503/okuma sırasında silme regresyonları PASS;
gerçek Auth/Hardware/Performance/Gateway kabulü 28/28 PASS. Tamamlanmış v2 ölçümler, aktif oturumun dışlanması,
başka hesabın ölçümsüz oturumu ve silme sonrası güncellik doğrulandı. Game yalnız dar katalog fixture'ıdır;
gerçek Game/ortak DEV/TLS/tarayıcı kabulü iddia edilmez.
[Kanıt](../docs-hardware/integration/performance-profile-summary.md).

### HARDWARE — Kampanya forumu: gönderi oluştur, listele, detay

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

Kullanıcı gönderisi tabanlı kampanya/indirim forumu (yeni bounded context). Eski `/api/v1/hardware/campaigns`
(admin kataloğu) uçları değişmedi. Bu uçlar `sourceUrl` adresini çağırmaz; dış çağrıyı yalnız aşağıdaki
`link-preview` ucu, izin listesindeki mağazalara yapar. `authorId` gövdeden alınmaz, doğrulanmış principal'dan gelir ve
yanıtta açılmaz (yalnız `mine`).

#### Endpoint
POST /api/v1/hardware/deal-posts
GET /api/v1/hardware/deal-posts
GET /api/v1/hardware/deal-posts/{id}

#### Yetkilendirme
Authenticated (owner token; okumalar da oturum gerektirir).

#### Path Parameters
- id: UUID, zorunlu (detay)

#### Query Parameters (liste)
- sort: `NEW` | `POPULAR` | `COMMENTED`, opsiyonel, varsayılan `NEW`. `POPULAR` son 7 günü sıralar
  (`(upvote − downvote)*2 + yorum`); tüm sıralamalar `createdAt DESC, id DESC` ile kararlıdır.
- category: `HARDWARE|SOFTWARE|GAMES|PHONES_TABLETS|CLOTHING|GROCERY|HOME|SERVICES|OTHER`, opsiyonel
- q: string, opsiyonel, en çok 80 karakter (başlık/metinde büyük-küçük harf duyarsız arama)
- page: int, opsiyonel, 0–10000, varsayılan 0
- size: int, opsiyonel, 1–50, varsayılan 20

#### Request Body (oluşturma)
```json
{
  "category": "enum, zorunlu",
  "title": "string 3–160, tek satır, düz metin",
  "body": "string 10–5000, düz metin (< > yasak)",
  "sourceName": "string ≤80, opsiyonel",
  "sourceUrl": "https URL ≤2048, opsiyonel (http, userinfo, IP, localhost, .local/.internal/.lan reddedilir)",
  "oldPrice": "decimal ≥0, ≤2 basamak, opsiyonel",
  "newPrice": "decimal ≥0, ≤2 basamak, opsiyonel",
  "currency": "TRY|USD|EUR|GBP — fiyat varsa zorunlu",
  "endsAt": "ISO-8601, opsiyonel (şimdi−60sn … +366 gün)"
}
```

#### Response — 201 / 200
```json
{
  "id": "uuid", "category": "OTHER", "title": "string", "body": "string",
  "sourceName": "string|null", "sourceUrl": "string|null",
  "oldPrice": "decimal|null", "newPrice": "decimal|null", "currency": "string|null", "endsAt": "instant|null",
  "expired": false, "status": "VISIBLE", "upvoteCount": 0, "downvoteCount": 0, "commentCount": 0,
  "viewerVoted": false, "viewerVote": "UP|DOWN|null", "mine": true, "version": 0, "createdAt": "instant", "updatedAt": "instant",
  "image": { "width": 1200, "height": 800, "mimeType": "image/jpeg", "version": 0 }
}
```
`viewerVoted` yalnız `viewerVote=UP` iken `true`dur (geriye uyum).
`image` görsel yoksa `null`dır (V195 öncesi gönderiler görselsizdir). Görsel baytları `GET .../{id}/image` ile alınır; `image.version` önbellek anahtarıdır.
Liste yanıtı: `{ "items": [<yukarıdaki>], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }`.
`Cache-Control: no-store, private`; oluşturmada `Location`.

#### Hata Durumları
- 400: doğrulama (kategori yok, başlık/metin sınırı, `<`/`>`, güvensiz bağlantı, para birimsiz fiyat, size>50)
- 401: oturum yok
- 404: olmayan/silinmiş gönderi
- 409: aynı kullanıcının aktif gönderisiyle aynı başlık
- 429: dakikalık yazma limiti veya 24 saatte 10 gönderi sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts`.
Diğer mikroservisler: -. Outbox yok. Audit tablosu `hardware_deal_audit` (append-only). Migration V194, V196.

#### Test Durumu
INTEGRATION — `HardwareDealPostControllerTest` (Testcontainers PostgreSQL) PASS; `DealUrlTest` PASS.
2026-11-29 yerel Gateway + Playwright kabulü PASS. İki doğrulanmış oyuncu hesabıyla fiyatlı ve
fiyatsız gönderi oluşturma, detay, kategori, arama ve sıralama doğrulandı. Sayfalama gerçek Gateway
yanıtıyla ve arayüzde tarayıcı senaryosuyla doğrulandı.

### HARDWARE — Kampanya forumu: gönderi güncelle ve sil

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

#### Endpoint
PUT /api/v1/hardware/deal-posts/{id}
DELETE /api/v1/hardware/deal-posts/{id}?postVersion={n}

#### Yetkilendirme
Owner (yalnız gönderi sahibi; başkasının gönderisi 404 döner, varlık sızdırılmaz).

#### Path Parameters
- id: UUID, zorunlu

#### Query Parameters
- postVersion: long ≥0, DELETE için zorunlu

#### Request Body (PUT)
Oluşturma gövdesi + `"postVersion": "long ≥0, zorunlu"`.

#### Response — 200 / 204
PUT: gönderi nesnesi (`version` artar). DELETE: gövde yok; içerik temizlenir, gönderi soft-delete olur.

#### Hata Durumları
- 400: doğrulama
- 401: oturum yok
- 404: sahibi değil veya silinmiş
- 409: sürüm eski
- 429: yazma limiti
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/{id}`.
Diğer mikroservisler: -

#### Test Durumu
INTEGRATION — `HardwareDealPostControllerTest` PASS (owner/IDOR, sürüm çakışması, silinmiş gönderi 404).

### HARDWARE — Kampanya forumu: oy (upvote/downvote)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

Kullanıcı başına gönderi başına bir oy; yön değiştirmek aynı oyu taşır. Geri alınabilir, idempotent. Kendi gönderine oy verilemez.

#### Endpoint
PUT /api/v1/hardware/deal-posts/{id}/vote?direction=UP|DOWN
DELETE /api/v1/hardware/deal-posts/{id}/vote

#### Yetkilendirme
Authenticated

#### Path Parameters
- id: UUID, zorunlu

#### Query Parameters (PUT)
- direction: `UP` | `DOWN`, opsiyonel, varsayılan `UP`

#### Response — 200
```json
{ "voted": true, "upvoteCount": 1, "downvoteCount": 0, "viewerVote": "UP|DOWN|null" }
```

#### Hata Durumları
- 400: kendi gönderisine oy veya geçersiz `direction`
- 401: oturum yok
- 404: olmayan/silinmiş/görünmez gönderi
- 429: yazma limiti
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/{id}/vote`.
Diğer mikroservisler: -. Audit: `VOTE_POST` (`USER_DEAL_VOTE_UP|DOWN`). Migration V196.

#### Test Durumu
INTEGRATION — `HardwareDealPostControllerTest` PASS (idempotent oy, yön değiştirme, geri alma, self-vote 400, geçersiz yön 400).
Gerçek Gateway + Playwright (2026-11-30) ile ikinci hesap üzerinden iki oy yönü, yön değiştirme ve oyu geri alma doğrulandı.

### HARDWARE — Kampanya forumu: yorumlar ve yanıtlar

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

Yanıtlar yalnız bir seviyedir (yanıta yanıt yok); kök yorum başına en çok 100 yanıt.
Silinen kök yorum, görünür yanıtı varsa `deleted=true, body=null, authorId=null` yer tutucu olarak döner; silinen yorum yazarını ele vermez.

#### Endpoint
GET /api/v1/hardware/deal-posts/{id}/comments
POST /api/v1/hardware/deal-posts/{id}/comments
DELETE /api/v1/hardware/deal-posts/{id}/comments/{commentId}?commentVersion={n}

#### Yetkilendirme
Authenticated; DELETE yalnız yorum sahibi (Owner).

#### Path Parameters
- id: UUID, zorunlu
- commentId: UUID, DELETE için zorunlu

#### Query Parameters
- page: int 0–10000, varsayılan 0; size: int 1–50, varsayılan 20 (GET)
- commentVersion: long ≥0, DELETE için zorunlu

#### Request Body (POST)
```json
{ "body": "string 1–2000, düz metin", "parentId": "uuid, opsiyonel (kök yorum)" }
```

#### Response — 200 / 201 / 204
```json
{
  "items": [
    { "id": "uuid", "parentId": null, "authorId": "uuid|null", "body": "string|null", "deleted": false, "mine": false,
      "version": 0, "createdAt": "instant",
      "replies": [ { "id": "uuid", "parentId": "uuid", "authorId": "uuid", "body": "string" } ] }
  ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
}
```
POST 201 tek yorum nesnesi döner (`authorId` çağıranın UUID'si, `mine=true`). `authorId` yalnız görünür yorumda dolar, silinmiş yorumda null'dır; istemci ad/avatarı User `POST /api/v1/user/profiles/batch` ile çözer. Gönderi yanıtlarında yazar kimliği hâlâ yoktur. Silme yetkisi (`mine`, yalnız sahibi) değişmedi. `commentCount` gönderide atomik güncellenir.

#### Hata Durumları
- 400: doğrulama, yanıta yanıt
- 401: oturum yok
- 404: olmayan gönderi/üst yorum, sahibi olmayan silme
- 409: sürüm eski, yanıt sınırı (100)
- 429: yazma limiti
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/{id}/comments`.
Diğer mikroservisler: -

#### Test Durumu
INTEGRATION — `HardwareDealPostControllerTest` (kök/yanıt, derinlik 400, sayaçlar, owner silme, görünür yorumda authorId, silinmişte null). 2026-12-17 (BE-07): `node pre-push/ci/backend.mjs --modules services/hardware-service` EXIT 0, 744 test PASS, BUILD SUCCESS, değişen satır kapsamı 351/351; pre-push/Sonar çalıştırılmadı.

### HARDWARE — Kampanya forumu: raporlama

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

Raporlar kaydedilir (`PENDING`); moderasyon uçları bu görevde yoktur (ayrı/admin görevi).

#### Endpoint
POST /api/v1/hardware/deal-posts/{id}/reports
POST /api/v1/hardware/deal-posts/{id}/comments/{commentId}/reports

#### Yetkilendirme
Authenticated

#### Request Body
```json
{ "reason": "EXPIRED|WRONG_INFO|SPAM|SUSPICIOUS_LINK|INAPPROPRIATE|OTHER", "details": "string ≤500, opsiyonel" }
```

#### Response — 201
```json
{ "id": "uuid", "reason": "SPAM", "status": "PENDING", "createdAt": "instant" }
```

#### Hata Durumları
- 400: doğrulama, kendi içeriğini raporlama
- 401: oturum yok
- 404: olmayan/görünmez gönderi veya yorum
- 409: aynı içerik zaten raporlanmış
- 429: yazma limiti
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/{id}/reports`.
Diğer mikroservisler: -

#### Test Durumu
INTEGRATION — `HardwareDealPostControllerTest` PASS (self-report 400, tekrar 409).

### HARDWARE — Kampanya forumu: gönderi görseli

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanyalar sayfası)

Gönderi başına en fazla bir isteğe bağlı görsel. Baytlar `hardware_db` içinde tutulur; sunucu görseli yeniden kodlar
(EXIF/gömülü veri atılır). Yalnız JPEG/PNG kabul edilir (WebP ve SVG desteklenmez), en çok 2 MiB, kenar ≤ 6000 px, toplam ≤ 12 MP.

#### Endpoint
PUT /api/v1/hardware/deal-posts/{id}/image
GET /api/v1/hardware/deal-posts/{id}/image
DELETE /api/v1/hardware/deal-posts/{id}/image

#### Yetkilendirme
PUT/DELETE: Owner (başkasının gönderisi 404 döner; CSRF zorunlu). GET: Authenticated; görünür gönderi herkese, gizli gönderi yalnız sahibine açıktır.

#### Path Parameters
- id: UUID, zorunlu

#### Request Body (PUT)
`multipart/form-data`, tek parça `file` (JPEG/PNG). Değiştirme aynı uçtur; `version` artar.

#### Response — 200 / 204
- PUT 200: `{ "width": 1200, "height": 800, "mimeType": "image/jpeg", "version": 0 }`
- GET 200: görsel baytları; `Cache-Control: no-store, private`, `Content-Disposition: inline`, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`
- DELETE 204: idempotent (görsel yoksa da 204). Gönderi silinince görsel de silinir (CASCADE + servis).

#### Hata Durumları
- 400 `IMAGE_EMPTY`: boş dosya
- 401: oturum yok
- 403: CSRF
- 404: sahibi değil, gönderi yok/silinmiş/gizli veya görsel yok
- 413 `IMAGE_TOO_LARGE`: 2 MiB üstü (tek kaynak `spring.servlet.multipart.max-file-size`); istek gövdesi 2560 KiB'ı (`max-request-size`) aşarsa istek filtresi de 413 döner. Chunked (Content-Length'siz) gövdede sınır akış sırasında Tomcat/multipart ile uygulanır; çok büyük akışta bağlantı kesilebilir
- 415 `IMAGE_UNSUPPORTED_TYPE`: JPEG/PNG dışı (SVG/GIF/WebP, sihirli bayt kontrolü; bildirilen Content-Type'a güvenilmez)
- 422 `IMAGE_CORRUPT` / `IMAGE_DIMENSIONS_EXCEEDED`: bozuk dosya veya boyut sınırı aşımı
- 429: dakikalık yazma limiti veya günde 30 görsel yazma kotası
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/{id}/image`.
Diğer mikroservisler: -. Audit: `PUT_POST_IMAGE`, `DELETE_POST_IMAGE`. Migration V195.

#### Test Durumu
INTEGRATION — `HardwareDealImageControllerTest` (ekle/değiştir/oku/sil, IDOR, misafir, geçersiz tür, boyut, gizli gönderi, gönderi silinince bayt temizliği) ve
`DealImageSanitizerTest` ve `HardwareRequestBodyLimitFilterTest` PASS (2026-11-30). Gerçek Gateway + Playwright ile PNG yükleme, JPEG ile değiştirme, büyütme, kaldırma ve tekrar yükleme doğrulandı. Tarayıcıda örnek 503 yanıtıyla görsel işlemini tekrar deneme ve örnek 401 yanıtıyla oturumu yenileme de sınandı.

### HARDWARE — Kampanya forumu: bağlantı önizlemesi

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Kampanya paylaş/düzenle formu)

Kullanıcının girdiği mağaza bağlantısından OpenGraph başlığı, açıklaması ve görselini okur; form yalnız boş alanları doldurur.
Hiçbir şey saklanmaz. Yalnız izinli mağaza alan adları çağrılır (SECURITY.md §7 izin listesi; `DealLinkAddressPolicy`).

#### Endpoint
POST /api/v1/hardware/deal-posts/link-preview

#### Yetkilendirme
Authenticated (CSRF zorunlu).

#### Request Body
```json
{ "url": "https URL ≤2048, zorunlu" }
```

#### Response — 200
```json
{
  "status": "OK | UNSUPPORTED_HOST | UNAVAILABLE",
  "title": "string ≤160 | null",
  "description": "string ≤1000 | null",
  "image": { "mimeType": "image/jpeg | image/png", "base64": "string" }
}
```
- `UNSUPPORTED_HOST`: mağaza izin listesinde değil; dışarı çağrı yapılmaz. `UNAVAILABLE`: mağaza yanıt vermedi, yönlendirdi veya etiket yok.
- `image` görsel yoksa, görsel sunucusu izinli değilse veya biçim JPEG/PNG değilse `null`dır. Görsel, yükleme ile aynı temizleyiciden geçer (≤ 2 MiB).
- `Cache-Control: no-store, private`.

#### Güvenlik sınırları
Mağaza ve görsel sunucusu için ayrı izin listesi (tam eşleşme veya alt alan adı); yalnız https/443; çözümlenen IP'nin genel adres olması;
yönlendirme takip edilmez; 3 sn bağlantı, 5 sn toplam süre; sayfa 1 MiB, görsel 2 MiB ile sınırlı.

#### Hata Durumları
- 400: boş veya geçersiz URL
- 401: oturum yok
- 403: CSRF
- 429: dakikalık yazma limiti (20/dk, diğer kampanya yazmalarıyla ortak)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: API Gateway → `/api/v1/hardware/deal-posts/link-preview`.
Diğer mikroservisler: -. Dış çağrı: izin listesindeki mağaza ve görsel sunucuları.

#### Test Durumu
UNIT + INTEGRATION — `DealLinkAddressPolicyTest`, `DealLinkHttpClientTest`, `DealLinkMetaParserTest`, `HardwareDealLinkPreviewServiceTest`,
`HardwareDealPostControllerTest` PASS (2026-11-30). Gerçek Gateway + Playwright ile Steam bağlantısı `OK`, desteklenmeyen bağlantı `UNSUPPORTED_HOST` döndürdü. Sabit önizleme verisiyle boş alanların doldurulması ve elle girilen başlığın korunması doğrulandı.

## RECOMMENDATION

Sorumlu: Alper · Gateway: `/api/v1/recommendation/**` · Görevler: REC-

**Ortak kimlik hatası (2026-12-18):** Bearer'sız (ör. süresi dolmuş erişim çerezi) POST/PUT/DELETE artık tüm
uçlarda 401 `AUTHENTICATION_REQUIRED` + `WWW-Authenticate: Bearer` döner; önceden servis CSRF filtresi 403
`ACCESS_DENIED` dönüyor, istemci oturumu yenilemiyordu. Bearer'lı ama yetkisiz istek 403 kalır. Hardware/Performance
ile aynı kural; regresyon testleri `RecommendationApiIntegrationTest.validationBodyLimitRoleAndTokenBoundariesAreEnforced`
(Bearer'sız mutasyon 401, rolsüz Bearer 403) ve `RecommendationSecuritySurfaceTest` (Bearer'sız 401, oturumlu ama CSRF'siz 403).

**REC-13/14 KAPANDI:** `/players` ve `/friends` aşağıda kayıtlıdır. **REC-15 (`/events`) IMPLEMENTED (2026-11-18):**
Event EVT-04 liste ucuna dayanır; katılım/kapasite Event'in `joinable` alanıyla değerlendirilir. Katılım cezası (EVT-10/11) bir katılım kuralıdır, öneri filtresi değildir; cezalı kullanıcıya da öneri yapılır.
[Karar/owner talepleri](../docs-recommendation/decisions/task-04-decisions.md),
[gerçek test kapsamı](../docs-recommendation/testings/task-04-tests.md).

**TASK 1 / LTZ-ALP-REC-01 (2026-11-14):** İş HTTP endpoint'i henüz yoktur.
`RecommendationAlgorithm`, `RecommendationExecutionService` ve analitik portu servis içidir;
public/protected/internal HTTP sözleşmesi olarak kullanılamaz. Bu task hiçbir endpoint eklemedi,
değiştirmedi veya kaldırmadı. Başlangıç güvenlik yüzeyindeki 401/CSRF 403 testleri gerçek
Auth/JWT/RBAC/IDOR veya ProblemDetail iş API'si kabulü değildir.
Kullanıcı kimliği ya da keyfi analitik olay kabul eden geçici bir endpoint açılmadı.
[Sözleşme ve ölçüm anlamları](../docs-recommendation/decisions/task-01-decisions.md),
[test kanıtı](../docs-recommendation/testings/task-01-tests.md).

**TASK 2 (2026-11-14):** Aşağıdaki iş uçları mevcut Auth/JWKS sözleşmesini uygular.
Kullanıcı `at+jwt` (RS256, issuer/audience/zaman/sub, en çok 60 sn TTL + 30 sn saat toleransı)
ve kanonik rollerden biri zorunludur. Cookie yalnız Gateway'de CSRF/Origin kontrolünden sonra
Bearer'a çevrilir; servis cookie/header kimliğine güvenmez. User rızası ve Auth'un hesaba bağlı
Library grant'ının ACTIVE kontrolü her kişisel okumada/yazmada yeniden yapılır.
Bu ACTIVE denetimi oturum introspection değildir; logout/token iptali yerel access token'ın
kısa ömrüyle sınırlıdır. Yanıtlar ve hatalar `Cache-Control: private, no-store` taşır.
16 KiB POST/PUT sınırı; instance başına hesap başına 10 generation/dk, diğer kişisel işlemler
ortak 120/dk; en çok 10000 aktif hesap penceresi. 429/503 `Retry-After: 60` döner.

**Frontend bağlantısı (2026-11-23):** Aşağıdaki kullanıcı uçları `frontend/src/features/recommendation`
(Sana Özel hub, `/for-you/**`, TR `/sana-ozel/**`, noindex) tarafından tüketilir. Rıza kapalıyken her uç
403 `CONSENT_REQUIRED` döner ve bu çağrı kişisel geçmişi siler; frontend önce User `GET /user/me/consents`
okur, rıza yoksa hiçbir recommendation çağrısı yapmadan rıza kapısını gösterir (`PUT /user/me/consents`).
Skor yüzde olarak gösterilmez; `reasonCode` kişisel önerilerde `GENRE_RATING_AFFINITY`, katalog önerilerinde `CATALOG_DISCOVERY` olur; UI yalnız sıra ve
`matchedGenres`/ortak tür-platform gerekçesini gösterir. Etkinlik `sharedGenres`/`sharedPlatforms` kodları
`[a-z0-9]` normalize gelir; frontend bunları yerelleştirilmiş etiketlerle normalize ederek eşler.
Frontend Test Durumu: Vitest (`features/recommendation/**/*.test.ts(x)`: api/guard/filtre/adapter/cache,
feedback hook, rıza kapısı, değerlendirme sonucu, uyumlu oyun kartı, hata bileşeni, rehber, arkadaş isteği,
etkinlik kartı, oyun ekranı) ve Playwright `frontend/e2e/recommendation.spec.ts` (Gateway stub'lı) PASS.
Canlı tarayıcı doğrulaması (2026-11-30): gerçek Gateway ile rıza, üç türde öneri oluşturma, geri bildirim ve geçmiş,
donanım önerisi ve değerlendirmesi, LTZ Rehber, oyuncu/arkadaş önerisi ve etkinlik katılımı geçti.

### RECOMMENDATION — Kişisel tür önerisi üret (REC-01/04/16/17)

Durum: IMPLEMENTED — rules-v1 dört sinyalin tamamını kullanır (tür, kişisel puan REC-03, favori ve tamamlanan benzerliği REC-02/05); yanıt 50 aday/tür penceresi nedeniyle PARTIAL kalır
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
POST /api/v1/recommendation/games

#### Yetkilendirme
Owner — kimlik yalnız doğrulanmış `sub`; PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN.
User recommendation rızası ve Auth'ta ACTIVE hesap gerekir. Başka kullanıcı parametresi yoktur.

#### Request Body
`{ "genre": "rpg", "platform": "win", "size": 20 }`
Üç alan opsiyonel; size varsayılan 20, 1–50. Genre/platform boş olamaz, en çok 64 karakter;
kontrol karakterleri ve bilinmeyen JSON alanları reddedilir. Genre/platform sunucuda küçük harfe normalize edilir
(`RPG` = `rpg`); platform Game katalog terim kodudur (Windows için `win`). Favori türü olan kullanıcıda genre filtresi
tercihlerle kesişir. Favori türü olmayan kullanıcıda genre ve platform filtreleri doğrudan kataloğa uygulanır.
Sistem uygunluğu filtresi henüz yoktur; destekleniyormuş gibi kabul edilmez.

#### Response — 200
`{runId, algorithmVersion, createdAt, status, genre, platform, items, limitations}`.
Item: `{itemId, gameId, score, rank, reasonCode, contribution, matchedGenres}`.
`score` ve `contribution`; tür yakınlığı (%20), kişisel puan (%30), favori benzerliği (%40) ve tamamlanan benzerliği (%10) katkılarının toplamıdır; sinyali 0 olan katkı eklenmez.
Favori/tamamlanan benzerliği: Library `recommendation-signals` (servis token'ı, en çok 10 sayfa/500 kayıt) favori ve tamamlanan oyun kümelerini verir; Game GAME-15 toplu metadata (100'lük gruplar) görünür oyunların türlerini verir. Bir türün payı, kümedeki görünür oyunların o türü taşıma oranıdır (0..10000); adayın yakınlığı eşleşen türlerinin payının ortalamasıdır (payı olmayan tür 0). Yetişkin/gizli oyun paydaya girmez. Boş kümede Game çağrılmaz; aday yoksa Library/Game okunmaz.
`reasonCode` kişisel önerilerde `GENRE_RATING_AFFINITY`, katalog sırasıyla gelen önerilerde `CATALOG_DISCOVERY` olur. Katalog önerilerinde `matchedGenres` boştur ve skor Game kataloğunun sırasını korur. UI skor yüzdesi göstermez.
Kişisel puan: kullanıcının Review puanları (`GET /api/v1/review/ratings/mine`, en çok 10 sayfa/500 puan) Game GAME-15 tür kodlarıyla eşleştirilir; tür ortalaması 5 altındaysa 0, 10 ortalama 10000. Adayın puan yakınlığı eşleşen türlerinin ortalamasıdır (puanlanmamış tür 0). Aday yoksa Review çağrılmaz.
gameId kanonik UUID'dir. `status=PARTIAL` veya `EMPTY`; 50 aday/tür penceresi limitations içinde
`BOUNDED_DISCOVERY_50_PER_GENRE` olarak belirtilir (`PERSONAL_RATINGS_UNAVAILABLE`, `FAVORITE_SIMILARITY_UNAVAILABLE` ve
`COMPLETED_SIMILARITY_UNAVAILABLE` artık dönmez). Skor katkı toplamıdır; hassas ham liste yoktur.
User türleri en çok 10; her tür için filtreli Game discovery ilk 50, toplam en çok 500 aday.
Favori türü olmayan kullanıcıda Game discovery seçilen filtrelerle popülerlik sırasındaki ilk 50 oyunu tarar.
Bu listede `BOUNDED_CATALOG_DISCOVERY_50` kullanılır. Kişisel puanlar ve tür benzerliği katalog sıralamasına katılmaz.
Library favorite/completed kimlikleri ve NOT_INTERESTED feedback tekrar öneriden dışlanır
(dışlama ayrıdır; benzerlik sinyali yukarıdaki tür paylarından gelir). MAIN_GAME ve doğrulanmış adult=false
dışındaki adaylar elenir. Kataloğa göre üretilen öneriler de aynı dışlama kurallarına tabidir.
Sonuç 30 günlük owner geçmişine aynı transaction'da kaydedilir; hesap başına en çok 500 canlı run.

#### Hata Durumları
- 400: INVALID_REQUEST; size/filtre/JSON doğrulaması
- 401: AUTHENTICATION_REQUIRED; eksik/geçersiz token
- 403: ACCESS_DENIED / CONSENT_REQUIRED / SOURCE_ACCESS_DENIED
- 429: RATE_LIMITED / HISTORY_LIMIT_REACHED
- 503: SOURCE_UNAVAILABLE / RECOMMENDATION_UNAVAILABLE / RECOMMENDATION_BUSY

#### Bağlantı
Frontend: `features/recommendation/services/recommendation-api.ts` `generateGames`; `/for-you/games` (`games-screen.tsx`) yalnız kullanıcı "Öneri oluştur"a basınca çağırır (sayfa açılışında POST yok, çift tıklama kilidi).
Diğer servisler: User me/consents + me, Auth account-bound Library grant, Library signals,
Game filtreli discovery, Review `ratings/mine` (kullanıcı token'ı) ve Game GAME-15 toplu metadata; sabit origin, bounded JSON,
3000/5000 ms timeout, redirect/retry yok. Review veya Game puan/tür okuması başarısızsa istek 503 SOURCE_UNAVAILABLE ile durur
(puansız sıralama sessizce üretilmez). Library ikinci kez okunur (servis token'ı + signals) ve Game toplu metadata
çağrılır; bunlardan biri hata verirse de aynı şekilde 503 SOURCE_UNAVAILABLE/403 SOURCE_ACCESS_DENIED döner.

#### Test Durumu
UNIT + INTEGRATION — gerçek Auth issuer/JWKS + Recommendation/PostgreSQL; kaynaklar contract fixture.
REC-02/05 birim testleri (HttpLibraryTasteSourceTest, PersonalizedRatingWeightTest) geçti; güncellenen entegrasyon testi
(skor 7000, 22 istek) PostgreSQL olmadığı için çalıştırılamadı: NOT VERIFIED.
Gerçek User/Library/Game/Review servisleriyle tam E2E NOT VERIFIED. [Kanıt](../docs-recommendation/testings/task-02-tests.md).
REC-03 birim testleri geçti (HttpPersonalRatingSourceTest 6, PersonalizedRatingWeightTest 2, HttpGameMetadataSourceTest 3). RecommendationApiIntegrationTest fixture'ı Review `ratings/mine` (boş sayfa) ile güncellendi; PostgreSQL gerektiren bu IT bu oturumda KOŞULMADI.
2026-12-18: `RecommendationApiIntegrationTest` dahil tüm Recommendation testleri backend kapısında gerçek PostgreSQL ile PASS (146 test, 0 hata). Süresi dolmuş oturumda `POST /games` 401 → yenileme → 200 gerçek tarayıcıda doğrulandı.

### RECOMMENDATION — Benzer oyuncu ve arkadaş önerisi (REC-13/14)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
GET /api/v1/recommendation/players (REC-13, SIMILAR_PLAYERS)
GET /api/v1/recommendation/friends (REC-14, FRIEND_SUGGESTIONS)

#### Yetkilendirme
Owner — kullanıcı JWT'si, PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rolü, User önerilere
açık rızası ve Auth ACTIVE grant'i. İzleyici kimliği yalnız token'dan gelir; istemci userId veya
`excludeFriends` veremez (bilinmeyen parametreler yok sayılır). Servis token'ı 401.

#### Path/Query Parameters
- size: 1–20, varsayılan 10
- genre, platform: opsiyonel, boş olmayan ≤64 karakter; User aday sorgusuna süzgeç olarak iletilir

#### Response — 200
`{kind,algorithmVersion:"player-affinity-v1",createdAt,items:[{userId,score:1..10000,sharedGenres,sharedPlatforms,sharedPlayerTypes}],limitations:[]}`.
Üçüncü kişiye yalnız kimlik, skor ve izleyiciyle ORTAK sinyaller döner (ham tercih dönmez).
Skor: tamsayı Jaccard yüzdesi × ağırlık; players tür/platform/tip 60/20/20 (en az bir ortak tür),
friends 40/40/20 (ortak tür VE ortak platform şart). Sıralama skor azalan, sonra userId.
Stateless: run/geçmiş yazılmaz. `limitations`: `VIEWER_PREFERENCES_MISSING` (izleyicinin tercihi yok, aday sorulmaz),
`CANDIDATE_SCAN_TRUNCATED` (en çok 4×50 aday taranabildi).
Aday havuzu User `GET /internal/v1/accounts/{accountId}/recommendation-candidates?excludeFriends=true`
ile gelir; rıza/ACTIVE/onboarding/engel/arkadaş süzgeçleri User tarafındadır (candidates:read, hesaba bağlı token).
`/friends` ayrıca izleyiciyle arasında bekleyen (PENDING) arkadaşlık isteği olan kişileri iki yönde de dışlar (2026-12-18):
Social `GET /api/v1/social/friend-requests/incoming` ve `/outgoing` (izleyicinin kullanıcı token'ı, `limit=50`, imleçle en çok 10 sayfa).
`/players` Social'ı çağırmaz.

#### Hata Durumları
400 geçersiz size/genre/platform; 401 kimlik; 403 rol/rıza/hesap veya User erişim reddi;
429 oran sınırı (öneri üretim kovasını paylaşır, dk'da 10); 503 User kaynağı kullanılamıyor/bozuk
yanıt (kendini aday döndürme dahil, fail-closed); `/friends` için ayrıca Social bekleyen istek listesi kullanılamıyor,
sözleşme dışı (status PENDING değil, izleyici alanı tutmuyor, bozuk imleç) ya da 10×50 sınırını aşıyor (fail-closed, yeniden deneme yok).

#### Bağlantı
Frontend: `recommendation-api.ts` `similarPlayers`/`friendSuggestions`; `/for-you/players`, `/for-you/friends` ve Arkadaşlar sayfasındaki `FriendSuggestions compact`. Profil kartları User `POST /user/profiles/batch`, arkadaşlık isteği Social `POST /social/friend-requests` ile.
Diğer servisler: User (viewer `/api/v1/user/me` + aday uç noktası),
Auth (service token), Social (`/friends` için bekleyen istekler; `SOCIAL_SERVICE_URL` Compose ortak ENV'de zaten tanımlı, yeni ENV yok).
Not: Social kaydının tüketici listesine Recommendation eklenmelidir (Social bölümü Umut'a aittir; burada düzenlenmedi).

#### Test Durumu
INTEGRATION (gerçek Auth JWT, JDK HttpServer User fixture'ı) — skor/sıralama, ortak sinyal, platform şartı,
rıza reddi, boş tercih, kaynak hataları, kendini aday döndürme, doğrulama 400, kesilme, 401, kota 429. Recommendation 88 test PASS.
UNIT (2026-12-18) — `PlayerRecommendationServiceTest` (3: iki yönlü bekleyen istek dışlanır, `/players` Social'ı çağırmaz, Social hatası 503)
ve `HttpSocialRelationSourceTest` (5: sayfalama/imleç kodlama, gelen/giden URI ve kullanıcı token'ı, sözleşme ihlali, sayfa sınırı, erişilemeyen Social) PASS.
INTEGRATION `RecommendationApiIntegrationTest` Social fixture'ıyla (gelen/giden `?limit=50`, kullanıcı token'ı) PASS — 2026-12-18 backend kapısı: 146 test, 0 hata, coverage %97,06.
CANLI (2026-12-18, DEV yığını, sentetik demo hesabı): `/friends` 200 (10 öneri); öneri listesindeki bir oyuncuya Social'dan istek gönderilince o oyuncu `/friends` yanıtından çıktı (10 → 9), istek iptal edilince geri geldi. DEV verisi eski hâline döndürüldü.

### RECOMMENDATION — Yaklaşan etkinlik önerisi (REC-15)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
GET /api/v1/recommendation/events

#### Yetkilendirme
Owner — kullanıcı JWT'si, PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rolü, User önerilere açık rızası.
İzleyici kimliği yalnız token'dan gelir; istemci userId/eventId veremez. Servis token'ı 401.

#### Path/Query Parameters
- size: 1–20, varsayılan 10

#### Response — 200 (`Cache-Control: private, no-store`)
`{algorithmVersion:"event-affinity-v1",createdAt,items:[{eventId,type,title,startsAt,endsAt,gameId|null,score:1..10000,sharedGenres,sharedPlatforms}],limitations:[]}`.
Akış: oran sınırı (üretim kovası) → rıza → User tercihi (`/api/v1/user/me`: favoriteGenres/favoritePlatforms) → Event
`GET /api/v1/event/events` (EVT-04, kullanıcı token'ı, size 50, en çok 4 sayfa, yaklaşana göre artan) → bağlı oyunların türleri
Game GAME-15 toplu metadata ile (görünmeyen/yetişkin oyuna bağlı etkinlik önerilmez).
Yalnız PLANNED/ACTIVE ve bitmemiş (`endsAt` > şimdi) etkinlik; izleyicinin kendi düzenlediği etkinlik hariç. Event'in izleyici için hesapladığı
`joinable` alanı `false` olan (izleyici zaten katılmış, etkinlik dolu) etkinlik önerilmez; Event yanıtındaki `capacity`/`participantCount`/`remainingCapacity`/
`viewerParticipation`/`joinable` sıkı doğrulanır (eksik veya bozuk alan 503). Skor: tür 60 / platform 40
tamsayı Jaccard yüzdesi (tür etkinliğin bağlı oyununun türünden, platform etkinliğin kendi alanından; küçük harf ve harf/rakam dışı
karakterler atılarak eşlenir). Ortak tür veya platform yoksa etkinlik çıkarılır. Sıralama skor azalan, `startsAt`, `eventId`.
İzleyicinin engellediği kullanıcıların düzenlediği etkinlikler önerilmez (2026-12-18): Social `GET /api/v1/social/blocks`
(izleyicinin kullanıcı token'ı, `limit=50`, imleçle en çok 10 sayfa). Ters yön (düzenleyenin izleyiciyi engellemesi) Social'ın
kullanıcı sözleşmesinde görünmez; Recommendation için servis-servis engel kontrolü olmadığından BLOCKED (Social/Auth değişikliği gerekir).
Stateless: run/geçmiş yazılmaz; organizerId dönmez. Katılım cezası öneriyi etkilemez (cezalı kullanıcıya da öneri yapılır; ceza katılımda Event'te uygulanır). Katılım ve kapasite Event'ten okunur; öneri rezervasyon değildir, katılımda kapasite Event'te yeniden denetlenir. `limitations` yalnız aşağıdakilerden oluşur:
`VIEWER_PREFERENCES_MISSING` (tercih yok, Event çağrılmaz), `EVENT_SCAN_TRUNCATED` (4×50 etkinlik sınırına ulaşıldı).

#### Hata Durumları
400 geçersiz size; 401 kimlik; 403 rol/rıza veya Event/User erişim reddi; 429 oran sınırı (öneri üretim kovası, dk'da 10);
503 User/Event/Game/Social kaynağı kullanılamıyor veya bozuk yanıt; Social engel listesi 10×50 sınırını aşıyor (fail-closed, boş liste sayılmaz; yeniden deneme yok).

#### Bağlantı
Frontend: `recommendation-api.ts` `events`; `/for-you/events` ve hub önizlemesi. Katıl düğmesi Event `POST /api/v1/event/events/{id}/participations` çağırır; etkinlik detay rotası frontend'de olmadığı için detay linki yok (BLOCKED).
Diğer servisler: User (viewer), Event (liste, EVT-04), Game (GAME-15 toplu metadata), Social (izleyicinin engel listesi).
Yeni ENV/migration yok (`EVENT_SERVICE_URL` Compose'ta zaten tanımlı). Eligibility Event'in liste alanlarından gelir
(bkz. docs-recommendation/integration/dependencies/done/event-service-requests.md).

#### Test Durumu
UNIT — EventRecommendationServiceTest (6) ve HttpEventDiscoverySourceTest (5) PASS, 2026-11-18 (süzme, dolu/katılmış/joinable=false elenir, sınırsız kapasite,
sıralama, tercih yok, rıza/kaynak hatası, sayfalama/kesilme, bozuk veya eksik katılım alanı 503). Gerçek Event/Auth/Game ile E2E ve PostgreSQL gerektiren entegrasyon testi NOT VERIFIED / yazılmadı.
UNIT (2026-12-18) — EventRecommendationServiceTest 8 test PASS (engellenen düzenleyicinin etkinliği elenir, düzenleyicisiz etkinlik korunur, Social 503 çalışmayı durdurur).
CANLI (2026-12-18, DEV yığını): `/events` 200, 3 öneri, `limitations` boş; Social `blocks` 200 ile birlikte çağrıldı, servis logunda hata yok. Ters yön (düzenleyicinin izleyiciyi engellemesi) BLOCKED: Social'da Recommendation için uygun uç yok.

### RECOMMENDATION — Donanıma uygun oyun önerisi (REC-06/16)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Yok (frontend istemcisi 2026-12-19'da kaldırıldı; backend sözleşmesi korunur)

#### Endpoint
GET /api/v1/recommendation/games/hardware-compatible

#### Yetkilendirme
Owner — kullanıcı JWT'si, PLAYER/CONTENT_CREATOR/GAME_DEVELOPER/MODERATOR/ADMIN rolü, User önerilere açık rızası ve
Auth ACTIVE grant'i. Donanım profili sahipliği Hardware'de kullanıcı token'ıyla doğrulanır (yabancı profil 404). Servis token'ı 401.

#### Path/Query Parameters
- profileId: zorunlu UUID (owner donanım profili)
- platform: zorunlu, Game gereksinim platformu (ör. windows); boş olmayan ≤64 karakter. Katalog keşfinde Windows için `win`, gereksinim sorgusunda `windows` kullanılır.
- genre: opsiyonel tür süzgeci; genre ve platform sunucuda küçük harfe normalize edilir. Favori türü olan kullanıcıda tercihlerle kesişir. Profilde favori tür yoksa doğrudan kataloğa uygulanır.
- size: 1–20, varsayılan 10

#### Response — 200 (`Cache-Control: private, no-store`)
`{algorithmVersion:"hardware-compatible-v1",createdAt,hardwareProfileId,platform,items:[{gameId,affinity:1..10000,matchedGenres,compatibility,reason}],excludedBelowMinimum,limitations:[]}`.
Akış: oran sınırı (üretim kovası) → rıza → owner profil → seçilen platformdan en çok 50 aday. Favori tür varsa en yüksek tür yakınlığı (eşitlikte gameId), favori tür yoksa Game kataloğunun popülerlik sırası kullanılır. Library favori/tamamlananlar ve NOT_INTERESTED seçimleri dışlanır.
→ Game toplu metadata (tek çağrı) → MİNİMUM gereksinim değerlendirmesi. Minimumu KANITLI karşılamayan (BELOW) oyun listeden çıkar ve
`excludedBelowMinimum` sayılır. `compatibility`: `MEETS_MINIMUM_COMPUTE` (CPU/GPU tam model eşleşmesi + RAM kanıtlı) önce, `UNKNOWN`
(bilinen uyumsuzluk yok ama kanıtlı değil; `reason` MINIMUM_NOT_PROVEN | REQUIREMENTS_MISSING) sonra; her grupta affinity azalan, sonra gameId.
Marka/model sıralaması uydurulmaz; "UNKNOWN uyumsuz demek değildir". Stateless: run/geçmiş yazılmaz.
`limitations`: DECLARED_TECHNICAL_DATA_ONLY, OS_DRIVERS_AND_FREE_SPACE_NOT_VERIFIED, NO_CPU_GPU_MODEL_PERFORMANCE_ORDER,
UNKNOWN_IS_NOT_KNOWN_INCOMPATIBLE, SOME_CANDIDATES_UNAVAILABLE, SOME_REQUIREMENTS_MISSING. Tek oyun değerlendirmesi
(`POST /hardware/assessments`) hâlâ ayrı uçtur ve `NO_CATALOG_WIDE_HARDWARE_FILTER` notunu bu uç kapatmıştır.

#### Hata Durumları
400 eksik/bozuk profileId, platform, size, genre; 401 kimlik; 403 rol/rıza/hesap veya kaynak erişim reddi; 404 yabancı/yok profil;
429 oran sınırı; 503 Hardware/User/Library/Game kaynağı kullanılamıyor ya da bozuk yanıt (fail-closed, kısmi sonuç yok).

#### Bağlantı
Frontend: Donanıma uygun oyun listesi geçici olarak kapalı. `/for-you/hardware` Sana Özel ana sayfasına yönlendirir. Kullanılmayan liste ekranı ve kartı (`hardware-screen`, `compatible-game-card`) 2026-12-18'de silindi. UI tüketicisi olmadığı için `recommendation-api.ts` içindeki `hardwareCompatible` istemcisi, `parseHardwareCompatible` ayrıştırıcısı, ilgili tipler ve yalnız bu uca ait iki sınırlama çevirisi 2026-12-19'da frontendden kaldırıldı. Backend uç noktası ve sözleşmesi değişmedi; ekran yeniden açılırsa istemci bu kayda göre yeniden yazılır.
Hardware (profil batch), User (`/user/me`, rıza), Game (keşif + herkese açık `POST /api/v1/game/games/recommendation-metadata/batch`, GAME-15; servis token'ı gerekmez, tek toplu çağrı),
Library (sinyaller). Game alanları `{value,state}` gelir; yalnız `AVAILABLE` değer kullanılır, `UNKNOWN`/`UNCOMPARABLE` uyumluluğu UNKNOWN bırakır;
`adult=true` veya `visible=false` oyun elenir (unavailable sayılır).

#### Test Durumu
UNIT/INTEGRATION — `HardwareCompatibleGameServiceTest` (sıralama, BELOW eleme, NOT_INTERESTED, boyut/eşitlik, boş aday, doğrulama,
rıza/yabancı profil/Game 503 fail-closed, favori türü olmadan Windows katalog adayları), `HttpGameMetadataSourceTest` (şema/kimlik/mükerrer/platform doğrulaması),
`RecommendationApiIntegrationTest` (401/rol/400 kaynak çağrısından önce). Birleşik tür havuzunda aday sınırı regresyonu
ve servis pre-push PASS (2026-11-30). Canlı Gateway + Playwright ile üç tür tercihli test hesabında oyun listesi ve ayrıntılı değerlendirme doğrulandı.

### RECOMMENDATION — Öneri geçmişi (REC-18)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
GET /api/v1/recommendation/runs

#### Yetkilendirme
Owner — yukarıdaki kullanıcı JWT/rol/rıza/ACTIVE kuralları; sorguda userId yoktur.

#### Path/Query Parameters
- size: 1–20, varsayılan 20
- beforeRunId: opsiyonel UUID; yalnız sahibinin süresi dolmamış run'ı

#### Response — 200
`{items:[{runId,algorithmVersion,createdAt,genre:string|null,platform:string|null,resultCount}],nextCursor:UUID|null}`.
`genre`/`platform` çalışmada kullanılan filtrelerdir (mevcut `recommendation_runs` kolonları; filtresiz çalışmada null). Alanlar 2026-12-18'de eklendi; geriye uyumlu ekleme, migration yok.
Cursor `(created_at,id)` azalan sıralı; sonradan yeni run eklenmesi devam sayfasını kaydırmaz.
Expired run'lar sorgudan çıkarılır; rıza geri çekildiği fark edilirse kişisel geçmiş kalıcı silinir.

#### Hata Durumları
400 geçersiz size/UUID; 401 kimlik; 403 rol/rıza/hesap; 404 başka owner/geçersiz cursor;
429 oran sınırı; 503 kaynak/DB kullanılamıyor.

#### Bağlantı
Frontend: `recommendation-api.ts` `listRuns`; `/for-you/history` (cursor ile "Daha fazla"; satırda kullanılan filtreler kısaca gösterilir) ve `/for-you/games` açılışında `size=1` ile son çalışma.
Diğer servisler: User consent + Auth ACTIVE grant kontrolü; veri yalnız recommendation_db.

#### Test Durumu
UNIT + INTEGRATION — A/B, cursor izolasyonu, ekleme sırasında stabil sayfalama, retention. Filtre alanları için
`RecommendationApiIntegrationTest.missingFavoriteGenresUsesCatalogOrderAndSavesRealItems` PASS (2026-12-18 backend kapısı, 146 test). CANLI: geçmiş satırları `genre`/`platform` taşıyor ve gerçek tarayıcıda "Filtreler: …" olarak görünüyor.
Frontend `run-history-screen.test.tsx` ve `response-guards.test.ts` PASS (2026-12-18).

### RECOMMENDATION — Run ve açıklamaları (REC-17/18)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
GET /api/v1/recommendation/runs/{runId}

#### Yetkilendirme
Owner — kullanıcı JWT/rol/rıza/ACTIVE; sahiplik SQL'de user_id=sub ile uygulanır.

#### Path/Query Parameters
runId: UUID, zorunlu.

#### Response — 200
Generation ile aynı `RecommendationRunResponse`; en çok 50 öğe, kaydedilmiş sıra ve algoritma
sürümü. Katalog önerileri `CATALOG_DISCOVERY` gerekçesiyle, kişisel öneriler eşleşen tür kodlarıyla gösterilir.
Güncel oyun içeriği veya FPS garantisi yoktur.

#### Hata Durumları
400 UUID; 401 kimlik; 403 rol/rıza/hesap; 404 yok/başkasına ait/expired (aynı hata);
429 oran sınırı; 503 kaynak/DB hatası.

#### Bağlantı
Frontend: `recommendation-api.ts` `getRun`; `/for-you/history/[runId]` (404 → süresi dolmuş/bulunamadı) ve son çalışma görünümü.
Diğer servisler: User consent + Auth ACTIVE; kişisel geçmiş başka DB'den okunmaz.

#### Test Durumu
UNIT + INTEGRATION — owner read, BOLA 404, açıklama/score tutarlılığı, rıza sonrası silme.

### RECOMMENDATION — Geri bildirim durumunu oku (REC-19)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
GET /api/v1/recommendation/runs/{runId}/items/{itemId}/feedback

#### Yetkilendirme
Owner — run ve item birlikte doğrulanır; kullanıcı JWT/rol/rıza/ACTIVE gerekir.

#### Path/Query Parameters
runId, itemId: UUID, zorunlu.

#### Response — 200
`{itemId,value:"LIKE"|"NOT_INTERESTED"|null,version:long}`.
Henüz feedback yoksa null/0; bu başka kullanıcının öğesini sorgulama olanağı sağlamaz.

#### Hata Durumları
400 UUID; 401 kimlik; 403 rol/rıza/hesap; 404 yanlış run/item/owner/expired;
429 oran; 503 kaynak/DB.

#### Bağlantı
Frontend: `recommendation-api.ts` `getFeedback`; yalnız görünen öğeler için, eşzamanlılık 3 (toplu okuma ucu yok).
Diğer servisler: User consent + Auth ACTIVE; feedback yalnız recommendation_db.

#### Test Durumu
UNIT + INTEGRATION — ilk durum 0, owner dışı 404, version değişimi.

### RECOMMENDATION — Geri bildirim yaz (REC-19)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
PUT /api/v1/recommendation/runs/{runId}/items/{itemId}/feedback

#### Yetkilendirme
Owner — kimlik sub'dan; run/item sahipliği kontrol edilir; rıza/ACTIVE zorunlu.

#### Path/Query Parameters
runId, itemId: UUID, zorunlu.

#### Request Body
`{"feedback":"LIKE","version":0}`. feedback LIKE veya NOT_INTERESTED, version≥0.
İlk yazma 0→1; değiştirmede mevcut version gerekir. Aynı değer tekrar gönderilirse mevcut
yanıt/version korunur. NOT_INTERESTED sonraki generation'da o oyunu dışlar; LIKE keyfi skor eklemez.

#### Response — 200
`{itemId,value,version}`. Account advisory lock + item_id UNIQUE ile eşzamanlı tekrar tek state üretir.

#### Hata Durumları
400 enum/version/JSON; 401 kimlik; 403 rol/rıza/hesap; 404 run/item/owner/expired;
409 FEEDBACK_VERSION_CONFLICT; 429 oran sınırı; 503 kaynak/DB.

#### Bağlantı
Frontend: `recommendation-api.ts` `putFeedback` + `hooks/use-item-feedback.ts` (iyimser güncelleme, hata/409'da geri alma ve GET ile tazeleme, çift gönderim kilidi).
Diğer servisler: User consent + Auth ACTIVE; dış mutasyon veya kullanıcı adına işlem yoktur.

#### Test Durumu
UNIT + INTEGRATION — A/B IDOR, duplicate, version conflict, 12 concurrent teslim/tek satır,
NOT_INTERESTED etkisi, rıza/silme cascade.

### RECOMMENDATION — Hesap verisini sil (REC-18/19)

Durum: IMPLEMENTED — hedef uç; gerçek Auth silme işçisi HTTP E2E henüz doğrulanmadı
Sorumlu: Alper
Tüketici servisler: Auth

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal — yalnız Auth D4 `svc+jwt`, RS256/JWKS, tek aud=recommendation-service,
sub=svc:auth-service, scope=account:erase, account_id=yoldaki UUID; TTL≤60 sn.
Kullanıcı token'ı reddedilir; Gateway route'u yoktur.

#### Path/Query Parameters
accountId: UUID, zorunlu.

#### Response — 204
Kişisel run/item/feedback cascade silinir; yerel rate-limit kaydı kaldırılır. Tekrar çağrı 204.
V11 teknik analitik kullanıcı kimliği taşımaz ve run sahiplik ilişkisi silindikten sonra hesaba bağlanmaz.

#### Hata Durumları
400 UUID; 401 yanlış token türü/imza/süre; 403 scope/subject/account binding;
503 DB hatası. Veri temizliği bitmeden 204 verilmez.

#### Bağlantı
Frontend: yok.
Diğer servisler: Auth doğrudan iç endpoint'i mevcut D4 sözleşmesiyle çağırır; Auth kodu değişmedi.

#### Test Durumu
UNIT + INTEGRATION — gerçek Auth ServiceTokenIssuer token'ı, yanlış hesap 403,
kullanıcı token'ı 401, idempotent 204 ve FK cascade. Tam Auth worker E2E NOT VERIFIED.

### RECOMMENDATION — Owner donanım ve oyun değerlendirmesi (REC-06..12)

Durum: IMPLEMENTED — tek oyun analizi; katalog önerisi ve gerçek FPS tahmini PARTIAL
Sorumlu: Alper
Tüketici servisler: Frontend (bağlandı — Sana Özel hub, 2026-11-23)

#### Endpoint
POST /api/v1/recommendation/hardware/assessments

#### Yetkilendirme
Owner — mevcut kullanıcı at+jwt/JWKS/RS256 ve kanonik rol kuralları. userId yalnız doğrulanmış
sub'dan alınır; client body/header kimliği kabul edilmez. User recommendation rızası ve Auth
ACTIVE account-bound grant kontrolü paylaşılır. Hardware owner batch ucu aynı kullanıcı
token'ıyla yetkiyi kendisi yeniden denetler. Bu path'te svc+jwt reddedilir.

#### Path/Query Parameters
Yok; profil/oyun ve değerlendirme bağlamı request body içindedir.

#### Request Body
```json
{
  "hardwareProfileId": "00000000-0000-0000-0000-000000000050",
  "gameId": "00000000-0000-0000-0000-000000000101",
  "platform": "windows",
  "resolution": "1920x1080",
  "graphicsPreset": "HIGH"
}
```
hardwareProfileId/gameId UUID ve platform zorunludur. Platform kaynak requirement anahtarıyla
eşleşir; 1–32 küçük harf/rakam/tire. Resolution opsiyonel, 3–5 haneli pozitif width×height
`1920x1080` biçiminde; preset opsiyonel LOW/MEDIUM/HIGH/ULTRA. Bilinmeyen JSON alanları 400,
POST body en çok 16 KiB. Opsiyonel `renderingMode` yalnız `NATIVE_RASTER` olabilir (REC-09).
Resolution + preset + `renderingMode=NATIVE_RASTER` birlikte verilirse FPS için Performance
`performance-evidence` ucu kullanılır; aksi halde eski çekimser davranış korunur. İstek
resolution/preset'i tek başına ölçüm kanıtı veya FPS tahmini yaratmaz.

#### Response — 200
`HardwareAssessmentResponse`: hardwareProfileId/version, gameId, platform, assessedAt,
suitability, minimum, recommended, fps, graphics, upgrades, componentCompatibility, limitations.

- Minimum ve recommended ayrı Check listeleri döner: CPU/GPU/RAM computeStatus; ayrıca
  VRAM/STORAGE/OS içeren overallStatus. Check durumları MEETS/BELOW/UNKNOWN; actual/required
  ve reason kodları owner'a döner. CPU/GPU yalnız tek modelin tam normalize eşleşmesinde MEETS;
  farklı model numaraları sıralanmaz. RAM birim belirsizliği byte alt/üst sınırlarıyla UNKNOWN korunarak çözülür.
- Depolama toplamı boş alan sayılmaz; toplam kapasite bile yetmiyorsa BELOW kanıtıdır.
  VRAM gereksinimi ve OS/driver kanıtı yoksa UNKNOWN. Suitability kanıtlı minimum açığında
  BELOW_MINIMUM, diğer hallerde UNKNOWN; bütün sistemin çalışacağı garanti edilmez.
- Tam bağlam (resolution + preset + `NATIVE_RASTER`) ve Performance kanıtı yeterliyse
  `fps.status=ESTIMATED`: estimatedLowerFps=floor, estimatedUpperFps=ceil (oturum P10/P90
  medyanı), **confidence=LOW**, reason `MATCHED_HISTORICAL_DEVICE_RANGE_NOT_CURRENT_MEASUREMENT`
  ve `fps.evidence` (contractVersion `fps-evidence-v1`, source `AUTHENTICATED_DEVICE`,
  contextVerification `OWNER_SNAPSHOT_DEVICE_DECLARATION`, method
  `SESSION_MEDIAN_P10_P90_IQR_1_5_V1`, renderingMode, consideredSessionCount,
  inlierSampleCount, excludedSampleCount, firstMeasuredAt, windowLimited, limitations).
  Kanıt yetersizse INSUFFICIENT_DATA/null/NONE (evidence yine döner). Performance yanıtı
  bağlama uymuyor veya tutarsızsa 503 `SERVICE_UNAVAILABLE` (uydurma tahmin yok).
- Bağlam eksikse veya eski istemci `renderingMode` göndermiyorsa
  `fps.status=INSUFFICIENT_DATA`, estimatedLowerFps/estimatedUpperFps=null, confidence=NONE.
  Kaynaktaki sample/session sayısı, producerSampleThresholdMet ve lastObservedAt yalnız tanı
  bilgisidir. Aggregate min/max FPS tahminine çevrilmez; ayar/provenance/profil sürümü bağı yoktur.
- Graphics, minimum compute doğrulanıp bilinen açık veya parça uyuşmazlığı bulunmazsa
  CONDITIONAL/LOW: varsa düşük ayardan başlayıp oyun içinde ölçme önerisi, FPS garantisi yok.
  Diğer hallerde INSUFFICIENT_DATA/preset=null. Yükseltme yalnız kanıtlı RAM/depolama açığı içindir.
- Socket/DDR eşitliği yalnız DECLARED_MATCH; açık farklılık INCOMPATIBLE; eksik chipset/BIOS,
  RAM slot/form factor ve GPU slot/boyut/güç bütün sistemin uyumluluğunu UNKNOWN bırakır.

Yanıt stateless, Cache-Control private/no-store. Recommendation DB'ye profil/FPS/history
snapshot yazılmaz. Profil başına en çok 100 bileşen; eksik pencere 503'tür. Katalogda toplu
hardware filtresi yok; Game batch sözleşmesi gelmeden N+1 yapılmaz. Assessment ve generation
aynı hesap/instance başına 10/dk kotasını paylaşır.

#### Hata Durumları
- 400: INVALID_REQUEST — UUID/platform/resolution/preset/unknown JSON
- 401: AUTHENTICATION_REQUIRED — eksik/geçersiz kullanıcı token'ı
- 403: ACCESS_DENIED / CONSENT_REQUIRED / SOURCE_ACCESS_DENIED
- 404: SOURCE_NOT_FOUND / GAME_UNAVAILABLE — yok/başkasına ait profil veya erişime uygun olmayan oyun
- 413: REQUEST_TOO_LARGE
- 429: RATE_LIMITED
- 503: SOURCE_UNAVAILABLE / INVALID_SOURCE_RESPONSE / PROFILE_WINDOW_EXCEEDED / RECOMMENDATION_BUSY
- 500: INTERNAL_ERROR — ayrıntı/kişisel veri sızdırmayan ProblemDetail

#### Bağlantı
Frontend: `recommendation-api.ts` `assessHardware`; `/for-you/hardware` ve LTZ Rehber içindeki `assessment-dialog.tsx` / `assessment-result.tsx` (UNKNOWN uyumlu gösterilmez, INSUFFICIENT_DATA açıkça yazılır, ESTIMATED "tahmini aralık" etiketiyle).
Diğer servisler: User consent, Auth account-bound Library ACTIVE grant; Hardware
`POST /api/v1/hardware/profiles/batch` owner Bearer; Game `GET /api/v1/game/{gameId}/metadata`;
Auth→Performance `reference:read` grant ve Performance exact game/profile reference. En çok
6 doğrudan HTTP çağrısı; sabit origin, mevcut timeout/body sınırları, redirect/retry yok.

#### Test Durumu
UNIT + INTEGRATION — gerçek Auth issuer/JWKS, owner/kimlik/scope eşleşmesi, statelessness,
min/recommended/units/missing/manual-brandless/compatibility/upgrade ve FPS abstention testleri.
Hardware/Game/Performance source HTTP'leri contract fixture; tam canlı çok servis E2E NOT VERIFIED.
[TASK 3 kanıtı](../docs-recommendation/testings/task-03-tests.md).

### RECOMMENDATION — Python kural tabanlı LTZ yardımcısı (REC-22)

Durum: IMPLEMENTED — kapalı konu/intent rehberliği; LLM veya serbest metin sohbeti yok
Sorumlu: Alper
Tüketici servisler: Frontend (Sana Özel sekme çubuğundaki LTZ Rehber düğmesi; rıza verilmişse görünür)

#### Endpoint
POST /api/v1/recommendation/assistant

#### Yetkilendirme
Owner — mevcut kanonik rol ve RS256/JWKS kullanıcı token'ı; userId yalnız JWT sub'dan.
User rızası + Auth account-bound ACTIVE denetimi her çağrıda uygulanır. Servis token'ı bu
kullanıcı yolunda 401; istemci kimlik header/body alanları yetki vermez. Gateway cookie/CSRF
modeli değişmedi. Hardware bağlamı yalnız Hardware'ın owner batch kontrolünden geçerse kullanılır.

#### Path/Query Parameters
Yok; uygulama runtime yolu/timeout'u request ile seçilemez.

#### Request Body
```json
{
  "contractVersion": "assistant-v1",
  "topic": "GAME",
  "intent": "SELECT_GAME",
  "locale": "tr",
  "genre": "rpg"
}
```

- contractVersion, topic, intent, locale zorunlu. Locale tr/en.
- GAME yalnız SELECT_GAME: genre opsiyonel `[a-z0-9-]{1,64}`. Eksikse NEEDS_INPUT/GENRE;
  varsa katalog tür filtresi ve requirement kontrolü rehberi döner. Türün katalogda varlığı
  doğrulanmış veya oyun seçilmiş sayılmaz; bu çağrı Game discovery çalıştırmaz.
- HARDWARE yalnız ASSESS_GAME: opsiyonel hardwareProfileId/gameId UUID ve platform
  `[a-z0-9-]{1,32}`; eksik alanlar 200 NEEDS_INPUT listelenir. Hepsi varsa mevcut owner
  assessment çalışır; Python'a sadece minimum/recommended/compatibility durumları aktarılır.
- LTZ_USAGE yalnız VIEW_HISTORY veya GIVE_FEEDBACK: kendi geçmiş/feedback kullanım rehberi.
- genre yalnız GAME'de, profil/oyun/platform yalnız HARDWARE'da kabul edilir. Bilinmeyen
  alan, serbest text/context/userId/URL/command alanı veya yanlış topic-intent eşleşmesi 400.
  Body en çok 16 KiB. API'den Python'a token, owner/profil/oyun ID'si veya ham snapshot geçmez.

#### Response — 200
```json
{
  "contractVersion": "assistant-v1",
  "algorithmVersion": "assistant-rules-v1",
  "topic": "GAME",
  "intent": "SELECT_GAME",
  "locale": "tr",
  "status": "GUIDANCE",
  "template": "GAME_SELECTION",
  "message": "Katalogda seçtiğiniz türü filtreleyin; oyun detayındaki sistem gereksinimlerini kontrol edin. Bu bir oyun veya FPS garantisi değildir.",
  "steps": ["OPEN_GAME_DISCOVERY", "FILTER_GENRE", "VERIFY_GAME_REQUIREMENTS"],
  "missingFields": []
}
```

Yanıt kendi topic/intent/locale girdisine bağlanır. GUIDANCE/NEEDS_INPUT/INSUFFICIENT_DATA;
sabit altı template ve kapalı step kodları.
HARDWARE kanıtlı açık/uyumsuzlukta HARDWARE_DEFICIT, diğer tam girdilerde HARDWARE_UNKNOWN;
her ikisi INSUFFICIENT_DATA ve FPS/tam uyumluluk garantisi taşımaz. Grafik/yükseltme ayrıntısı
için assessment endpoint'i kullanılır. Yanıt aynı normalize girdiye/aynı kaynak durumlarına
deterministiktir; kaynak verisi değişirse sonuç değişebilir.

Mesaj/step'ler rehberdir; otomatik navigasyon, URL fetch, profil değiştirme, satın alma,
arkadaş ekleme, feedback gönderme veya öneri run oluşturma yapılmaz. History/chat/snapshot
kaydedilmez; rıza geri çekme halinde mevcut kişisel geçmiş temizliği paylaşılır.

#### Hata Durumları
- 400 INVALID_REQUEST — DTO/sürüm/locale/topic-intent/alan allowlist ihlali
- 401 AUTHENTICATION_REQUIRED — eksik/geçersiz kullanıcı token'ı veya servis token'ı
- 403 ACCESS_DENIED / CONSENT_REQUIRED / SOURCE_ACCESS_DENIED
- 404 SOURCE_NOT_FOUND / GAME_UNAVAILABLE — owner assessment kaynak gizleme semantiği
- 413 REQUEST_TOO_LARGE
- 429 RATE_LIMITED — mevcut generation kotasıyla ortak 10/dakika/hesap/instance
- 503 ASSISTANT_BUSY / ASSISTANT_TIMEOUT / ASSISTANT_INPUT_LIMIT / ASSISTANT_INTERRUPTED /
  ASSISTANT_UNAVAILABLE / ASSISTANT_INVALID_OUTPUT veya mevcut assessment kaynak hata kodu
- 500 INTERNAL_ERROR — ayrıntısız ProblemDetail

Tüm iş yanıtları private/no-store. Process stdout/stderr veya exception cause client'a dönmez.
Python yokluğunda Java rehberi başarı gibi sunulmaz; 503'tür. En çok iki child process,
2 saniye process deadline, stdin 8 KiB, stdout ve stderr ayrı ayrı 16 KiB sınırı vardır.

#### Bağlantı
Frontend: `recommendation-api.ts` `askAssistant`; LTZ Rehber çekmecesi (`assistant/guide-flow.tsx`, serbest metin yok). Step kodları gerçek rotalara link olur; HARDWARE tamamsa aynı seçimlerle değerlendirme penceresi açılır.
Diğer servisler: User consent + Auth ACTIVE grant; yalnız tam HARDWARE girdisinde mevcut
Hardware/Game/Performance assessment sözleşmeleri. Yeni producer API/izin/ENV yoktur.
Python aynı Recommendation sınırında sabit repo script'idir; LLM, sidecar, pip veya ağ çağrısı yok.
[ADR 0003](decisions/0003-recommendation-python-yardimcisi.md),
[kurulum/çalıştırma](../docs-recommendation/integration/assistant-runtime.md).

#### Test Durumu
UNIT + INTEGRATION — gerçek CPython, Java process sınırları ve MockMvc/JWKS/owner/rıza;
3 konu, iki dil, deterministik sürüm/şablon, eksik/bozuk/malicious input, unavailable/timeout/
invalid JSON/limit/interrupt ve değişiklik yapmama testleri. Hardware/Game/Performance HTTP
contract fixture; canlı çok servis E2E NOT VERIFIED. [TASK 5 kanıtı](../docs-recommendation/testings/task-05-tests.md).
CANLI (2026-12-18, DEV yığını + gerçek tarayıcı): dört niyet (SELECT_GAME, ASSESS_GAME, VIEW_HISTORY, GIVE_FEEDBACK) gerçek backend'le 200 döndü; eksik alanda NEEDS_INPUT, tam donanım girdisinde INSUFFICIENT_DATA. Fazla alan 400. Süresi dolmuş access çereziyle istek 401 → oturum yenileme 200 → tekrar 200 (403 yok); geçerli oturumda CSRF başlığı olmadan 403 CSRF_TOKEN_INVALID.

## PERFORMANCE

Sorumlu: Alper · Gateway: `/api/v1/performance/**` · Görevler: PERF-, PWEB-

> **Faz 1 (LTZ-ALP-PERF-01) notu.** Cihaz kimliği, eşleştirme, cihaz token'ı ve iptal **Auth Service'tedir** (bkz. AUTH — Masaüstü cihaz kimliği). Performance yalnız cihazın kendi referansını (`device_links`), izni, senkronizasyon kaydını ve silmeyi yönetir.
> **2026-11-06 Auth entegrasyonu:** `target=performance` cihaz token'ı, Hardware cihaz doğrulaması ve gerçek Auth D4 işçisi ilk izole HTTP kabulünde doğrulandı ([13 kontrollü ilk kanıt](../docs-performance/integration/auth/auth-integration-05.md)). Daha sonra kullanıcı tarafından bildirilen Kerem onayıyla REQ-04-A okuma izinleri de eklendi: Hardware `devices:verify summary:read`, Recommendation `reference:read` alır. [Güncel kabul/kalite kanıtı](../docs-performance/integration/auth/auth-integration-06.md). Üretim tüketici istemcileri ayrı iştir.
> Tüm başarılı yanıtlar `Cache-Control: private, no-store` taşır. Tüm hata gövdeleri `ProblemDetail` + `code` alanıdır. Ortak hata kodları: `AUTHENTICATION_REQUIRED` (401), `ACCESS_DENIED` (403), `INVALID_REQUEST` (400/422), `RATE_LIMITED` (429), `REQUEST_TOO_LARGE` (413), `AUTH_UNAVAILABLE` (503 + `Retry-After: 30`), `PERFORMANCE_NOT_FOUND` (404), `INTERNAL_ERROR` (500).

### PERFORMANCE — Senkronizasyon izni (oku)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
GET /api/v1/performance/sync-consent

#### Yetkilendirme
Owner (kullanıcı token'ı `at+jwt`; yalnız kendi izni)

#### Response — 200
```json
{
  "granted": false,
  "grantedAt": null,
  "revokedAt": null
}
```
Kayıt yoksa izin verilmemiş sayılır (`granted=false`).

#### Hata Durumları
- 401: Bearer yok/geçersiz; cihaz veya servis token'ı kullanıcı ucunda geçmez
- 403: Kullanıcı hesabı pasif/silinmeye alınmış
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sync-consent

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (PostgreSQL Testcontainers + gerçek filtre zinciri; Auth kullanıcı token'ı gerçek Auth kaynak kodundan üretilen JWKS ile imzalı)

### PERFORMANCE — Senkronizasyon izni ver

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
PUT /api/v1/performance/sync-consent

#### Yetkilendirme
Owner

#### Response — 200
```json
{
  "granted": true,
  "grantedAt": "2026-01-01T10:00:00Z",
  "revokedAt": null
}
```
İdempotenttir; tekrar çağrı `grantedAt` değerini değiştirmez.

#### Hata Durumları
- 401: Bearer yok/geçersiz
- 403: Hesap pasif / silinmeye alınmış (`ACCESS_DENIED`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sync-consent

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Senkronizasyon iznini geri al

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
DELETE /api/v1/performance/sync-consent

#### Yetkilendirme
Owner

#### Response — 200
```json
{
  "granted": false,
  "grantedAt": "2026-01-01T10:00:00Z",
  "revokedAt": "2026-01-02T10:00:00Z"
}
```
İdempotenttir. İzin geri alınınca sonraki senkronizasyonlar `403 SYNC_CONSENT_REQUIRED` ile reddedilir.

#### Hata Durumları
- 401: Bearer yok/geçersiz
- 403: Hesap pasif / silinmeye alınmış
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sync-consent

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Bağlı cihazları listele

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-03, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
GET /api/v1/performance/devices

#### Yetkilendirme
Owner (yalnız çağıranın kendi cihaz referansları). Çağıranın Bearer'ı ile Auth `GET /api/v1/auth/devices` listesi yenilenir; listede bulunmayan ACTIVE bağlar DISABLED yapılır. Kullanıcının yerelde kapattığı bağ kendiliğinden yeniden açılmaz. Auth hatasında eski ACTIVE liste sunulmaz, yerel durum değişmeden 503 döner.

#### Response — 200
```json
[
  {
    "id": "UUID — Performance bağlantı kimliği (yol parametresi olarak kullanılır)",
    "deviceId": "UUID — Auth Service cihaz kimliği",
    "label": "Oyun PC",
    "status": "ACTIVE | DISABLED",
    "linkedAt": "2026-01-01T10:00:00Z",
    "lastSyncAt": null,
    "disabledAt": null
  }
]
```

#### Hata Durumları
- 401: Bearer yok/geçersiz
- 403: Hesap pasif / silinmeye alınmış
- 429: Hız sınırı
- 503: Auth erişilemez veya cihaz listesi bozuk/eksik (`AUTH_UNAVAILABLE`, `Retry-After: 30`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/devices

Diğer mikroservisler:
Auth Service `GET /api/v1/auth/devices` (RestClient, çağıranın Bearer'ı; HTTP çağrısı DB transaction'ı dışında).

#### Test Durumu
INTEGRATION + izole gerçek HTTP kabulü PASS (2026-11-06). İptalin yansıması, yerel DISABLED'ın korunması, hesap izolasyonu ve bozuk/eksik Auth listesinde kısmi güncelleme yapılmaması testli. Auth erişim/yanıt hatası: `503 AUTH_UNAVAILABLE`, `Retry-After: 30`.

### PERFORMANCE — Cihaz bağla

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
POST /api/v1/performance/devices

#### Yetkilendirme
Owner. Cihaz sahipliği ve etkinliği, çağıranın Bearer token'ı **Auth Service'e iletilerek** `GET /api/v1/auth/devices` yanıtından doğrulanır (Auth DB'sine erişilmez). Auth yanıt vermezse fail-closed: `503 AUTH_UNAVAILABLE`.

#### Request Body
```json
{
  "deviceId": "UUID — Auth'ta oluşturulmuş, kullanıcının kendi cihazı"
}
```

#### Response — 200
```json
{
  "id": "UUID",
  "deviceId": "UUID",
  "label": "Auth'taki cihaz etiketi (temizlenmiş, en çok 64 karakter)",
  "status": "ACTIVE",
  "linkedAt": "2026-01-01T10:00:00Z",
  "lastSyncAt": null,
  "disabledAt": null
}
```
İdempotenttir: aynı cihaz tekrar bağlanırsa mevcut kayıt döner (devre dışıysa yeniden etkinleşir).

#### Hata Durumları
- 400/422: Geçersiz `deviceId` (`INVALID_REQUEST`)
- 401: Bearer yok/geçersiz
- 403: Hesap pasif/silinmeye alınmış
- 404: Cihaz çağıranın Auth listesinde yok, yabancı veya iptal edilmiş (`PERFORMANCE_NOT_FOUND`)
- 409: Hesap başına 5 bağlantı sınırı (`DEVICE_LINK_LIMIT_REACHED`); cihaz başka hesapta bağlı (`DEVICE_LINK_CONFLICT`)
- 429: Hız sınırı
- 503: Auth Service erişilemez/bozuk yanıt (`AUTH_UNAVAILABLE`, `Retry-After: 30`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/devices

Diğer mikroservisler:
Auth Service'e RestClient: `GET /api/v1/auth/devices` (çağıranın Bearer'ı iletilir)

#### Test Durumu
INTEGRATION + izole gerçek Auth/Gateway HTTP kabulü PASS (2026-11-06): cihaz bağlama, Auth sahipliği, yabancı hesapta 404. Ortak DEV/production kabulü ayrı tutulur.

### PERFORMANCE — Cihaz bağlantısını kaldır

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
DELETE /api/v1/performance/devices/{linkId}

#### Yetkilendirme
Owner (başkasının bağlantısı için 404 — IDOR bilgi sızdırmaz)

#### Path Parameters
- linkId: UUID, zorunlu — `GET /devices` yanıtındaki `id`

#### Response — 200
```json
{
  "id": "UUID",
  "deviceId": "UUID",
  "label": "Oyun PC",
  "status": "DISABLED",
  "linkedAt": "2026-01-01T10:00:00Z",
  "lastSyncAt": null,
  "disabledAt": "2026-01-02T10:00:00Z"
}
```
Kayıt silinmez, `DISABLED` yapılır; idempotenttir. Devre dışı cihaz yeni senkronizasyon yapamaz. Cihaz kimliğinin Auth'ta iptali ayrıca `DELETE /api/v1/auth/devices/{deviceId}` ile yapılır (Performance iptal etmez).

#### Hata Durumları
- 400: Geçersiz `linkId`
- 401: Bearer yok/geçersiz
- 404: Bağlantı yok veya çağıranın değil (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/devices/{linkId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Ölçüm senkronizasyonu kabul (zarf v1 + örnekler v2, PERF-05..12)

Durum: IN PROGRESS
Sorumlu: Alper
Tüketici servisler: Masaüstü istemcisi (planlı)

#### Endpoint
POST /api/v1/performance/sync/batches

#### Yetkilendirme
Cihaz token'ı (`Authorization: Bearer <dev+jwt>`): `typ=dev+jwt`, `iss=ltz-auth`, **tek** `aud=performance-service`, `scope=performance:sync:write`, `sub`=cihaz UUID, `account_id`, `jti`, ömür ≤ 60 sn. Kullanıcı ve servis token'ı bu uçta geçmez; Hardware için üretilmiş cihaz token'ı (`aud=hardware-service`) **reddedilir**.
Ayrıca: hesapta açık senkronizasyon izni + bu cihaz için aktif `device_links` kaydı gerekir. v2'de `sessionId` çağıran hesabın oturumu olmalıdır (başkasının veya olmayan oturum aynı 404).
> **BLOCKED:** Auth bugün yalnız `aud=hardware-service` cihaz token'ı üretir. Gerçek akış REQ-01-A (Auth değişikliği) sonrası çalışır.

#### Header Parameters
- Idempotency-Key: UUID, zorunlu

#### Request Body — v1 (Faz 1, geriye uyumlu; yalnız zarf)
```json
{
  "schemaVersion": 1,
  "clientSentAt": "2026-01-01T10:00:00Z",
  "sampleCount": 0
}
```
`sampleCount` 0..500 zorunlu; `sessionId` ve `samples` v1'de gönderilemez (400).

#### Request Body — v2 (Faz 3, örnek içeren)
```json
{
  "schemaVersion": 2,
  "clientSentAt": "2026-01-01T10:00:00Z",
  "sessionId": "UUID",
  "samples": [
    { "capturedAt": "2026-01-01T10:00:00.250Z", "metric": "FPS", "value": 143.9 },
    { "capturedAt": "2026-01-01T10:00:00.250Z", "metric": "CPU_TEMP_C", "value": 61.5 }
  ]
}
```
- `sessionId` ve `samples` zorunludur (`samples` boş olabilir, en çok **500**); v2'de `sampleCount` gönderilemez (400), sayı `samples` uzunluğundan türetilir.
- `metric` yalnız **kanonik büyük harfli** ad (büyük/küçük harf dönüşümü yoktur). Birimi istemci seçmez; her metriğin tek birimi vardır.
- `value` yalnız JSON **sayısı**dır; `"60"`, `true`, `null`, dizi ve nesne 400 ile reddedilir. Ölçülemeyen değer için örnek gönderilmez; sunucu hiçbir zaman eksik değeri 0 ile doldurmaz.
- `capturedAt` milisaniyeye kesilir. Pencere: `oturum başlangıcı − 5 dk` .. `min(şimdi + 5 dk, oturum bitişi + 5 dk)`. Sırasız gönderim kabul edilir.
- Kaynak her zaman `DEVICE`'tır (sunucu atar). `clientSentAt` şu andan −24 sa .. +5 dk aralığında olmalıdır.
- Gövde üst sınırı bu uçta **64 KiB** (diğer uçlarda 16 KiB); aşılırsa 413.

| Metrik | Birim | Geçerli aralık |
|---|---|---|
| `CPU_TEMP_C`, `GPU_TEMP_C` | °C | 0 < v ≤ 150 |
| `CPU_USAGE_PERCENT`, `GPU_USAGE_PERCENT` | % | 0 ≤ v ≤ 100 |
| `RAM_USED_MB` | MB | 0 ≤ v ≤ 1.048.576 |
| `VRAM_USED_MB` | MB | 0 ≤ v ≤ 262.144 |
| `DISK_READ_MBPS`, `DISK_WRITE_MBPS` | MB/s | 0 ≤ v ≤ 100.000 |
| `FAN_RPM` | RPM | 0 ≤ v ≤ 30.000 |
| `FPS` | FPS | 0 < v ≤ 1000 |

> Aralıklar **geçici varsayımdır**: gerçek masaüstü sensör sözleşmesi henüz yoktur (bkz. docs-performance/reports/issues.md). Sıcaklık ve FPS için 0 "ölçülememiş" demektir ve reddedilir.

#### Response — 200
```json
{
  "batchId": "UUID",
  "sampleCount": 2,
  "storedSamples": 2,
  "duplicateSamples": 0,
  "receivedAt": "2026-01-01T10:00:01Z",
  "replayed": false
}
```
- v1'de `storedSamples` ve `duplicateSamples` 0'dır (zarf içeriği saklanmaz).
- Aynı oturumda aynı `(metric, capturedAt)` noktası zaten varsa **ilk yazılan korunur**, yeni gelen yazılmaz ve `duplicateSamples`'a sayılır (farklı anahtarla yeniden gönderim çoğaltma yaratmaz).
- Aynı `Idempotency-Key` + aynı içerik tekrarında aynı `batchId` ve ilk sonuçla `replayed=true` döner (yeni kayıt oluşmaz; oturum sonradan silinmiş olsa da ilk sonuç döner).
- Gönderim **hep-ya-hiç**tir: herhangi bir örnek geçersizse hiçbir örnek yazılmaz ve makbuz oluşmaz (aynı anahtar düzeltilmiş içerikle yeniden kullanılabilir).

#### Hata Durumları
- 400: Geçersiz/eksik Idempotency-Key, geçersiz gövde, bilinmeyen alan, şema–alan uyumsuzluğu (v1'de örnek/`sessionId`, v2'de `sampleCount`/eksik `sessionId`/`samples`), 500'den fazla örnek, sayı olmayan `value` (`INVALID_REQUEST`)
- 401: Token yok/geçersiz/yanlış `aud`/`scope`/`typ`/ömür
- 403: Açık izin yok (`SYNC_CONSENT_REQUIRED`); cihaz bağlı değil/devre dışı (`DEVICE_NOT_LINKED`); hesap pasif
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 409: Aynı anahtar farklı içerikle (`IDEMPOTENCY_KEY_REUSED`); cihaz başına 1500 canlı makbuz sınırı (`SYNC_BATCH_LIMIT_REACHED`); oturum ACTIVE (24 saatten eski değil) veya en çok 10 dk önce COMPLETED değil (`SESSION_NOT_ACCEPTING_SAMPLES`); oturum başına 100.000 örnek (`SESSION_SAMPLE_LIMIT_REACHED`); hesap başına 500.000 örnek (`USER_SAMPLE_QUOTA_REACHED`)
- 413: Gövde çok büyük (`REQUEST_TOO_LARGE`)
- 422 (`sampleIndex` ihlal eden örneğin 0 tabanlı sırasıdır, değer yansıtılmaz): `SYNC_CLIENT_TIME_INVALID`; `SAMPLE_METRIC_UNSUPPORTED`; `SAMPLE_VALUE_INVALID` (aralık dışı/NaN/sonsuz); `SAMPLE_TIME_INVALID` (pencere dışı); `SAMPLE_DUPLICATE_IN_BATCH` (aynı gönderimde aynı metrik+an)
- 429: Hız sınırı
- 503: JWKS/Auth erişilemez (fail-closed)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Masaüstü istemcisi API Gateway üzerinden /api/v1/performance/sync/batches. Auth JWKS ile imza doğrulanır. Okuma/istatistik uçları Faz 4'tedir.

#### Test Durumu
INTEGRATION — gerçek filtre zinciri + PostgreSQL; olumlu cihaz token'ları gerçek Auth üreticisinden gelir. İzole gerçek Auth/Gateway HTTP kabulünde v1 sync ve replay PASS (2026-11-06); Hardware hedefli token 401, listeyle tespit edilen iptal sonrası mevcut token 403. Cihaz token'ı `exp` anında reddedilir; 30 sn kullanıcı saat toleransı yazma süresine eklenmez. v2 örneklerin gerçek Game/Hardware/masaüstü istemcisiyle E2E kabulü yapılmadı.


> **REC-09 / V24 — zarf v3:** `schemaVersion=3` zarfı v2'nin örnek biçimine ek olarak zorunlu
> `measurementContext` taşır (v1/v2'de yasak → 400). Bağlam oturumunki ile birebir aynı olmalıdır;
> örnekler bağlamla işaretlenir (kanıta yalnız bunlar girer). Idempotency hash'i `v3|<bağlam>|`
> önekiyle bağlamı kapsar. Ek hatalar: 409 `MEASUREMENT_CONTEXT_MISMATCH` (bağlam uyuşmuyor veya
> oturum bağlamsız), 403 `MEASUREMENT_DEVICE_MISMATCH` (oturumun cihazı değil), diğer hesabın
> oturumu 404. v1/v2 geriye uyumludur; bağlamlı oturuma v2 ile yazılan örnekler bağlamsız kalır;
> duplicate örnek mevcut satırı kanıta yükseltmez. Test: `PerformanceMeasurementContextIntegrationTest`.

### PERFORMANCE — Hesap verisi silme (Auth D4)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Auth Service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
Internal — `svc+jwt`, **tek** `aud=performance-service`, `sub=svc:auth-service`, `scope=account:erase`, `account_id` = path, `jti`, ≤ 60 sn. Gateway'den açılmaz.

#### Path Parameters
- accountId: UUID, zorunlu

#### Response — 204
Gövde yok. İdempotenttir. Hesap için silme çiti (fence) kurulur; silme sonrası yazma engellenir.

#### Hata Durumları
- 401: Token yok/geçersiz
- 403: Yanlış scope/sub/`account_id` bağlaması
- 503: Temizlik partisi tamamlanmadı (`ACCOUNT_ERASURE_PENDING`, `Retry-After: 60`) — Auth yeniden dener
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Auth Service silme işçisi (`ltz.auth.deletion.targets` → `performance`) doğrudan çağırır.

#### Test Durumu
INTEGRATION + izole gerçek Auth işçisi HTTP kabulü PASS (2026-11-06): Performance 204, Auth görevi CONFIRMED, hedef izin/cihaz/makbuz verileri temiz, tekrar 204, yanlış hesap 403, başka hesap korunur ve eski JWT ile yeniden yazma engellenir. Oturum/rapor/örnek temizliği PostgreSQL entegrasyon testlerinde sınanır. Ortak DEV ve diğer 15 servisin Saga tamamlanması NOT VERIFIED. [Kanıt](../docs-performance/integration/auth/auth-integration-05.md).

### PERFORMANCE — Aktif sahipli cihaz doğrulama (Hardware)

Durum: IMPLEMENTED (alıcı ve Hardware tüketici istemcisi)
Sorumlu: Alper
Tüketici servisler: Hardware Service (`PerformanceServiceHardwareSyncDevicePolicy`)

#### Endpoint
GET /internal/v1/accounts/{accountId}/devices/{deviceId}

#### Yetkilendirme
Internal — `svc+jwt`, `aud=performance-service`, `sub=svc:hardware-service`, `scope=devices:verify`, `account_id` = path. Gateway'den açılmaz.
> Auth `/internal/v1/service-tokens` ile `clientId=hardware-service`, `audience=performance-service`, zorunlu `accountId` karşılığında `devices:verify summary:read` verir. Cihaz doğrulama bu token'daki `devices:verify` yetkisini arar. `ServiceClientTokenIssuer` konusu `svc:hardware-service` olur; Auth'un kendi D4 üreticisiyle karıştırılmaz.

#### Path Parameters
- accountId: UUID, zorunlu
- deviceId: UUID, zorunlu — Auth cihaz kimliği

#### Response — 204
Gövde yok: cihaz hesaba ait ve Performance'ta aktif.

#### Hata Durumları
- 401: Token yok/geçersiz
- 403: Yanlış `sub`/scope/`account_id` bağlaması
- 404: Cihaz yok, başka hesaba ait veya devre dışı (bilgi sızdırmaz)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Hardware `PerformanceServiceHardwareSyncDevicePolicy`, Auth'tan hesaba bağlı
servis token'ı alarak bu ucu her grant/apply/receipt retry'da çağırır. Yalnız 204
izin verir; kesinti veya diğer durumlarda erişim kapalı kalır. İzin/token cache'i yoktur.

#### Test Durumu
INTEGRATION + izole gerçek Auth client-credentials HTTP kabulü PASS (2026-11-06): hesaba bağlı Hardware token'ı 204, başka hesap 403, iptal sonrası yenilenen bağ 404.
Hardware üretim tüketici istemcisi 2026-11-06 tarihinde eklendi; 69 istemci testi PASS.
Gerçek dört servisli grant/apply/iptal kabulü
[güncel kayıtta](../docs-hardware/integration/hardware-user-performance.md) izlenir.

> **Faz 2 (LTZ-ALP-PERF-02) notu — manuel oturum ve rapor (PERF-03/04/13/20).** Aşağıdaki uçlar yalnız **kullanıcı token'ıyla** (`at+jwt`, `aud=ltz-api`) çalışır; cihaz ve servis token'ı geçmez (401). Her uçta sahiplik sorgusu `user_id = token.sub` ile yapılır; başkasının veya olmayan kaynak **aynı** `404 PERFORMANCE_NOT_FOUND` döner (IDOR bilgi sızdırmaz). Zaman her zaman sunucu saatindendir; istemci `startedAt`/`endedAt`/`status`/`userId` gönderirse 400 (bilinmeyen alan). Bu fazda oturum yalnız `MANUAL`'dır; cihaz kaynaklı (`DEVICE`) oturum yoktur.
> Oyun ve donanım profili doğrulaması **servis sözleşmeleriyle** yapılır: Game `POST /api/v1/game/games/batch` (GAME-15) ve Hardware `POST /api/v1/hardware/profiles/batch` (HW-17, çağıranın kendi Bearer'ı iletilir). **Hardware doğrulaması gerçek Auth/Hardware/Performance/Gateway ile uçtan uca PASS**: profil seçimi, owner oturum oluşturma, yabancı/olmayan profil reddi ve Hardware kesintisinde kayıtsız 503. Bu kabulde Game dar katalog fixture'ıdır; gerçek Game E2E'si `NOT_VERIFIED` kalır. [Kanıt](../docs-hardware/integration/performance-profile-summary.md). Bağımlı servis yanıt vermezse veya sözleşme dışı gövde dönerse kayıt **açılmaz**; `503` + `Retry-After: 30` (kapalı başarısızlık).
> Ek hata kodları: `ACTIVE_SESSION_EXISTS`, `SESSION_LIMIT_REACHED`, `SESSION_ALREADY_ENDED`, `SESSION_NOT_COMPLETED` (409); `GAME_NOT_FOUND`, `HARDWARE_PROFILE_NOT_FOUND`, `DEVICE_LINK_NOT_FOUND`, `REPORT_EMPTY`, `REPORT_INCONSISTENT` (422); `GAME_SERVICE_UNAVAILABLE`, `HARDWARE_SERVICE_UNAVAILABLE` (503). Yazma uçları hesap başına 60/dk (`session-user`) ve ortak adres kovası 120/dk ile sınırlıdır (429, `Retry-After: 60`).

### PERFORMANCE — Oturum başlat (PERF-03)

Durum: IN PROGRESS
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
POST /api/v1/performance/sessions

#### Yetkilendirme
Owner (kullanıcı token'ı). Kullanıcı başına aynı anda en çok bir `ACTIVE` oturum; hesap başına en çok 1000 saklanan oturum.

#### Request Body
```json
{
  "gameId": "UUID",
  "hardwareProfileId": "UUID (opsiyonel)",
  "deviceLinkId": "UUID (opsiyonel)"
}
```
`gameId` zorunludur ve Game Service'ten doğrulanır; oyun adı gösterim için kopyalanır. `hardwareProfileId` verilirse Hardware Service'ten çağıranın sahipliği doğrulanır. `deviceLinkId` verilirse çağıranın **aktif** `device_links` kaydı olmalıdır. Bilinmeyen alan reddedilir.

#### Response — 201
```json
{
  "id": "UUID",
  "gameId": "UUID",
  "gameTitle": "Oyun adı",
  "hardwareProfileId": null,
  "deviceLinkId": null,
  "source": "MANUAL",
  "status": "ACTIVE",
  "startedAt": "2026-01-01T10:00:00Z",
  "endedAt": null,
  "durationSeconds": null,
  "sampleCount": 0
}
```
24 saatten uzun süredir `ACTIVE` kalan eski oturum otomatik `ABANDONED` yapılır (`endedAt = startedAt + 24 sa`) ve yeni başlatmayı engellemez.

#### Hata Durumları
- 400: Geçersiz/eksik gövde, bilinmeyen alan (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 409: Zaten aktif oturum var (`ACTIVE_SESSION_EXISTS`); 1000 oturum sınırı (`SESSION_LIMIT_REACHED`)
- 422: Oyun yok (`GAME_NOT_FOUND`); profil yok/başkasının (`HARDWARE_PROFILE_NOT_FOUND`); bağlantı yok/başkasının/devre dışı (`DEVICE_LINK_NOT_FOUND`)
- 429: Hız sınırı
- 503: Game/Hardware yanıtsız veya sözleşme dışı (`GAME_SERVICE_UNAVAILABLE`, `HARDWARE_SERVICE_UNAVAILABLE`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions

Diğer mikroservisler:
Game GAME-15 (`/api/v1/game/games/batch`, anonim) ve Hardware HW-17 (`/api/v1/hardware/profiles/batch`, kullanıcı Bearer'ı iletilir). Çağrılar transaction dışında yapılır; yeniden deneme yoktur.

#### Test Durumu
INTEGRATION (PostgreSQL Testcontainers, gerçek filtre zinciri, kullanıcı token'ı gerçek Auth kaynak kodundan üretilen JWKS ile imzalı). Game/Hardware **yerel sapma (mock)**; gerçek servislerle E2E DEFERRED_CONTRACT / NOT_VERIFIED.


> **REC-09 / V24 — `measurementContext` (isteğe bağlı):** Body'ye
> `"measurementContext": {"hardwareProfileVersion": 7, "resolution": "1920x1080", "graphicsPreset": "HIGH", "renderingMode": "NATIVE_RASTER"}`
> eklenebilir (yalnız bu alanlar; fazlası 400). Bağlam için `hardwareProfileId` ve `deviceLinkId`
> zorunludur; owner'ın gerçek Hardware profil sürümü doğrulanır. Oturum değiştirilemez bağlamla
> doğar ve yanıtta `measurementContext` döner. Ek hatalar: 409 `MEASUREMENT_PROFILE_VERSION_CHANGED`
> (profil sürümü değişmiş), 422 `HARDWARE_PROFILE_NOT_FOUND`, 503 `HARDWARE_SERVICE_UNAVAILABLE`.
> Bağlamsız başlatma eskisi gibi çalışır. Test: `PerformanceMeasurementContextIntegrationTest`.

### PERFORMANCE — Oturumları listele (PERF-03)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-05/10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
GET /api/v1/performance/sessions

#### Yetkilendirme
Owner (yalnız kendi oturumları)

#### Query Parameters
- page: int, varsayılan 0, ≥ 0
- size: int, varsayılan 20, 1..50
- gameId, hardwareProfileId, deviceLinkId: UUID, isteğe bağlı (PERF-19); birlikte verilirse AND
- status: `ACTIVE`, `COMPLETED`, `ABANDONED`, isteğe bağlı
- startedFrom, startedTo: ISO-8601 an, oturum başlangıcına göre yarı açık aralık `[startedFrom, startedTo)`; `startedFrom < startedTo`, sınırlar 2000-01-01..2200-01-01

#### Response — 200
```json
{
  "items": [ { "id": "UUID", "gameId": "UUID", "gameTitle": "Oyun adı", "hardwareProfileId": null, "deviceLinkId": null, "source": "MANUAL", "status": "COMPLETED", "startedAt": "2026-01-01T10:00:00Z", "endedAt": "2026-01-01T11:00:00Z", "durationSeconds": 3600, "sampleCount": 0 } ],
  "page": 0,
  "size": 20,
  "hasNext": false,
  "totalElements": 1
}
```
Sıra sabittir: `startedAt DESC, id DESC`. `totalElements` filtreye uyan toplam oturum sayısıdır (PERF-14).

#### Hata Durumları
- 400: Geçersiz `page`/`size`/filtre/zaman aralığı (`INVALID_REQUEST`)
- 401: Token yok/geçersiz
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Aktif oturum (PERF-03)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
GET /api/v1/performance/sessions/active

#### Yetkilendirme
Owner

#### Response — 200
Oturum nesnesi ([Oturum başlat](#performance--oturum-başlat-perf-03) ile aynı biçim, `status=ACTIVE`).

#### Hata Durumları
- 401: Token yok/geçersiz
- 404: Aktif oturum yok veya 24 saati aşmış (terk edilmiş sayılır) (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/active

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oturum detayı (PERF-03)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
GET /api/v1/performance/sessions/{sessionId}

#### Yetkilendirme
Owner (başkasının oturumu 404)

#### Path Parameters
- sessionId: UUID, zorunlu

#### Response — 200
Oturum nesnesi ([Oturum başlat](#performance--oturum-başlat-perf-03) ile aynı biçim).

#### Hata Durumları
- 400: `sessionId` UUID değil
- 401: Token yok/geçersiz
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (IDOR: başkasının/olmayan oturum aynı 404)

### PERFORMANCE — Oturumu bitir (PERF-04)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
POST /api/v1/performance/sessions/{sessionId}/end

#### Yetkilendirme
Owner

#### Path Parameters
- sessionId: UUID, zorunlu

#### Request Body (opsiyonel)
```json
{ "status": "COMPLETED" }
```
`status` yalnız `COMPLETED` (varsayılan) veya `ABANDONED`. `ACTIVE`, geçersiz değer ve istemci zamanı reddedilir. Bitiş zamanı sunucu saatidir.

#### Response — 200
```json
{
  "id": "UUID",
  "gameId": "UUID",
  "gameTitle": "Oyun adı",
  "hardwareProfileId": null,
  "deviceLinkId": null,
  "source": "MANUAL",
  "status": "COMPLETED",
  "startedAt": "2026-01-01T10:00:00Z",
  "endedAt": "2026-01-01T11:00:00Z",
  "durationSeconds": 3600,
  "sampleCount": 0
}
```
İdempotenttir: aynı bitiş durumu tekrar istenirse kayıt ve `version` değişmez. Eşzamanlı bitirmelerde hesap kilidi sayesinde tek kazanan oluşur.

#### Hata Durumları
- 400: Geçersiz gövde/durum (`INVALID_REQUEST`)
- 401: Token yok/geçersiz
- 404: Oturum yok veya başkasına ait
- 409: Oturum farklı bir sonuçla zaten bitmiş; mevcut sonuç ezilmez (`SESSION_ALREADY_ENDED`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/end

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (idempotent tekrar, 8 eşzamanlı bitirme, bitirme–silme yarışı, iyimser kilit, IDOR)

### PERFORMANCE — Oturumu sil (PERF-20)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
DELETE /api/v1/performance/sessions/{sessionId}

#### Yetkilendirme
Owner

#### Path Parameters
- sessionId: UUID, zorunlu

#### Response — 204
Gövde yok. Oturum ve bağlı raporu (CASCADE) kalıcı silinir; `ACTIVE` oturum da silinebilir.

#### Hata Durumları
- 401: Token yok/geçersiz
- 404: Oturum yok, başkasına ait veya zaten silinmiş (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Tüm oturumları sil (PERF-20)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-10, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
DELETE /api/v1/performance/sessions?confirm=true

#### Yetkilendirme
Owner (yalnız çağıranın verisi)

#### Query Parameters
- confirm: boolean, zorunlu; yalnız `true` kabul edilir

#### Response — 200
```json
{ "deletedSessions": 3 }
```
Çağıranın tüm oturumları ve raporları silinir; başka kullanıcılar etkilenmez. İdempotenttir (ikinci çağrı `0`). Cihaz bağlantıları ve senkronizasyon izni korunur.

#### Hata Durumları
- 400: `confirm` eksik veya `false` (`INVALID_REQUEST`)
- 401: Token yok/geçersiz
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions?confirm=true

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oyun performans raporu yaz (PERF-13)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
PUT /api/v1/performance/sessions/{sessionId}/report

#### Yetkilendirme
Owner. Oturum **COMPLETED** olmalıdır; oturum başına en çok bir rapor.

#### Path Parameters
- sessionId: UUID, zorunlu

#### Request Body
```json
{
  "resolution": "1920x1080",
  "graphicsPreset": "HIGH",
  "avgFps": 92.5,
  "p1LowFps": 61,
  "maxCpuTempC": 78,
  "maxGpuTempC": 81,
  "avgCpuUsagePercent": 55,
  "avgGpuUsagePercent": 97,
  "notes": "Elle girilen not"
}
```
`resolution` (`^[0-9]{3,5}x[0-9]{3,5}$`) ve `graphicsPreset` (`LOW|MEDIUM|HIGH|ULTRA|CUSTOM`) zorunlu. Ölçümler opsiyoneldir ve **girilmezse `null` kalır, sistem doldurmaz**; en az biri gerekir. Aralıklar: FPS > 0..1000, sıcaklık 0..150, kullanım 0..100, `p1LowFps ≤ avgFps`, `notes` ≤ 500. `source` her zaman `MANUAL`; istemci `source`/`sessionId` gönderemez.

#### Response — 201 (ilk yazım) / 200 (güncelleme)
```json
{
  "id": "UUID",
  "sessionId": "UUID",
  "resolution": "1920x1080",
  "graphicsPreset": "HIGH",
  "avgFps": 92.5,
  "p1LowFps": 61.0,
  "maxCpuTempC": 78.0,
  "maxGpuTempC": 81.0,
  "avgCpuUsagePercent": 55.0,
  "avgGpuUsagePercent": 97.0,
  "notes": "Elle girilen not",
  "source": "MANUAL",
  "createdAt": "2026-01-01T11:00:01Z",
  "updatedAt": "2026-01-01T11:00:01Z"
}
```
İdempotenttir: aynı değerlerle tekrar `200` döner ve kaydı değiştirmez; farklı değerler raporu tamamen değiştirir (tek satır).

#### Hata Durumları
- 400: Geçersiz alan/aralık/biçim, bilinmeyen alan (`INVALID_REQUEST`)
- 401: Token yok/geçersiz
- 404: Oturum yok veya başkasına ait
- 409: Oturum `COMPLETED` değil (`SESSION_NOT_COMPLETED`)
- 422: Hiç ölçüm yok (`REPORT_EMPTY`); `p1LowFps > avgFps` (`REPORT_INCONSISTENT`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/report

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION + DB CHECK kısıtları gerçek PostgreSQL'de doğrulandı. Otomatik/cihaz kaynaklı ölçüm bu fazda yoktur.

### PERFORMANCE — Oyun performans raporunu oku (PERF-13)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-07, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
GET /api/v1/performance/sessions/{sessionId}/report

#### Yetkilendirme
Owner

#### Path Parameters
- sessionId: UUID, zorunlu

#### Response — 200
Rapor nesnesi ([Rapor yaz](#performance--oyun-performans-raporu-yaz-perf-13) ile aynı biçim).

#### Hata Durumları
- 401: Token yok/geçersiz
- 404: Oturum veya rapor yok, ya da başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/report

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oyun performans raporunu sil (PERF-20)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
DELETE /api/v1/performance/sessions/{sessionId}/report

#### Yetkilendirme
Owner (başkasının raporu silinemez)

#### Path Parameters
- sessionId: UUID, zorunlu

#### Response — 204
Gövde yok. Yalnız rapor silinir; oturum korunur ve rapor yeniden yazılabilir.

#### Hata Durumları
- 401: Token yok/geçersiz
- 404: Rapor yok, zaten silinmiş veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/report

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oturum örneklerini sil (PERF-05..12)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
DELETE /api/v1/performance/sessions/{sessionId}/samples

#### Yetkilendirme
Owner (kullanıcı token'ı; cihaz token'ı kabul edilmez). Başkasının veya olmayan oturum aynı 404'ü döner.

#### Path Parameters
- sessionId: UUID, zorunlu

#### Response — 204
Gövde yok. Oturumun tüm ölçüm örnekleri silinir ve `sampleCount` 0'a döner; oturum ve rapor korunur. Örnek yoksa da 204 (idempotent). Silinen aralık yeniden gönderilebilir; hesap örnek kotası serbest kalır.

#### Hata Durumları
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 429: Hız sınırı
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/samples

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oturum örneklerini oku (PERF-14/19)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
GET /api/v1/performance/sessions/{sessionId}/samples

#### Yetkilendirme
Owner (kullanıcı token'ı; cihaz/servis token'ı kabul edilmez). Başkasının veya olmayan oturum aynı 404'ü döner.

#### Path/Query Parameters
- sessionId: UUID, zorunlu
- metric: `CPU_TEMP_C`, `GPU_TEMP_C`, `CPU_USAGE_PERCENT`, `GPU_USAGE_PERCENT`, `RAM_USED_MB`, `VRAM_USED_MB`, `DISK_READ_MBPS`, `DISK_WRITE_MBPS`, `FAN_RPM`, `FPS` (kanonik büyük harf); verilmezse tümü
- from: ISO-8601 an, isteğe bağlı, `capturedAt >= from`
- to: ISO-8601 an, isteğe bağlı, `capturedAt < to`; `from < to` olmalı, sınırlar 2000-01-01..2200-01-01
- page: int, varsayılan 0, ≥ 0
- size: int, varsayılan 100, 1..500

#### Response — 200
```json
{
  "items": [ { "metric": "FPS", "unit": "FPS", "capturedAt": "2026-01-01T10:00:01Z", "value": 60.0 } ],
  "page": 0,
  "size": 100,
  "hasNext": false
}
```
Sıra sabittir: `capturedAt, metric, id`. Yanıt yalnız ölçümü taşır (örnek/cihaz/oturum iç kimlikleri yok). `Cache-Control: private, no-store`.

#### Hata Durumları
- 400: Geçersiz `metric`/`from`/`to`/`page`/`size` (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/samples

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION (okuma uçlarında hız sınırı yok; bkz. I-26)

### PERFORMANCE — Oturum istatistikleri (PERF-15)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
GET /api/v1/performance/sessions/{sessionId}/stats

#### Yetkilendirme
Owner (kullanıcı token'ı). Başkasının veya olmayan oturum aynı 404'ü döner.

#### Path/Query Parameters
- sessionId: UUID, zorunlu
- metric, from, to: örnek okuma ucundakiyle aynı (isteğe bağlı)

#### Response — 200
```json
{
  "sessionId": "UUID",
  "sampleCount": 3,
  "metrics": [
    { "metric": "FPS", "unit": "FPS", "count": 3, "sessionCount": 1, "avg": 60.0, "min": 30.0, "max": 90.0,
      "firstAt": "2026-01-01T10:00:00Z", "lastAt": "2026-01-01T10:00:02Z" }
  ]
}
```
Değerler yalnız saklanmış gerçek örneklerden hesaplanır. Örneği olmayan metrik listede **yer almaz** (0 ile doldurulmaz); örneksiz oturum `sampleCount=0`, `metrics=[]` döner. `sampleCount` metriklerin `count` toplamıdır. Sıra: metrik adı.

#### Hata Durumları
- 400: Geçersiz `metric`/`from`/`to` (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/stats

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Hesap istatistikleri (PERF-15/19)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB, planlı)

#### Endpoint
GET /api/v1/performance/stats

#### Yetkilendirme
Owner (yalnız kendi oturumları; başka hesaplarla toplama yoktur).

#### Query Parameters
- gameId, hardwareProfileId, deviceLinkId: UUID, isteğe bağlı oturum filtresi
- status: `ACTIVE`, `COMPLETED`, `ABANDONED`, isteğe bağlı
- startedFrom, startedTo: ISO-8601 an, oturum başlangıcına göre yarı açık aralık `[startedFrom, startedTo)`
- metric: tek metrik, isteğe bağlı

#### Response — 200
```json
{
  "sessionCount": 3,
  "sampleCount": 4,
  "metrics": [
    { "metric": "FPS", "unit": "FPS", "count": 3, "sessionCount": 2, "avg": 80.0, "min": 40.0, "max": 100.0,
      "firstAt": "2026-01-01T10:00:00Z", "lastAt": "2026-01-01T12:00:00Z" }
  ]
}
```
Ortalama **örnek ağırlıklıdır** (oturum ortalamalarının ortalaması değil). `sessionCount` filtreye uyan tüm oturumları (örneksizler dahil) sayar; metrik `sessionCount` o metrikten örneği olan oturumları. Örneksiz sonuçta `metrics=[]`. Maliyet notu: hesap kotası (500.000 örnek) tek sorguda taranabilir üst sınırdır (I-27).

#### Hata Durumları
- 400: Geçersiz filtre/metrik/zaman aralığı (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/stats

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Oturum grafik serisi (PERF-16)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (PWEB-06, uygulanmış consumer; canlı tarayıcı kabulü NOT VERIFIED)

#### Endpoint
GET /api/v1/performance/sessions/{sessionId}/series

#### Yetkilendirme
Owner (kullanıcı token'ı). Başkasının veya olmayan oturum aynı 404'ü döner.

#### Path/Query Parameters
- sessionId: UUID, zorunlu
- metric: zorunlu, tek metrik
- from, to: isteğe bağlı zaman penceresi (`captured_at`, yarı açık)
- maxPoints: int, varsayılan 300, 10..1000

#### Response — 200
```json
{
  "sessionId": "UUID",
  "metric": "FPS",
  "unit": "FPS",
  "resolution": "BUCKET",
  "downsampled": true,
  "bucketMillis": 199991,
  "aggregation": "AVG_MIN_MAX",
  "totalSamples": 20000,
  "points": [ { "at": "2026-01-01T10:00:00Z", "value": 54.5, "min": 30.0, "max": 79.0, "count": 200 } ]
}
```
Pencerede en çok `maxPoints` örnek varsa `resolution=RAW` (her nokta gerçek örnek, `count=1`, `bucketMillis=null`, `aggregation=NONE`). Daha fazlaysa örnekler gerçek ilk/son zamanları arasında **eşit genişlikli kovalara** bölünür; her nokta kovanın ortalama/min/max/örnek sayısını taşır, `at` kova başlangıcıdır ve yanıt açıkça `downsampled=true` ile bunu bildirir. Nokta sayısı `maxPoints`'i aşmaz; `totalSamples` toplam örnek sayısını korur (kovaların `count` toplamı). Veri yoksa `points=[]`.

#### Hata Durumları
- 400: `metric` yok/bilinmeyen, `maxPoints` aralık dışı, geçersiz zaman (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; cihaz/servis token'ı
- 403: Hesap pasif/silinmeye alınmış
- 404: Oturum yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
API Gateway üzerinden /api/v1/performance/sessions/{sessionId}/series

Diğer mikroservisler:
-

#### Test Durumu
INTEGRATION

### PERFORMANCE — Hesabın donanım profili performans özeti (Hardware, PERF-21)

Durum: IMPLEMENTED — REQ-04-A Auth izni ve üretim Hardware summary tüketicisi mevcut
Sorumlu: Alper
Tüketici servisler: Hardware (`GET /api/v1/hardware/profiles/{profileId}/performance-summary`)

#### Endpoint
GET /internal/v1/accounts/{accountId}/performance-summary

#### Yetkilendirme
Servis token'ı (`svc+jwt`): tek `aud=performance-service`, `sub=svc:hardware-service`, kapsamlar içinde `summary:read`, `account_id` = yoldaki `accountId`. Auth'un güncel Hardware token'ı `devices:verify summary:read` taşır. Başka konu/yetersiz kapsam/yanlış hesap → 403; token yok, kullanıcı/cihaz token'ı veya yanlış audience → 401. Gateway üzerinden dışarı açılmaz.

#### Path/Query Parameters
- accountId: UUID, zorunlu
- hardwareProfileId: UUID, zorunlu

#### Response — 200
```json
{
  "hardwareProfileId": "UUID",
  "sessionCount": 2,
  "sampleCount": 3,
  "lastMeasuredAt": "2026-01-01T10:00:10Z",
  "metrics": [ { "metric": "FPS", "unit": "FPS", "count": 2, "sessionCount": 2, "avg": 60.0, "min": 50.0, "max": 70.0, "firstAt": "2026-01-01T10:00:00Z", "lastAt": "2026-01-01T10:00:10Z" } ]
}
```
Yalnız **o hesabın, o donanım profiliyle, tamamlanmış (`COMPLETED`)** oturumları özetlenir. Oturum/oyun/cihaz kimliği, oyun adı veya ham örnek **dönmez**. Ölçüm yoksa `sessionCount=0`, `metrics=[]`, `lastMeasuredAt=null`. Başka hesapların verisiyle toplama yapılmaz. `Cache-Control: private, no-store`.

#### Hata Durumları
- 400: Eksik/geçersiz `hardwareProfileId` (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; yanlış audience; kullanıcı/cihaz token'ı
- 403: Yanlış servis konusu, kapsam veya hesap bağı; hesap pasif
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Hardware → Performance (RestClient; servis token'ı Auth'tan alınır, REQ-04-A)

#### Test Durumu
INTEGRATION + izole gerçek Auth HTTP kabulü PASS: Hardware istemci token'ıyla özet 200; başka hesap veya Recommendation kimliğiyle 403. Üretim Hardware tüketicisi ve owner HTTP ucu gerçek dört servisli kabulde 28/28 PASS: aktif/tamamlanmış oturum, gerçek v2 ölçümler, owner izolasyonu ve silme sonrası güncellik. [Güncel kanıt](../docs-hardware/integration/performance-profile-summary.md). [Önceki Auth izni kanıtı](../docs-performance/integration/auth/auth-integration-06.md).

### PERFORMANCE — Oyun performans referansı (Recommendation, PERF-21)

Durum: IMPLEMENTED — REQ-04-A Auth izni tanımlı; TASK 3 Recommendation tüketicisi eklendi
Sorumlu: Alper
Tüketici servisler: Recommendation

#### Endpoint
GET /internal/v1/accounts/{accountId}/games/{gameId}/performance-reference

#### Yetkilendirme
Servis token'ı (`svc+jwt`): `aud=performance-service`, `sub=svc:recommendation-service`, `scope=reference:read`, `account_id` = yoldaki `accountId`. Diğer kurallar özet ucuyla aynı.

#### Path/Query Parameters
- accountId, gameId: UUID, zorunlu
- hardwareProfileId: UUID, isteğe bağlı (verilirse yalnız o profil)

#### Response — 200
```json
{
  "gameId": "UUID",
  "hardwareProfileId": null,
  "reliable": true,
  "sessionCount": 2,
  "fpsSampleCount": 100,
  "avgFps": 54.5,
  "minFps": 30.0,
  "maxFps": 79.0,
  "lastMeasuredAt": "2026-01-01T10:00:10Z"
}
```
Yalnız hesabın tamamlanmış oturumlarındaki **FPS** örnekleri kullanılır. `fpsSampleCount` 60'ın altındaysa `reliable=false` ve `avgFps/minFps/maxFps=null` döner (eşik varsayımdır, I-24); veri yoksa `fpsSampleCount=0`. Tahmin/doldurma yapılmaz; oturum veya cihaz kimliği dönmez.

#### Hata Durumları
- 400: Geçersiz kimlik (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; yanlış audience; kullanıcı/cihaz token'ı
- 403: Yanlış servis konusu, kapsam veya hesap bağı; hesap pasif
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Recommendation → Performance (RestClient; servis token'ı Auth'tan alınır, REQ-04-A)

#### Test Durumu
INTEGRATION + izole gerçek Auth HTTP kabulü PASS: Recommendation istemci token'ıyla referans 200; başka hesap veya Hardware kimliğiyle 403. Olumlu veri hesaplama testleri gerçek Auth `ServiceClientTokenIssuer` çıktısını kullanır; bozuk kapsam/konu testleri yerel imzalıdır. [Üretici kanıtı](../docs-performance/integration/auth/auth-integration-06.md).
TASK 3'te Recommendation üretim tüketicisi eklendi; exact game/profile/account ve reference:read bağı testlidir.
Bu özet resolution/preset/provenance/profileVersion taşımadığından reliable=true dahi tahmin güveni
sayılmaz; tüketici FPS tahmini üretmez. [Tüketici kanıtı ve canlı E2E sınırı](../docs-recommendation/testings/task-03-tests.md).

### PERFORMANCE — Bağlamlı FPS kanıtı (Recommendation, REC-09 / PERF-12/13/21)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Recommendation

#### Endpoint
GET /internal/v1/accounts/{accountId}/games/{gameId}/performance-evidence

#### Yetkilendirme
`performance-reference` ile aynı: servis token'ı (`svc+jwt`), `aud=performance-service`,
`sub=svc:recommendation-service`, `scope=reference:read`, `account_id` = yoldaki `accountId`.

#### Path/Query Parameters
- accountId, gameId: UUID, zorunlu
- hardwareProfileId: UUID, zorunlu
- hardwareProfileVersion: tamsayı ≥ 0, zorunlu
- resolution: `^[1-9][0-9]{2,4}x[1-9][0-9]{2,4}$` (her kenar 100–16384), zorunlu
- graphicsPreset: `LOW|MEDIUM|HIGH|ULTRA`, zorunlu
- renderingMode: `NATIVE_RASTER`, zorunlu

#### Response — 200
```json
{
  "contractVersion": "fps-evidence-v1",
  "gameId": "UUID",
  "hardwareProfileId": "UUID",
  "hardwareProfileVersion": 7,
  "resolution": "1920x1080",
  "graphicsPreset": "HIGH",
  "renderingMode": "NATIVE_RASTER",
  "status": "SUFFICIENT",
  "source": "AUTHENTICATED_DEVICE",
  "contextVerification": "OWNER_SNAPSHOT_DEVICE_DECLARATION",
  "method": "SESSION_MEDIAN_P10_P90_IQR_1_5_V1",
  "confidenceCeiling": "LOW",
  "consideredSessionCount": 3,
  "sessionCount": 3,
  "observedSampleCount": 330,
  "inlierSampleCount": 330,
  "excludedSampleCount": 0,
  "lowerReferenceFps": 51.4,
  "upperReferenceFps": 58.2,
  "firstMeasuredAt": "2026-01-01T10:00:00Z",
  "lastMeasuredAt": "2026-01-03T10:00:00Z",
  "windowLimited": false,
  "limitations": ["DEVICE_CONTEXT_NOT_ATTESTED", "GAME_BUILD_AND_BACKGROUND_LOAD_UNCONTROLLED",
    "HISTORICAL_RANGE_NOT_CURRENT_MEASUREMENT", "MAX_20_SESSIONS_600_SAMPLES_30_DAYS"]
}
```
Yalnız hesabın, **aynı oyun/profil/profil sürümü/çözünürlük/preset/renderingMode** bağlamına
bağlı COMPLETED oturumları kullanılır; son 30 gündeki en yeni 20 oturum, oturum başına son
600 FPS örneği. IQR 1.5 aykırı değer filtresi; oturum yeterliliği ≥ 60 inlier ve ≥ 60 sn ölçüm
yayılımı; `SUFFICIENT` için ≥ 3 uygun oturum. Aralık oturum P10/P90 değerlerinin medyanıdır.
Yetersiz/veri yok: `status=INSUFFICIENT_DATA`, alt/üst `null`. Eşikler mühendislik varsayımıdır;
kalibre edilmiş doğruluk veya istatistiksel güven iddiası yoktur. Bağlamsız eski oturumlar ve
manuel raporlar kanıta katılmaz. `Cache-Control: no-store`.

#### Hata Durumları
- 400: Geçersiz/eksik parametre (`INVALID_REQUEST`)
- 401: Token yok/geçersiz; yanlış audience; kullanıcı/cihaz token'ı
- 403: Yanlış servis konusu, kapsam veya hesap bağı; hesap pasif
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend:
-

Diğer mikroservisler:
Recommendation → Performance (RestClient; servis token'ı Auth'tan alınır)

#### Test Durumu
INTEGRATION PASS (Testcontainers PostgreSQL 17): `PerformanceEvidenceIntegrationTest` (12) —
3 uygun oturum SUFFICIENT/51–59, <3 oturum, veri yok, 60/61/59 sınırı, aykırı değer sayımı,
farklı bağlamların karışmaması, legacy/ACTIVE/30 gün üstü/yabancı oturum dışlama, 20 oturum
penceresi (`windowLimited`), 600 örnek tavanı, 401/403/400, DB CHECK/FK, indeks. Recommendation
tüketici testleri `HardwareAssessmentApiIntegrationTest` içindedir (85/85 modül PASS).

### PERFORMANCE — Oyuncu deneyimi paylaşımı ve keşfi (PERF-22)

Durum: IMPLEMENTED
Sorumlu: Alper
Tüketici servisler: Frontend (Performance paneli: Deneyim paylaş, deneyim akışı. Profil > Performans Değerlendirmelerim: kendi paylaşımları. Oyun sayfası > Oyuncu deneyimleri: `gameId` filtreli keşif.)

Ayrı `performance_experiences` tablosu (V25). Mevcut özel oturum/rapor/örnekler okunmaz, taşınmaz ve
otomatik yayımlanmaz; aktif oturum etkilenmez. Masaüstü uygulaması, cihaz bağı veya senkronizasyon izni
gerekmez. Tüm yanıtlar `Cache-Control: no-store, private`. Yetkilendirme: kullanıcı Bearer token'ı (Owner).

Donanım özeti (CPU, GPU, RAM) sunucuda, çağıranın Bearer'ı ile Hardware HW-17 çağrılarak üretilir
(sahiplik Hardware'de doğrulanır; istemci donanım değeri gönderemez) ve yayın anında dondurulur.
Oyun, Game GAME-15 ile doğrulanır. Peer çağrıları DB işleminin dışındadır; peer kesintisi 503 verir, kayıt oluşmaz.

#### Endpoint'ler
- GET /api/v1/performance/experiences/preview?hardwareProfileId={UUID}: yayında görünecek özet, kayıt yapmaz.
  200 `{ "hardware": { "cpuName", "gpuName", "ramGb" }, "publishable": true }`
- POST /api/v1/performance/experiences: yayımla. 201 yeni kayıt, 200 aynı `clientRequestId` tekrarı (idempotent).
- GET /api/v1/performance/experiences?gameId&hardwareProfileId&similarOnly&resolution&graphicsPreset&page&size: keşif (oyun verilmezse tüm oyunlar).
- GET /api/v1/performance/experiences/mine: çağıranın kayıtları (yayında ve yayından kaldırılmış).
- PUT /api/v1/performance/experiences/{id}: sahibi değerleri/notu düzenler; donanım özeti değişmez.
- POST /api/v1/performance/experiences/{id}/unpublish: yayından kaldır (idempotent, keşiften hemen çıkar).
- POST /api/v1/performance/experiences/{id}/publish: yeni açık onayla tekrar yayımla, gövde `{ "consent": true }`.
- DELETE /api/v1/performance/experiences/{id}: kalıcı sil, 204.

#### Request Body — POST
```json
{
  "clientRequestId": "UUID",
  "gameId": "UUID",
  "hardwareProfileId": "UUID",
  "resolution": "1920x1080",
  "graphicsPreset": "HIGH",
  "avgFps": 75.0,
  "note": "İsteğe bağlı kısa not (en çok 500 karakter)",
  "consent": true
}
```
`consent` açıkça `true` olmalıdır. `avgFps` 0 ile 1000 arasında (0 hariç). `graphicsPreset`:
`LOW|MEDIUM|HIGH|ULTRA|CUSTOM`. `resolution`: `^[0-9]{3,5}x[0-9]{3,5}$`. Bilinmeyen alan (ör. userId) reddedilir.
PUT gövdesi: `resolution`, `graphicsPreset`, `avgFps`, `note`.

#### Query Parameters — keşif
- gameId: UUID, isteğe bağlı; verilmezse tüm oyunların paylaşımları (Kampanyalar benzeri akış) listelenir
- hardwareProfileId: UUID, isteğe bağlı; verilirse çağıranın kendi bilgisayarına benzerler öne alınır
- similarOnly: boolean, varsayılan false; true ise yalnız en az bir gerekçesi (GPU/CPU/RAM) eşleşen paylaşımlar döner.
  `hardwareProfileId` olmadan true gönderilirse 400
- resolution, graphicsPreset: isteğe bağlı filtreler
- page ≥ 0 (varsayılan 0), size 1–50 (varsayılan 20)

Benzerlik yalnız katalog CPU/GPU ürün kimliği ve RAM eşitliğinden gelir; sıralama GPU, CPU, RAM ağırlığı,
sonra yeni yayın. Eşleşme gerekçeleri: `SAME_GPU`, `SAME_CPU`, `SAME_RAM`. Bilgisayar seçilmezse gerekçe boştur.
Eksik bilgide tam eşleşme iddia edilmez. Ağırlıklar mühendislik varsayımıdır. Tek bir beyandan kararlı FPS
veya uyumluluk garantisi türetilmez; kartlar "Oyuncu beyanı" olarak gösterilmelidir.

#### Response — keşif 200
```json
{
  "items": [{
    "id": "UUID", "authorId": "UUID | null", "gameId": "UUID", "gameTitle": "Örnek Oyun",
    "hardware": { "cpuName": "Ryzen 5 5600", "gpuName": "RTX 3060", "ramGb": 16 },
    "resolution": "1920x1080", "graphicsPreset": "HIGH", "avgFps": 75.0, "note": "…",
    "publishedAt": "2026-11-30T10:00:00Z", "matchReasons": ["SAME_GPU"], "mine": false
  }],
  "page": 0, "size": 20, "hasNext": false, "totalElements": 1
}
```
`authorId` paylaşanın hesap kimliğidir (2026-12-18, geriye uyumlu alan eklemesi). **Görünürlük sunucuda uygulanır
(2026-12-18):** Performance sayfadaki başka yazarların kimliklerini çağıranın kendi Bearer'ıyla User Service toplu kart
ucuna (`POST /api/v1/user/profiles/batch`, sayfa başına tek istek, en çok 50 kimlik) sorar. User'ın izleyiciye kart
döndürmediği yazar (olmayan/silinmiş, yasaklı, devre dışı, izleyiciyle iki yönlü engelli) için `authorId` **null**
döner; hesap UUID'si yanıtta yer almaz ve kartlar aynı hesaba bağlanamaz. User'a ulaşılamaz, 200 dışı veya bozuk yanıt
verirse kapalı başarısızlıktır: başka yazarların `authorId` alanı null döner, liste yine 200 ile gelir. Çağıranın kendi
kayıtlarında (`mine: true`) `authorId` her zaman doludur. User kartı profil gizlilik ayarına bakmaz (User sözleşmesi,
Review `REVIEW_AUTHOR` ile aynı kural); hesap/engel durumu esas alınır. Ad, kullanıcı adı ve avatar istemcide aynı toplu
kartla çözülür; `authorId` null, eksik (eski yanıt) veya kartı dönmeyen yazar için istemci nötr "Silinmiş veya
erişilemeyen kullanıcı" etiketi gösterir, profil bağlantısı vermez. Cihaz kimliği,
bilgisayar profili kimliği, katalog ürün kimlikleri, bilgisayar adı, seri numarası ve ham sensör verisi dönmez.
`GET /mine` yanıtı (`MyExperienceResponse`) yalnız sahibine `hardwareProfileId`, `status`
(`PUBLISHED|UNPUBLISHED`), `consentedAt`, `publishedAt`, `createdAt`, `updatedAt`, `version` ekler.

#### Hata Durumları
- 400: Geçersiz gövde/parametre (`INVALID_REQUEST`)
- 401: Token yok/geçersiz
- 404: Kayıt yok veya başkasına ait (`PERFORMANCE_NOT_FOUND`)
- 409: `IDEMPOTENCY_KEY_REUSED` (aynı kimlik farklı içerik), `EXPERIENCE_LIMIT_REACHED` (hesap başına 200)
- 422: `EXPERIENCE_CONSENT_REQUIRED`, `GAME_NOT_FOUND`, `HARDWARE_PROFILE_NOT_FOUND`, `HARDWARE_SUMMARY_EMPTY`
- 429: Hız sınırı
- 503: Game/Hardware ulaşılamıyor (fail-closed, kayıt yok)
- 500: Beklenmeyen sunucu hatası

#### Bağlantı
Frontend: IMPLEMENTED (Performans ana sayfası: `experience-hub.tsx` akış + paylaşım formu, `experience-feed.tsx` Hardware araç çubuğuyla, `experience-share.tsx`; kartlar `experience-card.tsx` ile `authorId` üzerinden yazar satırı ve yayın tarihi gösterir. `matchReasons` yanıtta kalır, arayüz kullanmaz; "Bilgisayarım" filtresi arayüzden kaldırıldı)
Profil: IMPLEMENTED (`GET /experiences/mine` yönetimi "Performans Değerlendirmelerim" sekmesinde: `profile-performance.tsx` → `my-experiences.tsx`)
Oyun sayfası: IMPLEMENTED (`game-experiences.tsx`, `GET /experiences?gameId=` ile o oyunun paylaşımları aynı kart ve yazar satırıyla; uç oturum istediği için misafire giriş bağlantısı gösterilir)
API Gateway üzerinden /api/v1/performance/experiences/**

Diğer mikroservisler:
Performance → Game (GAME-15 toplu çözümleme), Performance → Hardware (HW-17, çağıranın Bearer'ı),
Performance → User (`POST /api/v1/user/profiles/batch`, doğrudan `USER_SERVICE_URL`, çağıranın Bearer'ı; yalnız keşif
yanıtında yazar görünürlüğü için, yeni ENV yok)

#### Test Durumu
INTEGRATION PASS (Testcontainers PostgreSQL 17): `PerformanceExperienceIntegrationTest` (19, 2026-12-18) — 401,
önizleme ve sızıntı yokluğu, kartta `authorId` dönmesi ve cihaz/profil kimliği olmaması, User kartı dönmeyen
(engelli/gizli) yazarın UUID'sinin HTTP yanıtında hiç geçmemesi, User 503'te başka yazarların `authorId`'sinin null
olup kendi kaydının korunması, User'a izleyici Bearer'ının iletilmesi, onay zorunluluğu, doğrulama/IDOR, boş donanım özeti, aktif oturumun korunması,
retry/idempotency ve Hardware 503 sonrası kayıt yokluğu, dondurulmuş özet, benzerlik sıralaması, filtre/sayfalama,
düzenle/yayından kaldır/tekrar yayımla/sil, hesap silme. UNIT PASS: `UserServiceAuthorDirectoryTest` (5; 50'lik
gruplama, Bearer'sız/boş istekte çağrı yapmama, 503/bozuk gövde/beklenmeyen şekil/ulaşılamayan User'da kapalı
başarısızlık). User toplu kartı testte YEREL SAPMADIR; gerçek User ile canlı doğrulama ayrıca raporlanır.
FRONTEND PASS (2026-12-18): Vitest (API gövde/CSRF/kodlama, taslak doğrulama, `authorId` ile yazar satırı, `authorId`
eksik/null eski yanıtta akış ve oyun detayı listesinin çökmeden nötr etiket göstermesi, oyun araması
klavye/Escape, Enter ile seçim sonrası odağın "Oyunu kaldır"a ve kaldırınca arama alanına geçmesi, profil sekmesi
yönetim eylemleri) ve Playwright `e2e/performance-experiences.spec.ts` (iki ayrı tarayıcı
bağlamı, ortak sahte backend: hesap 1 yayımlar, hesap 2 kartı yazar bağlantısıyla görür, yayından kaldırınca kaybolur;
kısmi hata sonrası aynı clientRequestId ile tekrar; 320px'te uzun yazar adıyla yatay taşma yok).
CANLI KABUL PASS (2026-11-30): Yerel Gateway ve gerçek Auth, Game, Hardware, Performance servisleriyle
üç test hesabı, beş donanım profili ve üç oyunda yayınlama, benzerlik, filtreleme, oyun sekmesi,
düzenleme, yayından kaldırma, onayla yeniden yayımlama ve silme doğrulandı.

## NOTIFICATION

Sorumlu: Ortak (mesaj ve arkadaşlık bildirimleri: Umut; etkinlik, topluluk ve haber bildirimleri: Nisa; ekip onayıyla; haber bildirimleri kullanıcı izniyle 2026-12-19) · Gateway: `/api/v1/notification/**`

Ortak kurallar: kimlik yalnız token sahibidir (`sub`); başkasının bildirimi okunamaz ve değiştirilemez. Durum değiştiren istekler Gateway CSRF denetimine tabidir. Hatalar `ProblemDetail` + `code`. Mesaj içeriği saklanmaz ve dönmez. Saklama 30 gün.

### NOTIFICATION — Bildirimleri listele (FR-NOT)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/notification/notifications

#### Yetkilendirme
Authenticated (yalnız kendi bildirimleri)

#### Query Parameters
- unread: boolean, varsayılan `false`
- cursor: string, opsiyonel (önceki yanıtın `nextCursor` değeri; opaktır)
- limit: 1–50, varsayılan 20

#### Response — 200
Sıra: `updatedAt` yeniden eskiye. `nextCursor` son sayfada yoktur.
```json
{
  "items": [
    {
      "id": "uuid",
      "type": "MESSAGE",
      "subjectId": "uuid — MESSAGE için sohbet kimliği",
      "conversationType": "DIRECT | GROUP",
      "actorId": "uuid — son gönderen",
      "count": "int — okunmadan biriken mesaj",
      "read": false,
      "createdAt": "ISO-8601",
      "updatedAt": "ISO-8601"
    }
  ],
  "nextCursor": "string"
}
```
Etkinlik bildirimlerinde (`EVENT_REMINDER`, `EVENT_CANCELLED`, `EVENT_UPDATED`) `subjectId` etkinliğin kimliğidir, `conversationType` `null` döner ve ek olarak `event` nesnesi gelir (diğer türlerde gövdede yer almaz; boş alanlar yazılmaz):
```json
{
  "event": {
    "title": "string — olay anındaki etkinlik adı",
    "startsAt": "ISO-8601 — hatırlatmada ve tarihi değişen güncellemede",
    "endsAt": "ISO-8601 — yalnız tarihi değişen güncellemede",
    "minutesUntilStart": "int 1–180 — yalnız hatırlatmada, teslim anına göre",
    "scheduleChanged": "boolean — yalnız güncellemede"
  }
}
```
Topluluk bildirimlerinde (`POST_UPVOTED`, `POST_DOWNVOTED`, `POST_COMMENTED`; sorumlu: Nisa) `subjectId` gönderinin kimliğidir, `conversationType` `null` döner ve ek olarak `community` nesnesi gelir (diğer türlerde gövdede yer almaz; boş alanlar yazılmaz):
```json
{
  "community": {
    "postId": "uuid — bildirimin gönderisi (subjectId ile aynı)",
    "commentId": "uuid — yalnız POST_COMMENTED: bildirimin yorumunun/yanıtının kimliği",
    "reply": "boolean — yalnız POST_COMMENTED: true ise alıcının yorumuna verilmiş yanıttır"
  }
}
```
- `POST_UPVOTED`: `actorId` son oy verendir; `count` okunmadan biriken farklı oy verenlerin sayısıdır (aynı kişinin tekrar oyu sayılmaz).
- `POST_DOWNVOTED`: **artık üretilmez** (2026-12-19: aşağı oy bildirim oluşturmaz). Tür API uyumluluğu için korunur; bu karardan önce yazılmış kayıtlar listelenmeye devam eder, `actorId` her zaman `null` döner (sunucuda yalnız hesap silme için tutulur), `count` o kayıttaki aşağı oy sayısıdır.
- `POST_COMMENTED`: **her yorum ve her yanıt ayrı bildirimdir** (V155, 2026-12-18): `actorId` yorumu yazan, `commentId` o yorum, `createdAt` o yorumun bildirim zamanıdır ve `count` 1'dir; aynı gönderiye gelen yorumlar birleştirilmez. Frontend bildirime tıklanınca `/topluluk/gonderi/{postId}?comment={commentId}` açar ve yalnız o yorumu vurgular. V155 öncesinde birleştirilmiş eski kayıtlar olduğu gibi kalır (`count` > 1 olabilir; `commentId` son yorumdur). Oy bildirimleri birleştirilmeye devam eder.

Haber bildirimlerinde (`NEWS_UPVOTED`, `NEWS_COMMENTED`; V156, 2026-12-19; sorumlu: Nisa) `subjectId` haberin (içeriğin) kimliğidir, `conversationType` `null` döner ve ek olarak `news` nesnesi gelir (diğer türlerde gövdede yer almaz; boş alanlar yazılmaz):
```json
{
  "news": {
    "contentId": "uuid — bildirimin haberi (subjectId ile aynı)",
    "commentId": "uuid — yalnız NEWS_COMMENTED: bildirimin yorumunun/yanıtının kimliği",
    "reply": "boolean — yalnız NEWS_COMMENTED: true ise alıcının yorumuna verilmiş yanıttır"
  }
}
```
- `NEWS_UPVOTED`: `POST_UPVOTED` ile aynı birleştirme: aynı haberin okunmamış bildirimi tekrar açılmaz, `actorId` son oy verendir, `count` farklı oy verenlerin sayısıdır. Content her kişinin o habere ilk yukarı oyunda tek olay üretir. Aşağı oy bildirimi yoktur.
- `NEWS_COMMENTED`: her yorum ve yanıt ayrı bildirimdir (`count` 1). Frontend tıklanınca `/topluluk/haberler/{contentId}?comment={commentId}` açar (`NEWS_UPVOTED` için yalnız haber).

#### Hata Durumları
- 400: `INVALID_LIMIT`, `INVALID_CURSOR`, `MALFORMED_REQUEST`
- 401: Kimlik yok/geçersiz

#### Bağlantı
Frontend: API Gateway üzerinden /api/v1/notification/notifications (navbar zili 15 sn'de bir okur).

#### Test Durumu
UNIT + INTEGRATION (gerçek PostgreSQL). 2026-12-18 modül `clean verify`: 44 test PASS (topluluk türleri `CommunityNotificationTest` 15), Checkstyle/PMD 0, değişen satır kapsamı %98,2. DEV uçtan uca (2026-12-18): yukarı/aşağı oy ve yorum/yanıt bildirimleri `community` alanıyla döndü, aşağı oyda `actorId` `null`; zilden yanıt bildirimine tıklayınca gönderi açıldı ve yorum vurgulandı (Playwright).
Haber türleri (2026-12-19): `NewsNotificationTest` (INTEGRATION, 10) listede `news` alanını, birleştirme ve okundu davranışını doğrular; modül `verify` PASS. Frontend tıklama yönlendirmesi `notification-provider.test.tsx` ve `notification-presenter.test.ts` ile PASS. DEV (2026-12-20), V156 uygulandı: gerçek content olaylarıyla `NEWS_UPVOTED` ve `NEWS_COMMENTED` (yorum kimliğiyle) sahibine düştü, okundu işaretleme okunmamış sayısını bir düşürdü ve satır `read=true` oldu; aşağı oy, kendi oyu ve kendi yorumu bildirim üretmedi, oy geri alınıp verilince ikinci bildirim açılmadı.

### NOTIFICATION — Okunmamış sayısı

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
GET /api/v1/notification/notifications/unread-count

#### Yetkilendirme
Authenticated

#### Response — 200
`{ "count": 2 }` — okunmamış bildirim (hedef) sayısı.

#### Hata Durumları
- 401: Kimlik yok/geçersiz

#### Bağlantı
Frontend: API Gateway üzerinden (zil sayıyı listeden hesapladığı için şu an çağırmıyor).

#### Test Durumu
INTEGRATION PASS

### NOTIFICATION — Okundu işaretle

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: Frontend

#### Endpoint
POST /api/v1/notification/notifications/{id}/read
POST /api/v1/notification/notifications/read-all

#### Yetkilendirme
Owner

#### Path/Query Parameters
- id: UUID
- subjectId: UUID, opsiyonel (yalnız `read-all`; verilirse yalnız o sohbetin bildirimleri)

#### Response — 204
Gövde yok; tekrar çağrı zararsızdır.

#### Hata Durumları
- 401: Kimlik yok/geçersiz
- 404: `NOTIFICATION_NOT_FOUND` (yok ya da başkasının)

#### Bağlantı
Frontend: API Gateway üzerinden. Ekranda açık olan sohbet için `read-all?subjectId=` çağrılır.

#### Test Durumu
INTEGRATION PASS

### NOTIFICATION — Olay alımı (iç uç)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: messaging-service, social-service, event-service, community-service, content-service

#### Endpoint
POST /internal/events (Gateway'e kapalı)

#### Yetkilendirme
Auth servis token'ı: `aud=notification-service`, `scope=events:ingest`, `sub=svc:<producer>`

#### Request Body
Zarf (docs/architecture.md §6.2). Desteklenen: `MessageSent` v1 (`producer=messaging-service`), `FriendRequestSent` v1 ve `FriendRequestAccepted` v1 (`producer=social-service`), `EventReminderDue` v1, `EventCancelled` v1 ve `EventUpdated` v1 (`producer=event-service`, sorumlu: Nisa), `PostLiked` v1, `PostDownvoted` v1, `CommentCreated` v1 ve `PostReposted` v1 (`producer=community-service`, sorumlu: Nisa), `NewsUpvoted` v1 ve `NewsCommented` v1 (`producer=content-service`, sorumlu: Nisa; 2026-12-19). Yükler için content: CONTENT → "Giden olay sözleşmeleri (haber bildirimleri)". Yükler için bkz. MESSAGING, SOCIAL, EVENT ve COMMUNITY → Giden olay sözleşmeleri. Token'daki `sub`, zarftaki `producer` ile aynı olmalıdır; başka üretici adına gönderilen olay 422 alır.

#### Response — 204
`eventId` ile tekildir; tekrar teslim etkisizdir. Her alıcıda hedef başına okunmamış tek bildirim: mesajda sohbet, arkadaşlıkta karşı hesap.
- `FriendRequestSent`: alıcıya `FRIEND_REQUEST`.
- `FriendRequestAccepted`: isteği gönderene `FRIEND_REQUEST_ACCEPTED`; alıcıdaki okunmamış istek bildirimi okunmuş olur.
- Bildirim listesinde bu iki türde `subjectId` karşı hesabın kimliğidir, `conversationType` `null` döner.
- Etkinlik olayları (NOT-EVT-01/02/03): `recipientIds` içindeki katılımcılara sırasıyla `EVENT_REMINDER`, `EVENT_CANCELLED`, `EVENT_UPDATED`; hedef etkinliktir. İşlemi yapan (`actorId`) alıcılardan çıkarılır. Başlamış etkinliğin hatırlatması işlenmiş sayılır ama bildirim üretmez. Aynı etkinliğin okunmamış aynı tür bildirimi yeni olayda tekrar açılmaz: son olayın bilgisi yazılır ve `count` artar.
- Topluluk olayları (COM-16/COM-18): `PostLiked` → `recipientId`'ye `POST_UPVOTED`; `PostDownvoted` doğrulanır ve işlenmiş sayılır ama bildirim üretmez (2026-12-19; eski `POST_DOWNVOTED` kayıtları korunur, `actorId` listede gizli); `CommentCreated` → `recipientIds` (1–2 kişi: gönderi sahibi ve varsa üst yorumun sahibi) için `POST_COMMENTED`; alıcı `parentAuthorId` ise `reply=true`. Hedef gönderidir (`target_type=POST`). İşlemi yapan alıcılardan çıkarılır; silinmiş hesabın olayı bildirim üretmez. Oyda aynı gönderinin okunmamış aynı tür bildirimi tekrar açılmaz, `count` artar; aynı kişinin tekrarı sayılmaz. Yorum/yanıt (`POST_COMMENTED`) birleştirilmez (V155): her `CommentCreated` alıcı başına ayrı satır açar; aynı olayın yeniden işlenmesi inbox ve `uq_notifications_user_event` ile tek satırda kalır. Mesaj, arkadaşlık ve etkinlik birleştirme kuralları değişmedi. `PostReposted` alınır ve işlenmiş sayılır ama bildirim üretmez (frontend türü yok). `postId`/`commentId` zarftaki `aggregateId` ile uyuşmazsa ya da alıcı alanları bozuksa 400 `INVALID_EVENT`.
- Haber olayları (V156, 2026-12-19): `NewsUpvoted` → `recipientId`'ye `NEWS_UPVOTED` (`aggregateId` = `contentId` olmalı); `NewsCommented` → `recipientIds` (1–2 kişi) için `NEWS_COMMENTED`, alıcı `parentAuthorId` ise `reply=true` (`aggregateId` = `commentId` olmalı). Hedef haberdir (`target_type=NEWS`). İşlemi yapan alıcılardan çıkarılır; silinmiş hesabın olayı bildirim üretmez. Yük inbox kaydından önce doğrulanır; uyuşmazlık ya da bozuk alan 400 `INVALID_EVENT` ve hiçbir yan etki bırakmaz. `eventId` ile tek kez uygulanır. Topluluk ve haber yorum bildirimleri aynı alıcıda ayrı kalır. Başka servisin token'ıyla content-service adına haber olayı gönderilemez (`sub` ≠ `svc:content-service` → 403).

#### Hata Durumları
- 400: `INVALID_EVENT`, `VALIDATION_FAILED`
- 401 / 403: token yok, yanlış hedef, kapsam ya da üretici
- 422: `UNSUPPORTED_EVENT` (bilinmeyen tür/sürüm/üretici; kabul edilmiş sayılmaz, üreticide kalır)

#### Bağlantı
Diğer mikroservisler: `POST {NOTIFICATION_SERVICE_URL}/internal/events`. Community olayları community outbox aktarıcısından gelir (Auth'ta `community-service → notification-service` izni `events:ingest`). Haber olayları content outbox aktarıcısından gelir (Auth'ta `content-service → notification-service` izni `events:ingest`, 2026-12-19).

#### Test Durumu
INTEGRATION PASS (mesaj ve arkadaşlık). Etkinlik olayları: `EventNotificationTest` (INTEGRATION, 9) ve `EventNotificationHandlerTest` (UNIT, 1) PASS (2026-12-17, main birleşmesi sonrası modül `clean verify`: 29 test, Checkstyle/PMD/coverage geçti). DEV uçtan uca (2026-12-17): gerçek Gateway → Event outbox → Notification ile hatırlatma (120 dk), iptal (iki iptal isteğinde tek bildirim) ve güncelleme (iki değişiklik tek okunmamış satırda, `count` 2, `scheduleChanged` true) doğrulandı; outbox/inbox kimlikleri birebir eşleşti, organizatöre bildirim gitmedi. Mesaj ve arkadaşlık bildirimleri DEV'de canlı doğrulanmadı: DEV messaging/social konteynerleri main öncesi derleme (yalnız entegrasyon testleriyle doğrulandı).
Aşağı oy bildirimsiz (2026-12-19): `CommunityNotificationTest` aşağı oy olayının bildirimsiz işlenip tekrarında tek inbox kaydı kaldığını, aynı gönderinin yukarı oy bildirimine dokunmadığını, bozuk aşağı oy yükünün yine 400 döndüğünü ve eski `POST_DOWNVOTED` kaydının aktörü gizli listelendiğini doğrular.
Yorum bildirimlerinin ayrılması (V155, 2026-12-18): `CommunityNotificationTest` aynı gönderiye üç yorumda üç ayrı satır, her yanıtın ayrı satırı, aynı olayın iki kez işlenmesinde tek satır ve eski birleşik satırın korunmasını doğrular; modül `clean verify` 47 test PASS, Checkstyle 0, değişen satır kapsamı %98,2.
Topluluk olayları (2026-12-18): `CommunityNotificationTest` (INTEGRATION, 15) PASS; modül `clean verify` 44 test, Checkstyle/PMD 0. DEV uçtan uca: gerçek Gateway → Community outbox → Notification ile `PostLiked`, `PostDownvoted`, `CommentCreated` (yorum ve yanıt) SENT oldu ve doğru alıcılara bildirim düştü; aynı oy tekrarında, oy geri almada ve kendi gönderisine oyda olay üretilmedi; community outbox'ta bekleyen/başarısız kayıt kalmadı. Etkinlik iptal bildirimi aynı DEV derlemesinde regresyon olarak tekrar doğrulandı (`EVENT_CANCELLED`, `community` alanı yok).
Haber olayları (2026-12-19): `NewsNotificationTest` (INTEGRATION, 10: sahibine yukarı oy, birleşme ve tek uygulama, her yorumun ayrı satırı, yanıtta `reply`, kendi işlemi bildirimsiz, okundu sonrası yeni satır, bilinmeyen tür 422, başka üretici reddi, bozuk yükte yan etki yok, topluluk/haber yorumu ayrı) PASS; modül `verify` PASS. Gönderen taraf content `NewsNotificationRelayHttpIntegrationTest` ve `NotificationEventClientTest`. DEV (2026-12-20) gerçek content-service token'ıyla uçtan uca doğrulandı (bkz. CONTENT → "Giden olay sözleşmeleri").

### NOTIFICATION — Hesap verisi silme (iç uç, D4)

Durum: IMPLEMENTED
Sorumlu: Umut
Tüketici servisler: auth-service

#### Endpoint
DELETE /internal/v1/accounts/{accountId}

#### Yetkilendirme
`sub=svc:auth-service`, `scope=account:erase`, `account_id` yoldakiyle aynı

#### Response — 204
Hesabın alıcısı ya da göndereni olduğu bildirimler silinir; sonradan gelen olaylar yok sayılır. İdempotent.

#### Hata Durumları
- 401 / 403

#### Bağlantı
Diğer mikroservisler: Auth hesap silme dağıtımı (`ltz.auth.deletion.targets` içinde `notification`).

#### Test Durumu
INTEGRATION PASS

## ADMIN

Sorumlu: Ortak (belirlenecek; Community yorum hedefi ve rapor reddi, Content haber vakaları: Nisa) · Gateway: `/api/v1/admin/**`

### ADMIN — Community gönderi ve yorum moderasyonu (GAME-11)

Durum **IMPLEMENTED**. Sorumlu **Admin Service** (yorum hedefi ve rapor reddi, 2026-12-19: Nisa; Content haber ve haber yorumu vakaları, 2026-12-20: Nisa). Tüketiciler **Admin frontend, Community Service, Content Service**.

#### Endpoint ve Yetkilendirme

- `GET /api/v1/admin/moderation/cases?page=0` — `ADMIN` veya `MODERATOR` kullanıcı oturumu. Sayfa 0–10.000, sabit boyut 20. Yanıt 200 ve `[{id,targetType,targetId,postId,authorId,reportCount,status,pendingAction,failedAction,sourceService,contextId}]` (`sourceService` ve `contextId` 2026-12-20'de eklendi; alan eklemesidir). Content vakalarında (V164) `targetType` `NEWS` (haber, resmî duyuru dahil) ya da `NEWS_COMMENT`, `sourceService` `content-service`, `contextId` haber yorumu vakasında yorumun haberi, diğerlerinde null; önizleme Content `GET /api/v1/content/moderation/targets/{type}/{id}` ile okunur. Content vakasında karar Content'e gider: `HIDE`→`REMOVE`, `RESTORE`, `DISMISS`; resmî duyuruda yalnız `ADMIN` kararı uygulanır (Content `403` döner, karar `FAILED` olur ve vaka yeni karar alır). `targetType` `POST` veya `COMMENT`, `targetId` raporlanan içeriktir; `postId` geriye uyumluluk için yalnız gönderi vakasında doludur (yorum vakasında null; yorumun gönderisi Community `GET /api/v1/community/admin/targets/COMMENT/{id}` ile okunur). `status` değeri `OPEN`, `RESOLVED` (gizlendi) veya `DISMISSED` (rapor reddedildi), `pendingAction` değeri `HIDE`, `RESTORE`, `DISMISS` veya null olur. Reddedilmiş vakaya aynı hedef için yeni rapor gelirse vaka yeniden `OPEN` olur. `failedAction`, vakanın son kararı Community'ye deneme sınırı içinde iletilemeyip `FAILED` olduysa o kararın türüdür, aksi halde null. Liste son rapor zamanına göre (yeniden eskiye) sıralanır; eski vakaya gelen yeni rapor vakayı öne taşır.
- `POST /api/v1/admin/moderation/cases/{caseId}/actions` — aynı rol ve Gateway oturum kuralları. `caseId` UUID. Gövde `{ "action": "HIDE | RESTORE | DISMISS", "reason": "1–500 karakter" }`. `HIDE` ve `DISMISS` açık vakada, `RESTORE` gizlenmiş vakada verilir; aksi 409. `DISMISS` içeriği değiştirmez, Community'de açık raporları `DISMISSED` yapar. Yanıt 202 ve `{id,applyStatus:"PENDING_APPLY"}`. Kararı veren kullanıcı imzalı oturumdan alınır. Kullanıcı, yazarı kendisi olan gönderi ya da yorum için karar veremez (403). Son karar `FAILED` olduysa aynı vaka için yeni karar verilebilir.
- `POST /internal/events` — yalnız `sub=svc:community-service` ya da (2026-12-20) `sub=svc:content-service`, `aud=admin-service`, `scope=events:ingest` taşıyan kısa ömürlü servis token'ı; zarftaki `producer` token'ın servisiyle aynı olmalıdır (aksi 403). Content yalnız `NEWS`/`NEWS_COMMENT` hedefleri açar (başka tür `IGNORED`); `NEWS_COMMENT` için yükte `contentId` zorunludur (yoksa 400). Community yalnız `POST`/`COMMENT` açar. Gateway üzerinden açılmaz. Community sözleşmesindeki `ContentReported` v1 zarfını alır. Raporu olay ve rapor kimliğiyle tekilleştirir. Yanıt 200 ve `{eventId,outcome}`. Gönderi ve yorum raporları `PROCESSED` veya `DUPLICATE`, başka hedef türü `IGNORED` döner. Gönderi ve yorum aynı kimliği taşısa da ayrı vakadır.

#### Hata Durumları

400 geçersiz giriş, 401 geçersiz veya eksik oturum, 403 yetersiz rol, servis kimliği ya da kendi gönderisi için karar, 404 bulunmayan dosya, 409 bekleyen karar veya geçersiz durum geçişi, 422 iç uçta desteklenmeyen olay.

#### Bağlantı ve Test Durumu

`/en/admin/moderation` ve `/tr/yonetim/moderasyon` kuyruk ve karar ekranıdır. Görünür gönderi önizlemesi kullanıcı etkileşimiyle açılır ve mevcut Community detay ve oyun bağlantılarını kullanır. Admin, Community'ye `ModerationActionTaken` v1 olayını `POST /internal/events` ile gönderir. Aynı karar tekrar gönderildiğinde olay kimliği korunur. Başarılı alım kararı `APPLIED` yapar. Teslim denemesi sınırlıdır (`ltz.admin.moderation.max-attempts`, varsayılan 20, artan bekleme en çok 3840 sn): sınır aşılırsa karar `FAILED` olur, hata günlüğe yazılır, ekran "iletilemedi" uyarısı gösterir ve vaka yeni karara açılır. `AUTH_ADMIN_SERVICE_CLIENT_SECRET` boşsa açılışta ve bekleyen karar varken en çok 10 dakikada bir WARN yazılır; `prod` ya da `production` profilinde servis açılmaz. PostgreSQL V161 kuyruk, teslim durumu ve yalnız eklemeli denetim kaydını oluşturur. V162 `FAILED` durumunu ve `last_reported_at` sıralama kolonunu ekler. V163 yalnız CHECK kısıtlarını genişletir: hedef türü `COMMENT`, vaka durumu `DISMISSED`, karar `DISMISS` (veri değişmez). Teslim edilen olay `{targetType, targetId, action}` yükünü ve `aggregateId=targetId` taşır; Community bu olayı gönderi ve yorum için mevcut `ModerationService` ile uygular. Ortak yönetim konsolundaki Community → Raporlar bölümü aynı kuyruğu gösterir.

Admin paketi derlendi ve yerel Gateway anonim liste isteğini 401 ile reddetti. İzole PostgreSQL ile beş Admin testi geçti. Bu testler rol denetimini, V161 uygulamasını, rapor tekilleştirmeyi, audit kaydını ve geçici Community hatasında aynı olay kimliğiyle yeniden teslimi kapsar. Moderasyon ekranının hedefli testleri ve üretim derlemesi geçti. Kalıcı yerel ortamda Community raporu Admin kuyruğuna ulaştı. MODERATOR oturumunda ekran üzerinden verilen HIDE ve RESTORE kararları 202 döndü, audit kayıtlarıyla eşleşti ve Game ile Community arayüzlerine yansıdı. Gateway eksik ve geçersiz CSRF başlıklı istekleri 403 ile reddetti.

Content haber vakaları (2026-12-20, Nisa): V164 `source_service` ve `target_type` CHECK'lerini genişletir, kaynak–hedef uyumu kısıtını ve `context_id` kolonunu ekler (mevcut veri değişmez). Teslim, kaynağa göre Community ya da Content'e (`ltz.admin.content.url`, varsayılan `CONTENT_SERVICE_URL`) gider; Content'e karar veren kimliği, denetim kaydındaki rolü ve gerekçe gönderilir; Content 4xx (429/401 dışı) kalıcı red sayılıp karar `FAILED` olur. Moderasyon ekranı haber/yorum etiketlerini, haber önizlemesini ve habere bağlantıyı gösterir. Testler (2026-12-20): `ModerationControllerTest` (Content kimliği ve üreticisiyle `NEWS` raporu PROCESSED/DUPLICATE, `NEWS_COMMENT` haberini `contextId` olarak taşır, haber kimliği olmayan yorum raporu 400, Content kaynağında Community hedef türü IGNORED, kimlik–üretici uyuşmazlığı 403, desteklenmeyen olay 422), `CommunityModerationDeliveryTest` (Content teslimi `aud=content-service` token'ı, `CONTENT`/`REMOVE` eşlemesi, karar veren, rol ve gerekçe; kalıcı 422 reddi `reject`; 429/401 ve token yokluğu ya da yanlış onay ertelenir), `ModerationPersistenceTest` (Content yorum vakası `context_id` korur, ret yalnız güncel sürümde `FAILED` yapar ve vaka yeni karar alır). Admin `-Pci verify` izole PostgreSQL ile geçti (30 test, 0 hata, 0 atlama; coverage %93,0, değişen satırlar %98,8). DEV (2026-12-20, V164 uygulandı): Content raporları kuyruğa `NEWS` ve `NEWS_COMMENT` vakası olarak düştü (`context_id` doğru). Yönetici oturumuyla liste ve karar teslimi: NOT VERIFIED (DEV'de yönetici oturumu kullanılamadı).

Yorum vakası ve rapor reddi (2026-12-19, Nisa): izole PostgreSQL ile Admin 21 testi geçti (yorum vakası, aynı kimlikli gönderi ve yorumun ayrı vakası, DISMISS ve yeni raporla yeniden açılma, yanlış durumda 409, yorum reddinin teslim yükü). Moderasyon ekranının Vitest testleri yorum önizlemesini, gizlemeyi, reddetmeyi ve kendi yorumunda formun gizlenmesini kapsar. DEV admin_db yedeklenip yalnız bu dalın test kayıtları kaldırıldı, V161–V163 izole kopyada ve DEV'de gerçek Flyway ile uygulandı. DEV uçtan uca: yorum raporu `COMMENT` vakası oldu (`postId=null`), DISMISS yorumu görünür bıraktı ve raporu `DISMISSED` yaptı, HIDE yorumu gizledi ve raporu `RESOLVED` yaptı, RESTORE yorumu geri açtı, açık vakada RESTORE ve reddedilmiş vakada yeni karar 409 döndü; gönderi raporu `postId` ile geldi, HIDE/RESTORE gönderiye yansıdı.
