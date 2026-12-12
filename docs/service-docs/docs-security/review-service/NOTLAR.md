# review-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Hamza.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- `contextLoads` testi `AUTH_SERVICE_URL` ister; CI test profili (`-Pci`) bunu sağlar. Profil dışı koşuda değişkeni ver.

## 11 Aralık 2026 — GAME-26 katılımcı uçları (kod hazır, Game bayrağı KAPALI)

- Review, Game'in kimlik koordinasyonuna katılımcıdır (prepare/finalize/durum, migration **V197**, kullanıcı onaylı numara; `game_identity_operations`). Sayılan ilişkiler: `game_ratings`, `reviews` (soft-DELETED dahil), `game_recommendations`.
- Yazma engeli `RatingWriter`, `RecommendationWriter`, `ReviewWriter` içindedir; silme ve hesap silme engellenmez. Çözücü işçi karar doğrulanmadan engeli kaldırmaz.
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (258 test, Checkstyle yeni ihlal 0, kapsam kapısı). Gerçek Auth + Game + katılımcılar ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.
