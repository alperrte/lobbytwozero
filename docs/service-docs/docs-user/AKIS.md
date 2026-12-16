# User Service — Akış Özeti

Kodu ilk kez okuyanlar için: servis ne yapar, istek nereden girer, hangi sınıflardan geçer.
Uç sözleşmeleri [docs/api.md](../../api.md) `## USER` başlığındadır.

## 1. Servis ne yapar?

Oyuncu profilinin sahibidir: görünen ad, biyografi, avatar/kapak, gizlilik, tercihler, onboarding, bağlı hesapların görünürlüğü ve diğer servislerin okuduğu özet bilgiler.
Parola ve token Auth'tadır. User hiçbir servisi senkron çağırmaz; dış veri yalnız olayla gelir.

Kod: `backend/services/user-service/src/main/java/com/ltz/user`

## 2. Giriş noktaları

| İş | Uç (`/api/v1/user` altında) | Controller |
| --- | --- | --- |
| Kendi profili | `GET /me`, `PATCH /me/profile` | `MeController` |
| Avatar, kapak | `PUT/DELETE /me/avatar`, `/me/cover`; `GET /media/{fileName}` | `MediaController` |
| Gizlilik | `GET/PUT /me/privacy` | `PrivacyController` |
| Tercihler, onboarding | `/me/preferences`, `/me/onboarding`, `/me/onboarding/complete` | `PreferenceController` |
| Rızalar | `GET/PUT /me/consents` | `ConsentController` |
| Bağlı hesaplar | `/me/linked-accounts` | `LinkedAccountController` |
| Başkasının profili, arama | `/profiles/...`, `/search` | `PublicProfileController` |
| Yönetici araması | `GET /admin/profiles/search` | `AdminProfileController` |

Servisler arası uçlar (`/internal/...`): `POST /internal/events` (olay girişi), `DELETE /internal/v1/accounts/{accountId}` (hesap silme), dil, gizlilik kararı, öneri adayları ve durum sorguları.

**Kimlik:** `SecurityConfig` tanımsız her şeyi kapatır. Açık olanlar sağlık, medya dosyası, açık profil ve toplu profil kartıdır. Kullanıcı uçları Auth'un access token'ını, iç uçlar servis token'ını ister.

## 3. Ana akışlar

### 3.1 Profil nasıl oluşur?

1. Auth `USER_REGISTERED` olayını `POST /internal/events` ile gönderir.
2. `EventIngestService`: olay türü biliniyor mu, gönderen o türü gönderebilir mi, sürüm doğru mu; aynı olay ikinci kez işlenmez (inbox kaydı aynı veritabanı işlemindedir).
3. `ProfileProvisioner` profili açar. Profil açmanın tek yolu budur; silinmiş hesap yeniden açılmaz.
4. Olay gecikirse `ProfileService` ilk `GET /me` isteğinde profili aynı yoldan oluşturur.

Aynı giriş; hesap durumu, bağlı dış kimlik, arkadaşlık/engelleme ve kütüphane/inceleme özeti olaylarını da alır.

### 3.2 Profil güncelleme

Kimlik yalnız token'dan okunur; istekte başka bir kullanıcının kimliği verilemez (IDOR, yani başkasının kaydına erişme, yapısal olarak kapalıdır).

1. `ProfileText` metinleri temizler (NFC, kırpma, gizli karakter reddi) ve listeleri doğrular (oyuncu türü en çok 5).
2. `ProfileService.update` sürümü karşılaştırır (`CONCURRENT_MODIFICATION`).
3. Görünen ad **değiştiyse** yeni ad kuralı uygulanır: en çok 15 karakter ve küfür yok (`Profanity`, LFP'deki listenin kopyası).
   Kayıtlı ad aynen geri gelirse kural atlanır; böylece eski 32 karakterlik adlar biyografi gibi alanların kaydını engellemez.

### 3.3 Başkasının profilini görme

1. `PublicProfileService` profili bulur.
2. `PrivacyRules` izleyiciye göre hangi alanların görüneceğine karar verir:

| İzleyici | Görebildiği |
| --- | --- |
| Profil sahibi | Her şey |
| Arkadaş | `PUBLIC` ve `FRIENDS` alanlar |
| Giriş yapmış üye | Yalnız `PUBLIC` alanlar |
| Ziyaretçi | Yalnız ayrıntılı profili `PUBLIC` olanın açık alanları |

3. Profil yoksa, hesap kapalı/silinmekteyse ya da izleyici engelliyse **hep aynı 404** döner; hangisi olduğu anlaşılmaz.

Diğer servisler aynı kuralı `PrivacyDecisionService` üzerinden sorar. Emin olunamayan durumda cevap "hayır"dır ve toplu sorgu sabit sayıda veritabanı sorgusu yapar.

### 3.4 Avatar ve kapak yükleme

`MediaService` sırası:

1. Görsel incelenir ve temizlenir (`ImageIoInspector`, `GifSanitizer`, `ExifOrientation`; konum gibi üst veriler atılır).
2. Yeni dosyalar yazılır (`LocalFileMediaStorage`).
3. Tek veritabanı işleminde eski kayıt `PENDING_DELETE`, yeni kayıt `CURRENT` olur.
4. Eski dosyalar işlem tamamlandıktan sonra silinir; silinemezse `MediaCleanupService` yeniden dener.

Bu sıra sayesinde yarıda kalan yüklemede profil bozulmaz.

### 3.5 Hesap silme

Auth, `DELETE /internal/v1/accounts/{accountId}` çağırır → `AccountErasureService`:

1. Önce dosyalar silinir. Silinemezse 503 döner, hiçbir kayıt silinmez ve Auth sonra yeniden dener.
2. Sonra tek işlemde hesap "silindi" işaretlenir, profil ve bağlı kayıtlar kaldırılır.

Aynı çağrı tekrar gelirse sorun çıkmaz (idempotent).

## 4. Sorulabilecek sorular

**Profil neden Auth'ta değil?** Kimlik bilgisi (parola, token) ile herkese açık profil farklı risk taşır; ayrı servis ve ayrı veritabanı Auth'un yüzeyini küçültür.

**User neden başka servisi çağırmıyor?** Döngüsel bağımlılık ve zincirleme kesinti olmasın diye; gereken veri olayla gelip burada saklanır.

**Aynı olay iki kez gelirse?** Inbox kaydı yakalar, ikinci kez uygulanmaz.

**Küfür listesi neden kopya?** Servisler kod paylaşmaz. Aynı liste LFP (ilan), User (görünen ad) ve Auth (kullanıcı adı) içinde durur; liste değişirse üçü birlikte güncellenir.

**Gizlilik neden tek sınıfta?** Profil, arama ve servisler arası karar aynı kuralı kullansın; kural iki yerde farklılaşmasın.

**Yüklenen dosya gerçekten görsel mi, nasıl biliniyor?** Uzantıya güvenilmez, içerik çözülür ve doğrulanır (`ImageIoInspector`).

## 5. Veritabanı ve testler

- Kendi veritabanı `user_db`, migration aralığı V71–V80.
- Testler Testcontainers kullanır, Docker açık olmalıdır:
  `mvn -B -f backend/pom.xml -pl services/user-service clean verify`
