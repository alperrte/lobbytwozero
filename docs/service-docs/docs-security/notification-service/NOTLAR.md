# notification-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **2026-12-17 — Event entegrasyonu main mimarisine taşındı (Nisa):** Event dalındaki ayrı bildirim altyapısı (çevirici, tercih tablosu, kendi repository/güvenlik sınıfları) main birleşmesinde kaldırıldı. Event olayları main'in ortak yapısında `EventNotificationHandler` ile işlenir (`MessageSentEventHandler`/`FriendEventHandler` deseni, aynı `NotificationRepository`, aynı inbox ve advisory lock); şema V151–V152 (main) + V153 (etkinlik türleri). Ayrıntı: `docs/api.md` NOTIFICATION.
- **Güvenlik:** kullanıcı uçları yalnız `at+jwt` (`aud=ltz-api`), iç uçlar yalnız `svc+jwt` (`aud=notification-service`) kabul eder; seçim yola göre yapılır. Olay alımında `sub == "svc:" + producer` zorunludur ve her olay türünün tek sahibi vardır. Kullanıcı kimliği yalnız token `sub`'ından alınır; başkasının bildirimi 404 döner.
- **Desteklenmeyen olaylar:** işleyicisi olmayan tür/sürüm `422 UNSUPPORTED_EVENT` alır ve inbox'a yazılmaz (main'in davranışı da budur). Önceki davranışta Community relay'i açılırsa `CommentCreated`, `PostLiked`, `PostReposted` (docs-community/notification-service/talep/req-01.md) Community tarafında `SENT` sayılıp sessizce kaybolurdu. Şimdi üretici relay'i olayı yeniden dener ve sonunda `FAILED` olarak saklar; çevirici eklenince aynı `eventId` yeniden gönderilip işlenebilir. Üretici koduna dokunulmadı. Çevirici yazılmadan Community relay'i açılırsa uyarı logları ve `FAILED` kayıtları birikir.
- **Engelleme (SECURITY.md §15):** Event bildirimlerinde "engellenen kullanıcıdan bildirim" durumu doğmaz (aktör alıcı değildir, metin aktörü göstermez). Kullanıcıdan kullanıcıya bildirim üreten ilk çevirici Social engel kontrolünü eklemelidir.
- **Testler:** Event testleri (`EventNotificationTest`, `EventNotificationHandlerTest`) main'in `IntegrationTestSupport` altyapısını (Testcontainers `postgres:17-alpine`) kullanır; `notification_db`'ye yazılmaz. 2026-12-17 birleşme sonrası `clean verify` PASS (29 test).
- **2026-12-18 — Community bildirimleri (Nisa, ekip kararıyla):** `CommunityNotificationHandler` `community-service`'in `PostLiked`, `PostDownvoted`, `CommentCreated`, `PostReposted` olaylarını işler (V154: `POST_UPVOTED`, `POST_DOWNVOTED`, `POST_COMMENTED`, hedef `POST`). `PostReposted` bildirimsiz işlenir. Yukarıdaki "Desteklenmeyen olaylar" maddesindeki Community riski kapandı. `InternalEventController` PMD karmaşıklığı için üretici `switch`'ine bölündü; messaging/social/event davranışı aynı (mevcut testler değişmeden geçti).
- **Aşağı oy gizliliği:** `POST_DOWNVOTED` için kullanıcı API'si `actorId` döndürmez; DB'de yalnız tekilleştirme (aynı kişinin tekrarı sayılmaz) ve hesap silme için tutulur. Oy bildirimlerinde güncelleme `where actor_id <> excluded.actor_id` koşuluyla yapılır.
- **Engelleme:** Community bildirimleri aktör kimliğini gösterir (aşağı oy hariç). Community engelli kullanıcı arasında etkileşime izin vermez (404), bu yüzden engelli kullanıcıdan yeni olay doğmaz; engelleme sonrası eski okunmamış bildirim bastırılmaz (Social olayı Notification'a gelmiyor). Bilinen açık.
- **2026-12-18 doğrulama:** `clean verify` PASS — 44 test (`CommunityNotificationTest` 15), Checkstyle/PMD 0, değişen satır kapsamı %98,2. DEV'e V154 uygulandı ve uçtan uca doğrulandı (oy/yorum/yanıt + etkinlik iptal regresyonu).
- **Saklama:** main'in `NotificationCleanupJob` kuralı geçerlidir (30 gün); Event dalındaki 90 günlük ayrı saklama işi kaldırıldı.
- **Davranış farkı:** main'in "hedef başına tek okunmamış satır" kuralı gereği aynı etkinliğe ait okunmamış güncellemeler tek satırda birleşir (`count` artar, son etkinlik bilgisi gösterilir). Tercih (`IN_APP/EMAIL`) uçları main'de olmadığından kaldırıldı.
- **2026-12-18: V155 ile yorum bildirimleri ayrıldı (Nisa, kullanıcı yetkisiyle):**
  - `ux_notifications_unread_target` kısmi indeksi `type <> 'POST_COMMENTED'` ile daraltıldı. Her yorum ve yanıt kendi `commentId`'siyle ayrı satırdır (`on conflict (user_id, source_event_id) do nothing`).
  - Oy, mesaj, arkadaşlık ve etkinlik birleştirmesi değişmedi; tüm upsert'ler aynı `MERGE_UNREAD` çıkarım koşulunu kullanır.
  - Eski birleşik yorum satırları olduğu gibi kalır; frontend bunlar için eski çoğul metni göstermeye devam eder.
  - `clean verify` PASS: 47 test, Checkstyle 0, değişen satır kapsamı %98,2.
- **2026-12-19 DEV:** yedek `notification_db_before_v155_2026-12-19.dump` alındı, V155 uygulandı.
  - Aynı gönderiye 3 yorum 3 ayrı bildirim, 2 yanıt 2 ayrı bildirim üretti. Her bildirim kendi `?comment=` bağlantısını açtı ve yalnız o yorumu vurguladı.
  - Metinler doğrulandı: "{ad} gönderini beğendi.", "Bir kullanıcı gönderini beğenmedi." (aktör gizli), "{ad} gönderine yorum yaptı.", "{ad} yorumuna yanıt verdi.".
  - Aynı olayın yeniden işlenmesi DEV'de denenmedi (inbox'a dokunulmadı); bu durum entegrasyon testiyle doğrulandı.
- **2026-12-19: aşağı oy bildirimi kaldırıldı (Nisa, kullanıcı kararı):** `PostDownvoted` doğrulanır, inbox'a yazılır ve bildirim üretmeden tüketilir (`PostReposted` gibi). Migration yok; `POST_DOWNVOTED` türü ve CHECK değeri eski kayıtlar ve API uyumluluğu için korunur, eski kayıtların aktörü gizli kalır. Community olayı yayınlamaya devam eder (sözleşme değişmedi). Yorum, yanıt ve yukarı oy bildirimleri ile diğer servislerin bildirimleri değişmedi.

## 19 Aralık 2026 — main birleşmesi ve Sonar (Nisa)

- main'deki `NotificationRepository` düzenlemesi (`Draft`, sabit SQL) esas alındı; Community eklemeleri (`CommunityDetails`, `MERGE_UNREAD`, ayrı yorum bildirimi) üzerine yeniden uygulandı.
- Tüm ekleme cümleleri derleme zamanı sabitlerinden (`ADD_MESSAGE`, `ADD_FRIEND`, `ADD_EVENT`, `ADD_VOTE`, `ADD_COMMENT`) gelir; çalışma anında SQL birleştirilmez (S2077). `addEvent`/`addCommunity` alıcı, aktör, kaynak olay ve zamanı `Origin` kaydıyla alır (S107); bağlama adları sabittir (S1192). Üretilen SQL ve davranış değişmedi; aşağı oy bildirimi kapalı kalır.

## 20 Aralık 2026 — Donanım içerik kaldırma bildirimleri (Alper)

- hardware-service outbox aktarıcısı `ContentRemoved` olayını `/internal/events` ucuna teslim eder; `HARDWARE_REVIEW_REMOVED` ve `DEAL_POST_REMOVED` bildirimleri yazılır (V157; Nisa'nın V156 haber türlerinin üst kümesi, `NEWS_UPVOTED`, `NEWS_COMMENTED` ve `NEWS` korunur).
- `AUTH_HARDWARE_SERVICE_CLIENT_SECRET` gerekir (moderasyon akışının karar tarafı ayrıca `AUTH_ADMIN_SERVICE_CLIENT_SECRET` ister). auth-service `application.properties` dosyasına 3 hedef satırı eklendi (Kerem bilgilendirildi).
- DEV'de bu migrationlar eski numaralarla uygulanmıştı; `origin/main` birleştirmesinde yeniden numaralandırıldı. DEV geçmişi `flyway repair` ya da DB sıfırlama olmadan, yedek alınarak ve yalnız beklenen geçmişte çalışan tek transaction'lık betikle hizalandı (ayrıntı: `docs/decisions/migrations.md`, "Donanım moderasyon teslimi"). `origin/main` birleştirmesinden sonra notification modülünün tamamı (`NewsNotificationTest` ve `HardwareNotificationTest` dahil) geçici PostgreSQL ile 63/63 PASS. Canlı Playwright E2E (5 senaryo) 2026-12-20'de PASS.

## 19 Aralık 2026 — Haber bildirimleri (Nisa, kullanıcının açık izniyle)

- `NewsNotificationHandler` content-service'in `NewsUpvoted` ve `NewsCommented` (v1) olaylarını işler. V156: tür `NEWS_UPVOTED`, `NEWS_COMMENTED`; hedef `NEWS`; `NEWS_COMMENTED` okunmamış birleştirme indeksinin dışında (her yorum ayrı satır, V155 ile aynı). Yukarı oy haber başına birleşir. Aşağı oy olayı yoktur.
- Liste yanıtına yalnız haber türlerinde `news {contentId, commentId, reply}` eklendi; diğer türlerin gövdesi değişmedi. `InternalEventController` üretici `switch`'ine `content-service` dalı eklendi; mesaj, arkadaşlık, etkinlik ve topluluk akışı aynı (mevcut testler değişmeden geçti).
- Güvenlik: `sub == "svc:content-service"` zorunlu; yük inbox kaydından önce doğrulanır (`aggregateId` uyuşmazlığı ya da bozuk alan 400, yan etki yok); işlemi yapan alıcılardan çıkarılır; silinmiş hesabın olayı bildirim üretmez. Metin saklanmaz.
- Doğrulama: `NewsNotificationTest` (10) dahil modül `verify` PASS (2026-12-19). 2026-12-20: V156 DEV `notification_db`'ye uygulandı; gerçek content olaylarıyla haber bildirimleri, okundu ve sayaç DEV'de doğrulandı (yeni kod değişikliği yok).
