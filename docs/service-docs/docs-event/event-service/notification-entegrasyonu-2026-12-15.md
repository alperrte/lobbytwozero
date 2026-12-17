# Event Service — Notification entegrasyonu (NOT-EVT-01/02/03)

> Tarih: 2026-12-15 · Sorumlu: Nisa · Durum: **TAMAM — DEV'de Event → Notification → Frontend doğrulandı** (Auth izni [req-02](../auth-service/talep/req-02.md) Kerem onayıyla tanımlandı)
> Sözleşmeler: `docs/api.md` → EVENT "Giden olaylar: katılımcı bildirimleri" ve NOTIFICATION bölümü.

## 1. Kapsam

| Kimlik | Bildirim | Tetikleyen |
| --- | --- | --- |
| NOT-EVT-01 | "Etkinliğin yaklaşıyor" | Başlangıcına ≤ 3 saat kalan etkinliğin `ACTIVE` katılımcısı |
| NOT-EVT-02 | "Etkinlik iptal edildi" | Organizatörün iptali (EVT-15) |
| NOT-EVT-03 | "Etkinlik güncellendi" | Gerçek alan değişikliği olan güncelleme (EVT-14) |

Kapsam dışı (yapılmadı): EVT-10/11 ceza ve bildirimi; yeni etkinlik duyurusu, katılım başarısı, kendi iptali ve oylama sonucu bildirimleri; e-posta, SMS ve tarayıcı push.

## 2. Akış

```text
Event transaction (iptal / güncelleme / hatırlatma turu)
  └─ outbox_events (PENDING, aynı transaction)
       └─ OutboxRelay (5 sn) → AuthServiceTokenClient (aud=notification-service, scope=events:ingest)
            └─ POST notification-service /internal/events  (svc+jwt, sub=svc:event-service)
                 └─ inbox_events (tekrar teslim = DUPLICATE) → notifications (kullanıcı başına satır)
                      └─ Frontend navbar menüsü: GET /api/v1/notification/notifications, /unread-count
```

- **Kayıp yok:** Notification veya token yoksa olay `PENDING` kalır. Token alınamazsa deneme sayısı tüketilmez, relay 60 sn bekler. Geçici hatada üstel geri çekilme (10 sn → en çok 1 sa, 30 deneme), `400` kalıcı red → `FAILED`.
- **Tekrar yok:** Notification `inbox_events` ile olay kimliğine, `uq_notifications_user_source` ile (kullanıcı, olay) çiftine göre tekilleştirir. Hatırlatma `event_reminders` PK'si `(event_id, user_id, starts_at)` ile yeniden başlatmada da bir kez üretilir.
- **Süresi geçmiş hatırlatma gönderilmez:** teslim anında etkinlik iptal edilmiş, başlamış, başlangıcı değişmiş ya da alıcı artık katılımcı değilse olay `DISCARDED` olur.
- **Hesap silme:** hatırlatma kayıtları silinir, kimlik outbox yüklerinden çıkarılır; alıcısı kalmayan bekleyen olay `DISCARDED` olur. Notification tarafı `DELETE /internal/v1/accounts/{accountId}` ile bildirimleri siler ve hesabı `erased_accounts`'a yazar (gecikmiş olay veri üretmez).

## 3. Migration

- Event **V120** `create_outbox_and_event_reminders` (Event aralığı V111–V120 bununla **doldu**; yeni Event migration'ı ekip kararı ister).
- Notification **V153** `add_event_notification_types` (yalnız `notifications` tür/hedef CHECK kısıtlarını genişletir). Tablolar main'in V151'inden (Umut) gelir.
- **2026-12-17 main birleşmesi:** Event dalındaki ayrı Notification altyapısı (kendi V151'i, `notification_preferences`, çevirici sınıfları) kaldırıldı; Event olayları main'in ortak yapısında `EventNotificationHandler` ile işlenir. Aynı etkinliğe ait okunmamış güncellemeler tek satırda birleşir; saklama 30 gün. Alım yanıtı `200 {eventId,outcome}` yerine `204`; Event istemcisi gövdeyi okumadığı için değişiklik gerekmez. DEV `notification_db` eski V151'i uyguladığı için yeniden derlemeden önce onaylı bir düzeltme gerekir (bkz. `docs/decisions/migrations.md`).
- Bu belgenin §4'teki DEV doğrulaması birleşme öncesi altyapıyla yapıldı. **2026-12-17 birleşme sonrası DEV yeniden doğrulandı:** DEV `notification_db` yalnız test verisi içerdiği doğrulanıp yedeklendikten sonra (kullanıcı onayıyla) tabloları silindi, V151–V153 temiz uygulandı; Event ve Notification `--no-deps` ile yeniden derlendi (Auth derlenmedi: main'in V70'i `auth_db`'ye uygulanırdı, mevcut izin yeterli). Yeni izole etkinlikler (`NTF-TEST Birleşme Hatırlatma/İptal/Güncelleme`) ile üç bildirim, menü (kompakt başlık, kırmızı çarpı, okundu, etkinlik detayına yönlendirme, TR/EN) ve outbox/inbox eşleşmesi doğrulandı; eski 15 `SENT` olay yeniden gönderilmedi.

## 4. DEV canlı doğrulama (2026-12-15)

Yalnız `event-service` ve `notification-service` konteynerleri `--no-deps` ile yeniden derlendi. Başka servis yeniden başlatılmadı, volume silinmedi. İzole kayıtlar kullanıldı: `ntforg_1459948f` (organizatör), `ntfpar_1459948f` (katılımcı), `NTF-TEST Hatırlatma (güncel)` (`01a27a0f-a68e-…`, 2 saat sonra başlıyor) ve `NTF-TEST İptal` (`01a27a0f-a8a2-…`, iptal edildi).

| Kontrol | Sonuç |
| --- | --- |
| Flyway | Event `120` ve Notification `151` başarılı |
| Değişiklik olmayan `PUT` | Outbox kaydı yok |
| Başlık değişikliği | Tek `EventUpdated`, `changedFields=["title"]`, 1 alıcı (organizatör hariç) |
| İki kez iptal | Tek `EventCancelled`, 1 alıcı |
| 3 saatten az kala katılım | Sonraki turda tek `event_reminders` satırı ve tek `EventReminderDue` |
| Relay (izin yokken) | Auth `Service client audience not allowed clientId=event-service audience=notification-service`; olaylar `PENDING`, `attempts=0` |
| Notification iç ucu | Kimliksiz ve geçersiz token'la `401`, Gateway üzerinden de `401` |

### 4.1 Auth izni sonrası (aynı gün)

Kerem'in onayıyla izin tanımlandı (req-02). Yalnız `auth-service` ve `notification-service` konteynerleri `--no-deps` ile yeniden derlendi.

| Kontrol | Sonuç |
| --- | --- |
| Bekleyen 3 olay | Relay'in ilk denemesinde `SENT`, `attempts=0`; Notification `inbox_events`'e 3 kayıt (`producer=event-service`) |
| NOT-EVT-03 | Tek alan değişikliği ve 4 alan birden değişikliği her biri tek `EVENT_UPDATED`; takvim değişince `scheduleChanged=true` ve yeni başlangıç gösterildi |
| NOT-EVT-02 | `NTF-TEST İptal` ve `NTF-TEST Hemen İptal` için birer `EVENT_CANCELLED`; iki kez iptal tek bildirim |
| NOT-EVT-01 | 3 saatten az kala katılım tek `EVENT_REMINDER` (gerçek kalan süreyle); başlangıç değişince yeni saate göre bir hatırlatma daha |
| Hatırlatma üretilmeyenler | Katılıp ayrılan kullanıcı (`NTF-TEST Ayrılan Katılımcı`) ve hemen iptal edilen etkinlik |
| Mükerrer | Yok (`inbox_events` ve `uq_notifications_user_source`) |
| Organizatör | Hiç bildirim almadı (işlemi yapan hariç tutuldu) |
| Frontend | Sayaç 6; 3 tür doğru başlık/metin/etkinlik adıyla; tıklayınca doğru `/tr/etkinlikler/{id}`; tek okundu (`204`, sayaç 5); tümünü okundu (sayaç 0); yenilemeden sonra 6 bildirim okunmuş olarak duruyor |
| Başka kullanıcı | Organizatör listesi boş; katılımcının bildirimini okundu işaretleme `404`; kimliksiz `401`; iç uç Gateway'den erişilemiyor |

Canlıda kurulamayan: başlamış etkinliğin hatırlatması (geçmiş başlangıçlı etkinlik API ile oluşturulamaz). Bu kural `EventNotificationFlowTest` ve `NotificationIntegrationTest` ile doğrulanır.

## 5. Kalan iş

- DEV test kayıtları duruyor: `ntforg_1459948f`, `ntfpar_1459948f` ve `NTF-TEST` etkinlikleri. Temizlik kullanıcı onayıyla yapılacak.

## 6. Diğer servislere etkisi

- Auth: yalnız tek yapılandırma satırı (`event-service → notification-service: events:ingest`), §3.5 satır 17 ve testler. Diğer izinler değişmedi.
- Community: Notification desteklemediği olay türlerine (ör. `CommentCreated`) `422 UNSUPPORTED_EVENT` döner ve onları kabul edilmiş saymaz; Community relay'i bu olayları "gönderildi" diye kapatmaz, yeniden dener ve sonunda `FAILED` olarak saklar. Community kodu değişmedi; relay DEV'de kapalı (`LTZ_OUTBOX_RELAY_ENABLED` tanımsız).
- Gateway, ENV ve Docker yapılandırması değişmedi (`/api/v1/notification/**` yönlendirmesi ve `NOTIFICATION_SERVICE_URL` zaten vardı).
