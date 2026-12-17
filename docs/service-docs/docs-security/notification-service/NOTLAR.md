# notification-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **2026-12-17 — Event entegrasyonu main mimarisine taşındı (Nisa):** Event dalındaki ayrı bildirim altyapısı (çevirici, tercih tablosu, kendi repository/güvenlik sınıfları) main birleşmesinde kaldırıldı. Event olayları main'in ortak yapısında `EventNotificationHandler` ile işlenir (`MessageSentEventHandler`/`FriendEventHandler` deseni, aynı `NotificationRepository`, aynı inbox ve advisory lock); şema V151–V152 (main) + V153 (etkinlik türleri). Ayrıntı: `docs/api.md` NOTIFICATION.
- **Güvenlik:** kullanıcı uçları yalnız `at+jwt` (`aud=ltz-api`), iç uçlar yalnız `svc+jwt` (`aud=notification-service`) kabul eder; seçim yola göre yapılır. Olay alımında `sub == "svc:" + producer` zorunludur ve her olay türünün tek sahibi vardır. Kullanıcı kimliği yalnız token `sub`'ından alınır; başkasının bildirimi 404 döner.
- **Desteklenmeyen olaylar:** işleyicisi olmayan tür/sürüm `422 UNSUPPORTED_EVENT` alır ve inbox'a yazılmaz (main'in davranışı da budur). Önceki davranışta Community relay'i açılırsa `CommentCreated`, `PostLiked`, `PostReposted` (docs-community/notification-service/talep/req-01.md) Community tarafında `SENT` sayılıp sessizce kaybolurdu. Şimdi üretici relay'i olayı yeniden dener ve sonunda `FAILED` olarak saklar; çevirici eklenince aynı `eventId` yeniden gönderilip işlenebilir. Üretici koduna dokunulmadı. Çevirici yazılmadan Community relay'i açılırsa uyarı logları ve `FAILED` kayıtları birikir.
- **Engelleme (SECURITY.md §15):** Event bildirimlerinde "engellenen kullanıcıdan bildirim" durumu doğmaz (aktör alıcı değildir, metin aktörü göstermez). Kullanıcıdan kullanıcıya bildirim üreten ilk çevirici Social engel kontrolünü eklemelidir.
- **Testler:** Event testleri (`EventNotificationTest`, `EventNotificationHandlerTest`) main'in `IntegrationTestSupport` altyapısını (Testcontainers `postgres:17-alpine`) kullanır; `notification_db`'ye yazılmaz. 2026-12-17 birleşme sonrası `clean verify` PASS (29 test).
- **Saklama:** main'in `NotificationCleanupJob` kuralı geçerlidir (30 gün); Event dalındaki 90 günlük ayrı saklama işi kaldırıldı.
- **Davranış farkı:** main'in "hedef başına tek okunmamış satır" kuralı gereği aynı etkinliğe ait okunmamış güncellemeler tek satırda birleşir (`count` artar, son etkinlik bilgisi gösterilir). Tercih (`IN_APP/EMAIL`) uçları main'de olmadığından kaldırıldı.
