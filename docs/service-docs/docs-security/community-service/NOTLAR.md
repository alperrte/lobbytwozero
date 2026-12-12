# community-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Nisa.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- GAME-11 bağlantı kaybı: Hibernate rollback hatası `JpaSystemException` içinde,
  Hikari'nin SQLState taşımayan `SQLException("Connection is closed")` sebebiyle
  gelebilir. Yalnız bu dar rollback yolu veya kanıtlı bağlantı/timeout sebebi 503'e
  çevrilir; diğer JPA/transaction hataları 500 kalır. TransactionSystemException'ın
  sakladığı asıl uygulama hatası da kontrol edilir; cause taraması 32 adımla sınırlıdır.
- `GameContentDatabaseOutageIntegrationTest`, liste ve detay senaryolarında kendine
  ait PostgreSQL konteynerini durdurup ilk HTTP yanıtını sınar. Paylaşılan
  PostgreSqlIntegrationTest konteyneri veya DEV DB durdurulmaz. Controller ve gerçek
  kesinti testleri birlikte 14/14 geçti (7 Kasım 2026); tam kalite sonucu Game kabul
  belgesinde ayrıca tutulur.
- Son tam doğrulama: **501/501 PASS**, LINE %99,13, değişen executable satırlar %94,12;
  yeni kalite ihlali 0 (mevcut PMD borcu 6). Trivy runtime HIGH/CRITICAL 0; merkezi
  kontrol `BACKEND TEST CHECK PASSED`. Game/Community/Gateway fixture kabulü 17/17 PASS.

## 11 Aralık 2026 — GAME-26 katılımcı uçları (Hamza tarafından eklendi; Nisa gözden geçirecek)

- Community, Game'in kimlik koordinasyonuna katılımcıdır (prepare/finalize/durum, migration V183, `game_identity_operations`). Kullanıcının açık talimatıyla Hamza ekledi; servis sahibi Nisa'dır. Sayılan ilişkiler: `posts.game_id` ve `forums.game_id` (tüm durumlar).
- Yazma engeli yeni `GameLinkedWriter` ve `GameContentQuotaAdapter` içindedir (`PostService`, `ForumService` bunu kullanır). Bu nedenle mevcut Nisa testleri (`PostServiceTest`, `GameContentCreationTest`, `ForumServiceTest`, `ForumServiceIntegrationTest`, `ForumPostIntegrationTest`, `RepostServiceIntegrationTest`, `PostControllerTest`, `GameContentQuotaIntegrationTest`) yeni bağımlılığa uyarlandı; davranış beklentileri değişmedi.
- Önceden var olan, değiştirilmeyen özellik: servis-token çözücüsü audience listesinde `community-service` bulunan çok-audience token'ı kabul eder (Auth çok-audience token üretmez).
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (541 test, Checkstyle yeni ihlal 0; PMD uyarıları yalnız önceden var olan dosyalarda). Gerçek Auth + Game + katılımcılar ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.
