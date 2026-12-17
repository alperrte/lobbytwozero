# notification-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **2026-12-15 — ilk uygulama (Event entegrasyonu, Nisa):** ortak alım (`POST /internal/events`), kullanıcı uçları ve hesap silme eklendi; şema V151. Şu an yalnız `event-service` olayları çevrilir. Ayrıntı: `docs/api.md` NOTIFICATION.
- **Güvenlik:** kullanıcı uçları yalnız `at+jwt` (`aud=ltz-api`), iç uçlar yalnız `svc+jwt` (`aud=notification-service`) kabul eder; seçim yola göre yapılır. Olay alımında `sub == "svc:" + producer` zorunludur ve her olay türünün tek sahibi vardır. Kullanıcı kimliği yalnız token `sub`'ından alınır; başkasının bildirimi 404 döner.
- **Desteklenmeyen olaylar (2026-12-15 düzeltmesi):** çevirici olmayan tür/sürüm artık `200 IGNORED` değil `422 UNSUPPORTED_EVENT` alır ve inbox'a yazılmaz. Önceki davranışta Community relay'i açılırsa `CommentCreated`, `PostLiked`, `PostReposted` (docs-community/notification-service/talep/req-01.md) Community tarafında `SENT` sayılıp sessizce kaybolurdu. Şimdi üretici relay'i olayı yeniden dener ve sonunda `FAILED` olarak saklar; çevirici eklenince aynı `eventId` yeniden gönderilip işlenebilir. Üretici koduna dokunulmadı. Çevirici yazılmadan Community relay'i açılırsa uyarı logları ve `FAILED` kayıtları birikir.
- **Engelleme (SECURITY.md §15):** Event bildirimlerinde "engellenen kullanıcıdan bildirim" durumu doğmaz (aktör alıcı değildir, metin aktörü göstermez). Kullanıcıdan kullanıcıya bildirim üreten ilk çevirici Social engel kontrolünü eklemelidir.
- **Testler:** `PostgreSqlIntegrationTest` ortamda `POSTGRES_PASSWORD` varsa aynı sunucuda geçici `ltz_notification_test_*` veritabanı açar, yoksa Testcontainers (`postgres:17-alpine`) kullanır; `notification_db`'ye yazılmaz.
- **Saklama:** inbox 30 gün, bildirim 90 gün (`ltz.notification.retention.*`, saatlik, parti başına 5000 satır).
