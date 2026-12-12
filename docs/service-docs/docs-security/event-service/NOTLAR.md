# event-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Nisa.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- Henüz kayıtlı bir not yok.

## 11 Aralık 2026 — GAME-26 katılımcısı (kod hazır, Game bayrağı KAPALI)

- Event, Game'in kimlik koordinasyonuna katılımcıdır: `/internal/v1/game-identity/operations/{id}/prepare|finalize` ve `GET .../{id}` (migration V118, `game_identity_operations`). Sayılan ilişki `events.game_id` (tüm durumlar); etkinlik oluşturma `EventWriter` içinde aynı transaction'da oyun advisory kilidiyle korunur.
- Event → Auth istemcisi yeni: `AuthServiceTokenClient` (`AUTH_EVENT_SERVICE_CLIENT_SECRET`; boşsa kapalı ve karar sorgusu yapılmaz → engel kalkmaz). Çözücü Game'den `game-identity:decision:read` ile kararı sorar; karar doğrulanmadan engel KALKMAZ.
- Servis token'ı doğrulayıcısı çoklu alıcılı (`aud` listesinde birden çok hedef) token'ı artık reddeder (yalnız servis token'ları; kullanıcı token'ı doğrulaması değişmedi).
- Bu değişiklikler Nisa'nın servisinde, kullanıcının açık GAME-26 yetkisiyle Hamza tarafından yapıldı; Nisa'nın insan incelemesi BEKLİYOR.
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (286 test, Checkstyle/PMD yeni ihlal 0, kapsam kapısı). Gerçek çok servisli koşu: `node ops/game26-integration.mjs`. Sonar ve DEV dağıtımı NOT VERIFIED.
