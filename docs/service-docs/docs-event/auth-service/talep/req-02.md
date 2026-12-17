# req-02 — auth-service: `event-service → notification-service` için `events:ingest` izni

> Kimden: Event Service (Nisa) · Kime: auth-service sahibi (Kerem) · Tarih: 2026-12-15 · Durum: **KAPANDI (2026-12-15)**
>
> **Çözüm:** Kerem, bu iznin Event tarafında tanımlanmasına onay verdi (kullanıcının bildirdiği onay, 2026-12-15). Onay yalnız bu çift içindir. Yapılan değişiklikler:
> - `auth-service` `application.properties`: tek satır, `ltz.auth.service-clients.clients.event-service.targets.notification-service=events:ingest`;
> - `docs-auth/servis-sozlesmeleri.md` §3.5: satır 17;
> - testler: `ServiceAudienceTokenTest.eventNotificationIcinYalnizOlayGirisiTokeniAlir` ve `ServiceClientPropertiesFileTest`.
>
> JWT üretimi/doğrulaması, giriş/kayıt, refresh, roller, diğer servislerin izinleri, ENV ve sırlar değişmedi. Doğrulama: Auth hedefli testleri 43/0. DEV'de yalnız auth-service yeniden derlendi; Event'in bekleyen üç olayı ilk denemede teslim edildi.

## Neden gerekli

Event Service, katılımcılara üç uygulama içi bildirim gönderir: hatırlatma (NOT-EVT-01), iptal (NOT-EVT-02) ve güncelleme (NOT-EVT-03). Olaylar Event'in `outbox_events` tablosuna yazılır ve relay ile notification-service'in `POST /internal/events` ucuna iletilir.

Alıcı uç, Auth'un D4 servis token'ını ister:

- `typ=svc+jwt`;
- tek `aud=notification-service`;
- `sub=svc:event-service`;
- `scope=events:ingest`.

Event bu token'ı mevcut `AuthServiceTokenClient` ile `POST /internal/v1/service-tokens` ucundan alır. Gövde `{ clientId: "event-service", clientSecret, audience: "notification-service" }` biçimindedir. Yeni bir kimlik mekanizması eklenmedi.

Auth yapılandırmasında bu çift **tanımlı değil**. `backend/services/auth-service/src/main/resources/application.properties` dosyasındaki durum:

```properties
ltz.auth.service-clients.clients.event-service.targets.game-service=game-identity:decision:read
# notification-service hedefi yok → Auth 403 SERVICE_AUDIENCE_FORBIDDEN döner
```

`docs-auth/servis-sozlesmeleri.md` §3.5'e göre çift yalnız alıcı sözleşmesi olduğunda açılır: "alıcısı olmayan izin tanımlanmaz". Alıcı artık var: notification-service `POST /internal/events`, `docs/api.md` NOTIFICATION bölümü.

**DEV kanıtı (2026-12-15):** Event relay'i token istediğinde auth-service logu şunu yazdı:

```text
WARN ... ServiceClientTokenService : Service client audience not allowed clientId=event-service audience=notification-service
```

## İstenen değişiklik (Auth sahibinin yetkisinde)

1. `application.properties` dosyasına şu satırı ekleyin (community-service satırı 99 ile aynı biçim):

   ```properties
   ltz.auth.service-clients.clients.event-service.targets.notification-service=events:ingest
   ```

2. `docs-auth/servis-sozlesmeleri.md` §3.5 tablosuna yeni bir satır ekleyin:

   | Çağıran (`sub`) | Hedef (`aud`) | Kapsam | Neden |
   | --- | --- | --- | --- |
   | `svc:event-service` | `notification-service` | `events:ingest` | Katılımcı bildirimleri (`EventReminderDue`, `EventCancelled`, `EventUpdated`) |

3. Auth'un mevcut hedef/kapsam testlerine bu çifti ekleyin; örneğin `ServiceAudienceTokenTest` veya `ServiceClientTokenServiceTest`. Testler iki durumu doğrulamalıdır:
   - `event-service` için `audience=notification-service` isteği `events:ingest` kapsamlı token alır;
   - başka bir kapsam verilmez.

**Yeni ENV gerekmez.** Event, mevcut `AUTH_EVENT_SERVICE_CLIENT_SECRET` anahtarını kullanır. Bu anahtar DEV'de hem auth hem event konteynerinde tanımlı. Değeri okunmadı, yalnız tanımlı olduğu doğrulandı.

**DB değişikliği gerekmez.**

## Kabul ölçütü

- `POST /internal/v1/service-tokens` ile `clientId=event-service` ve `audience=notification-service` gönderildiğinde `200` döner. Token şu özellikleri taşır: `scope` "events:ingest", `aud=["notification-service"]`, `sub=svc:event-service`.
- `event-service` için başka bir hedef veya kapsam açılmaz.

## Etki

- **İzin gelene kadar:**
  - Event'in bildirim olayları outbox'ta `PENDING` bekler ve kaybolmaz.
  - Token alınamadığı için deneme sayısı tüketilmez; relay dakikada bir yeniden dener.
  - Kullanıcılara Event bildirimi ulaşmaz.
  - Event → Notification → Frontend akışı DEV'de **uçtan uca doğrulanamaz**.
- **İzin geldikten ve auth-service yeniden başlatıldıktan sonra:**
  - Bekleyen olaylar teslim edilir.
  - Hatırlatmalar teslim anında yeniden doğrulanır. Başlamış, iptal edilmiş veya yeniden planlanmış etkinliğin eski hatırlatması gönderilmez.

## Doğrulama (sahibi çalıştırır)

```powershell
mvn -B -f backend/pom.xml -pl services/auth-service -Dtest="ServiceAudienceTokenTest,ServiceClientTokenServiceTest" test
```
