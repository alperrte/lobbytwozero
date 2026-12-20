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

## 18 Aralık 2026 — Oy, yönetim paneli ve yorum derin bağlantısı (Nisa)

- Yeni uçlar: `PUT/DELETE /posts/{id}/vote`, `GET /comments/{id}`, `/api/v1/community/admin/**` (5 uç, MODERATOR/ADMIN, `no-store`). Migration V184 (aşağı oy) ve V185 (moderasyon denetim kaydı). `PostViewResponse` sonuna `downvoteCount`, `myVote` eklendi (geriye dönük uyumlu).
- Yönetim uçları rol denetimini Community'de yapar; yanıtlar raporlayan ve moderatör kimliği döndürmez; denetim kaydındaki moderatör kimliği hesap silmede anonimleştirilir.
- Doğrulama: izole PostgreSQL (Testcontainers) ile `mvn -o -pl services/community-service clean verify` PASS — 576 test, kapsam %98,5 (değişen satırlar %99,4), PMD yalnız dondurulmuş 6 ihlal. Sonar, pre-push `backend` modu ve DEV dağıtımı NOT VERIFIED (DEV community konteyneri eski derleme; V184/V185 DEV'e uygulanmadı).

## 18 Aralık 2026 — Notification ve Admin entegrasyonu (Nisa)

- `OutboxDispatcher`: `PostDownvoted` artık notification-service'e yönlenir (önceden yönlendirilemiyor, doğrudan FAILED olurdu). `CommentCreated` yüküne `parentAuthorId` eklendi (ek alan).
- **Relay varsayılan açık** (`ltz.outbox.relay.enabled=true`); gizli anahtar boşsa olay denenmez. `PostgreSqlIntegrationTest` relay'i kapatır: testlerde arka plan teslimi outbox sayımlarını bozmasın.
- **Test kararlılığı:** `GameIdentityParticipantTest.recoveryAppliesGamesAbortAndCommitDecisions` tam süitte aralıklı düşüyordu (beklenen 2, gelen 1). Neden: `findOpenOlderThan` DB saatiyle yazılan `updated_at`'i JVM saatiyle karşılaştırır; konteyner saati ileride olunca satır "yeni" görünür. Test satırları 1 dk geriye çekerek saat kaymasından bağımsız yapıldı; üretim kodu değişmedi.
- Doğrulama: `clean verify` PASS — 576 test, kapsam %98,5 (değişen satırlar %99,5), PMD yalnız dondurulmuş 6 ihlal, Checkstyle 0. DEV'e derlendi; V184/V185 uygulandı (önce yedek alındı). DEV uçtan uca 24/24 kontrol PASS (oy, yorum, yanıt, rapor → Notification/Admin; outbox'ta bekleyen/başarısız kayıt yok). Sonar ve pre-push NOT VERIFIED (kullanıcı çalıştıracak).

## 18 Aralık 2026 — Forum konusu başlığı, konu listesi ve oyun başına tek forum (Nisa)

- **V186:** Forum konusu (`forumId`) artık zorunlu başlıkla açılır (`ForumTopicRuleException` → 422). `ck_posts_title` forum konularına da başlık izni verir; başlıksız eski konular geçerli kalır ve düzenlemeyle başlık alabilir. Sıradan gönderi hâlâ başlık taşıyamaz.
- `PostViewResponse` sonuna `lastActivityAt` eklendi (yalnız forum konusunda; en yeni görünür yanıt ya da açılış). Sayfa başına tek gruplu sorgu (`CommentRepository.findLastVisibleCommentTimes`) ve V186 kısmi indeksiyle hesaplanır.
- **V187:** `forums.game_id` için kısmi UNIQUE indeks; servis aynı oyuna ikinci forumu game-service çağrısından önce `ForumGameTakenException` (409) ile reddeder. Yarış durumunda indeks ihlali yine 409'a çevrilir. GAME-26 kimlik operasyonları referanslı oyunu reddettiğinden `forums.game_id` yeniden yazılmaz; indeks bu akışla çakışmaz.
- **Forum için oyun zorunlu:** `CreateForumRequest.gameId` `@NotNull` (400) ve `ForumService` ek savunması (`ForumGameRequiredException` → 400). Migration yok; oyunsuz eski forumlar okunur, listelenir, düzenlenir ve konuları çalışır. Testlerde oyunsuz forum gereken senaryolar artık eski kayıt olarak doğrudan veritabanına yazılıyor.
- `CreateForumRequest.slug` artık isteğe bağlı: verilmezse `ForumSlugs` başlıktan Türkçe harfleri sadeleştirerek slug üretir, çakışmada 6 karakterlik `SecureRandom` ek dener (en çok 5 deneme). Mevcut slug'lar ve forum adresleri (kimlikle kurulur) değişmedi.
- Doğrulama: izole PostgreSQL (Testcontainers) ile `mvn -o -pl services/community-service clean verify` PASS — 586 test, kapsam %98,4 (değişen satırlar %99,2), PMD yalnız dondurulmuş 6 ihlal, Checkstyle 0. Sonar ve pre-push NOT VERIFIED (kullanıcı çalıştıracak).

## 18 Aralık 2026 — Forum takibi ve birleşik akış (Nisa)

- **V188 `forum_follows`:** takip Community'ye aittir, arkadaşlıktan bağımsızdır (social-service'e dokunulmadı). Bileşik PK mükerrer takibi engeller; ekleme `insert ... on conflict do nothing` ile idempotenttir. Uçlar: `PUT/DELETE /forums/{id}/follow` (oturum gerekir). Gizlenen forumun takip satırları korunur, forum listelerden ve akıştan çıkar; hesap silmede (`AccountDataEraser`) kullanıcının takipleri silinir.
- **Akış kapsamı:** `GET /posts?scope=FOLLOWING` sunucuda `EXISTS forum_follows` ile süzülür; sıralama ve keyset sayfalama aynıdır, mevcut görünürlük/gizli forum/engelleme koşulları AND ile kalır. Misafire 401.
- **Forum listesi:** `q` (başlık), `gameIds` (oyun adıyla arama için istemcinin Game kataloğundan çözdüğü kimlikler, en çok 20; Community Game'i çağırmaz) ve `followed=true|false`. `ForumResponse` sonuna `followerCount`, `followedByMe` eklendi; `ForumViewAssembler` sayfa başına iki toplu sorgu yapar (forum başına sorgu yok). Takipçi sayısı ayrı kolon değildir (Forum'un `@Version` kilidiyle çakışmasın diye her okumada sayılır).
- `PostViewResponse` sonuna `forum` özeti (id, slug, title, gameId) eklendi; `PostViewAssembler` sayfadaki forumları tek `findAllById` ile okur. Yalnız oyuna bağlı gönderide `forum` null'dır.
- Yönetim forum yanıtları da `ForumViewAssembler` üzerinden takipçi sayısını taşır (geriye dönük uyumlu ek alan).
- Doğrulama: izole PostgreSQL (Testcontainers) ile `mvn -o -pl services/community-service clean verify` PASS — 607 test, kapsam %98,4 (değişen satırlar %99,3), PMD yalnız dondurulmuş 6 ihlal, Checkstyle 0. Sonar ve pre-push NOT VERIFIED (kullanıcı çalıştıracak).
- Frontend: `npm run lint` 0, `npx vitest run` 276 dosya / 2627 test geçti (1 atlanan), `npm run build` PASS.
- DEV (2026-12-18): `community_db` yedeği `community_db_before_v188_2026-12-18.dump`; yalnız community konteyneri yeniden derlendi (`--no-deps`), V188 uygulandı. Uçtan uca doğrulanan adımlar: admin panelinden forum oluşturma (201), panelde forum ve oyun adıyla arama (300 ms debounce, tek istek), takip/bırakma (sayaç ve bölüm geçişi yeniden istek atmadan), `Tümü` karışık akış ve forum çipi, `Takip ettiklerim` süzgeci, bırakınca akıştan çıkma, detay ekranı (forum adı + konu başlığı), oy, yorum, iç içe yanıt, bildirim ve `?comment=` bağlantısı, akışa dönüşte filtre ve kaydırma konumunun korunması, eski forum URL'leri, 375/1440 px ve açık/koyu tema.
- **Bilinen sınırlama — oyun adıyla arama:** panel oyun adını Game Service'in `/games/search` sonucundaki ilk 8 oyunla eşler. Game araması adın başından eşleştiği için (ör. "Prologue" araması "R & P: Prologue" oyununu döndürmüyor) yalnız ortadaki bir kelimeyle yazılan oyun adı forum bulmayabilir; forum başlığında geçen kelimeyle arama her zaman çalışır. Game Service davranışı değiştirilmedi.
- DEV test verisi (silinmedi): `NTF-TEST Portal 2 Forumu` (Portal 2), konu `NTF-TEST Portal 2 takip konusu`, iki yorum ve bir yanıt; `ctest_player_c62e` forumu takip ediyor.

## 18–19 Aralık 2026 — Son revizyonlar: çoklu sıralama ve repost sayacı (Nisa)

- **Sıralama:** `GET /posts` ve `GET /users/{id}/posts`, `sort` için öncelik sırasıyla en çok 4 ölçüt alır (`NEWEST`, `OLDEST`, `MOST_LIKED`, `MOST_REPOSTED`, geriye dönük `POPULAR`). `FeedOrder` kuralları: `NEWEST`+`OLDEST`, tekrar ve 4'ten fazla ölçüt 400 döner; zaman yönü yoksa sona `NEWEST` eklenir, son eşitlikte `id` kullanılır. Sıralama ve keyset sayfalama veritabanı sorgusundadır (`PostSpecifications.after/sort`); `scope`, forum, görünürlük ve engelleme koşulları değişmedi. İmleç v3 biçimindedir (`v3|imza|skor|beğeni|repost|createdAt|id`); eski tek ölçütlü v2 imleci aynı ölçütle kabul edilir.
- **V189 `posts.repost_count`:** yalnız görünür repostları sayar. Ekleme, durum değişimi (gizle/geri aç/sil) ve fiziksel silme (hesap silme) aynı işlemde veritabanı tetikleyicisiyle güncellenir; entity'de salt okunurdur. Yanıtta alan olarak dönmez, yalnız sıralamada kullanılır.
- **Yeni konu ekranı:** büyük "Yeni konu" başlığı (yalnız ekran okuyucu için `sr-only` kaldı) ve açıklama kaldırıldı. Yerine ok simgeli "Akışa dön" bağlantısı (`BackToFeedLink`) geldi; akışın son kapsamı ve süzgeci korunur. Forum konu listesi de aynı bileşeni kullanır.
- **Doğrulama:** `mvn -o -pl services/community-service clean verify` PASS: 624 test, kapsam %98,5 (değişen satırlar %99,4), PMD'de yalnız dondurulmuş 6 ihlal, Checkstyle 0.
  - Frontend: lint 0, typecheck 0, `npx vitest run` 276 dosya / 2631 test (1 atlanan), `npm run build` PASS.
  - Sonar ve pre-push NOT VERIFIED (kullanıcı çalıştıracak).
- **DEV (2026-12-19):** yedek `community_db_before_v189_2026-12-19.dump` alındı. Yalnız community ve notification konteynerleri `--no-deps` ile yeniden derlendi; V189 uygulandı. Doğrulananlar:
  - Dört ölçüt ve birleşimleri Tümü, Takip ettiklerim, forum ve oyuncu gönderileri ekranlarında sunucu sorgusuna gidiyor; ekran sırası API sırasıyla aynı.
  - `NEWEST,OLDEST` ve tekrarlanan ölçüt 400 dönüyor.
  - Menüde En eski seçmek En yeni'nin yerini alıyor.
  - "Akışa dön" çalışıyor; yönetim forum ve rapor uçları 200 dönüyor.
- **Bilinen durum:** forum sayfasının süzgeçleri (sıralama dahil) önceden olduğu gibi adrese yazılmaz. Yalnız akış adresi (`?sort=liked,oldest`) paylaşılabilir.
- **DEV test verisi (silinmedi):** `NTF-TEST Portal 2 takip konusu` altında `V155-TEST` önekli kayıtlar:
  - 1 oyuncu yorumu
  - `ctest_admin_b5de` hesabından 3 yorum ve 2 yanıt
  - Admin yukarı oyu
  - `fdsfdfsdf` gönderisine admin aşağı oyu
  - Konunun `V155-TEST repost` reposu
- **2026-12-19 — Aşağı oy bildirimi yok:** aşağı oy artık bildirim üretmez; karar notification-service tarafında uygulanır (`PostDownvoted` bildirimsiz tüketilir). Community kodu ve `PostDownvoted` olay sözleşmesi değişmedi; aşağı oy düğmesi, sayaç, oy değiştirme ve geri alma aynen çalışır.

## 19 Aralık 2026 — main birleşmesi: moderasyon Admin altyapısına taşındı (Nisa)

- Rapor kuyruğu (`GET /admin/reports`) ve doğrudan moderasyon ucu (`POST /admin/targets/{type}/{id}/actions`) kaldırıldı; api.md kayıtları `DEPRECATED`. Gönderi ve yorum kararları (HIDE, RESTORE, DISMISS) Admin Service'te verilir ve mevcut `InboundEventService` → `ModerationService` yoluyla uygulanır (testleri `InboundEventServiceIntegrationTest`'te). `REMOVE` kararı Admin'de yoktur; Community enum değeri olay uyumluluğu için kalır.
- Kalan yönetim uçları: salt okunur hedef görünümü (`GET /admin/targets/{type}/{id}`, Admin ekranının yorum önizlemesi) ve forum yönetimi (`/admin/forums`). V185 `community_moderation_actions` artık yalnız forum denetim kaydıdır.
- main'den gelenler korundu: Easter Egg kaynak doğrulaması (`PostService.validateSource`), spoiler alanı, relay olay türü filtresi, oyun içeriği kota kontrolü.
- Sonar (19 Aralık taraması) düzeltmeleri: `ForumSlugs` regex yerine tire kırpma, `PostSpecifications.matching` karmaşıklığı (yazar/içerik süzgeçleri ayrı yöntem), `ModerationAuditEntry.of` (`record` kısıtlı tanımlayıcı), `ForumSpecifications` kutulu boolean, `InteractionEvents` sabit, `AccountDataEraser` Javadoc, testlerde S5778/S5838/S8924/S1612. Kural gevşetilmedi, hariç tutma eklenmedi.

## 20 Aralık 2026 — Kod temizliği ve dokümantasyon revizyonu (Nisa)

- Davranış değişmedi: API sözleşmesi, hata metinleri, iş ve güvenlik kuralları, migration'lar aynı. 197 main Java dosyası incelendi; eksik sınıf/metot JavaDoc'ları Türkçe tamamlandı, eskimiş yorumlar düzeltildi (relay açıklığı `application.properties`'ten gelir, aşağı oy olayı bildirimsiz tüketilir, REMOVE yalnız olay uyumluluğu için, V185 yalnız forum denetimi). Testlere dokunulmadı.
- Coverage kapısı notu: yalnız interface'te ya da yalnız sabit satırında yapılan semantik değişiklik (ör. kullanılmayan `PostLikeRepository.findVote` silmek, sabiti `public` yapmak) aynı modülde test değişikliği ister veya çalıştırılabilir satır olmadığı için reddedilir. Bu revizyonda bu tür değişiklikler geri alındı; `findVote` kullanılmıyor, ileride testli bir değişiklikle kaldırılabilir.
- Windows notu: çalışma kopyası CRLF iken SQL text block içeren değişmiş dosyalar `coverage.mjs` tarafından yerelde semantik değişmiş sayılır (depo LF). CI'daki koşulu taklit etmek için yerel koşuda bu dosyalar geçici olarak LF'e çevrildi.
- Doğrulama: `node pre-push/ci/backend.mjs --modules services/community-service` PASS — 627 test, kapsam %98,3 (değişen satırlar %98,8, 678/686), Checkstyle/PMD yeni ihlal 0 (dondurulmuş 6), Trivy HIGH/CRITICAL 0.
