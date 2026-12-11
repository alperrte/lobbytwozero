# lfp-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Umut.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **Testler Docker ister.** Entegrasyon testleri Testcontainers ile `postgres:17-alpine` açar; Docker Desktop kapalıysa bağlam açılmaz ve testlerin çoğu çalışmaz (bu kod hatası değildir).
- **Engel kontrolü fail-closed.** `AUTH_LFP_SERVICE_CLIENT_SECRET` boşsa ya da Auth/Social ulaşılamazsa ilan listesi, detayı ve iletişim `503 BLOCK_CHECK_UNAVAILABLE` döner. DEV'de anahtar `node ops/dev.mjs` ile üretilir; Auth ve LFP aynı değeri almalıdır.
- **Oyun doğrulaması fail-closed.** game-service yanıt vermezse ilan açılmaz (`503 GAME_CATALOG_UNAVAILABLE`). Kart ucu kimliksizdir; istek sınırı yalnız game'in toplu kart ucundadır.
- **Test adlarında `_` yok.** Servisin Checkstyle borcu sıfır; `MethodName` kuralı test metotlarına da uygulanır (social'daki alt çizgili adlar dondurulmuş borçtur, örnek alınmaz).

## Ertelenen kararlar

- **Hesap durumu (askı/yasak):** `AccountStatusChanged` olayı tüketilmiyor (broker/iç olay ucu kararı bekliyor). Askıya alınan kullanıcının açık ilanları süresi dolana kadar listede kalır; yeni ilan açması Auth token'ı iptal edildiğinde zaten engellenir.
- **Bildirim:** ilan süresi dolunca sahibe bildirim yok (notification-service alıcı ucu tanımsız).
- **Metin araması** (`q`) indeks kullanmaz; ölçek büyürse `pg_trgm` (yeni eklenti, onay gerekir).

## 11 Aralık 2026 — GAME-26 katılımcısı (kod hazır, Game bayrağı KAPALI)

- LFP, Game'in kimlik koordinasyonuna katılımcıdır: `/internal/v1/game-identity/operations/{id}/prepare|finalize` ve `GET .../{id}` (migration V142, `game_identity_operations` + `ix_lfp_listings_game`). Sayılan ilişki `lfp_listings.game_id` (OPEN/CLOSED/EXPIRED); `game_title_snapshot` değiştirilmez. İlan oluşturma `ListingService.create` içinde aynı transaction'da oyun advisory kilidiyle korunur.
- Çözücü, mevcut `ServiceTokenPort` (`AUTH_LFP_SERVICE_CLIENT_SECRET`) ile Game'den `game-identity:decision:read` kararını sorar; yeni ENV yoktur. Karar doğrulanmadan engel KALKMAZ.
- Servis token'ı doğrulayıcısı çoklu alıcılı token'ı artık reddeder (yalnız servis token'ları).
- Bu değişiklikler Umut'un servisinde, kullanıcının açık GAME-26 yetkisiyle Hamza tarafından yapıldı; Umut'un insan incelemesi BEKLİYOR.
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (160 test, Checkstyle/PMD yeni ihlal 0, kapsam kapısı). Gerçek çok servisli koşu: `node ops/game26-integration.mjs`. Sonar ve DEV dağıtımı NOT VERIFIED.
