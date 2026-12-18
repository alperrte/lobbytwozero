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

## 16 Aralık 2026 — GAME-11 Easter Egg içerik yönetimi

Community paylaşım formundaki Easter Egg seçeneği kanonik oyun, başlık, açıklama, HTTPS kaynak ve isteğe bağlı görseller kullanır. Game formu aynı `POST /api/v1/community/posts` ucuna yazar. Community kayıt, sahiplik, raporlama ve moderasyondan sorumludur. Game oyun kimliğini doğrular ve Community'de görünür olan kaydı okur. Mevcut `posts` modeli ve migration geçmişi kullanılır.

Kaynak düz metnin sonundaki `Source:` satırıdır. Sunucu bağlantıya istek göndermez. Kaynak otomatik olarak doğrulanmış sayılmaz. 120 saniye içindeki aynı yazar ve aynı içerik tekrarı, kota elverirse mevcut görünür gönderiyi döndürür. Gönderi kartı ve detayda başlık, metin, kaynak ve görseller okuyucu spoilerı açana dek gizlenir. Repost önizlemesi orijinale bağlantı verir ve korunmuş içeriği gömülü yanıta almaz. Düzenleme ve silme mevcut sahiplik kurallarına tabidir. Gizlenmiş ve silinmiş içerikler oyun listesi, toplamı ve detayından çıkar.

Hedefli Community backend paketi 91, PostgreSQL migration doğrulaması 3 testle geçti. İzole Community ve yerel Game ile çalışan tarayıcı testinde Witcher 3 ve Cyberpunk 2077 örnekleri Game formundan, RDR2 örneği Community formundan oluşturuldu. İki arayüz aynı gönderi kimliğini kullandı. Kaynak, spoiler, yanlış oyun için 404, tekrar isteğinde aynı kayıt, yetkisiz yazmada 403 ve sahip düzenleme/silme kontrolleri geçti. RDR2 örneğine izole Community olay ucundan `HIDE` kararı verildiğinde içerik Game panelinden kalktı. `RESTORE` sonrası içerik yeniden okunabildi. Geçici PostgreSQL kaldırıldı. Kalıcı yerel Community'de üç örnek oyun için anonim liste 0 döndü. Kalıcı ortamda mevcut hesaplar ve gönderiler değiştirilmedi.

Sonraki kalıcı yerel kabulde üç örnek gerçek oturumla oluşturuldu ve kullanıcıya ait aynı Post ID'leri Game ve Community'de görüldü. Oyun eşleşmesi, kaynak, spoiler, yanlış oyun için 404 ve RDR2 düzenlemesinin iki arayüze yansıması doğrulandı. Community outbox relay'i `ltz.outbox.relay.event-type=ContentReported` ile yalnız Admin rapor olaylarını işleyebilir. Varsayılan filtre boş, relay varsayılan olarak kapalıdır.

GAME-11 kapsam kontrolünde rehber ve oyuncu deneyimi türlerinin API'de desteklendiği, paylaşım formunda ise seçilemediği bulundu. Form iki türü de kanonik oyun, başlık ve isteğe bağlı HTTPS kaynakla gönderir. Game ve Community detayları bu kaynakları güvenli bağlantı olarak gösterir. Oyun deneyimleri, Performance Service ölçüm paylaşımlarından ayrı Community içeriği olarak kalır.

## 11 Aralık 2026 — GAME-26 katılımcı uçları (Hamza tarafından eklendi; Nisa gözden geçirecek)

- Community, Game'in kimlik koordinasyonuna katılımcıdır (prepare/finalize/durum, migration V183, `game_identity_operations`). Kullanıcının açık talimatıyla Hamza ekledi; servis sahibi Nisa'dır. Sayılan ilişkiler: `posts.game_id` ve `forums.game_id` (tüm durumlar).
- Yazma engeli yeni `GameLinkedWriter` ve `GameContentQuotaAdapter` içindedir (`PostService`, `ForumService` bunu kullanır). Bu nedenle mevcut Nisa testleri (`PostServiceTest`, `GameContentCreationTest`, `ForumServiceTest`, `ForumServiceIntegrationTest`, `ForumPostIntegrationTest`, `RepostServiceIntegrationTest`, `PostControllerTest`, `GameContentQuotaIntegrationTest`) yeni bağımlılığa uyarlandı; davranış beklentileri değişmedi.
- Önceden var olan, değiştirilmeyen özellik: servis-token çözücüsü audience listesinde `community-service` bulunan çok-audience token'ı kabul eder (Auth çok-audience token üretmez).
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (541 test, Checkstyle yeni ihlal 0; PMD uyarıları yalnız önceden var olan dosyalarda). Gerçek Auth + Game + katılımcılar ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.
