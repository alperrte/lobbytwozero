# Auth Talebi 02 — `content-service → notification-service` için `events:ingest` çifti

> Tarih: 2026-11-25 · Gönderen: Nisa (content-service) → `auth-service` (Kerem)
> Durum: **TALEP — Auth'ta uygulanmadı.**
> **Aşama (2026-11-29): ortak servis aşamasında yapılacak.** Notification Service'e bağlıdır; alıcı sözleşmesi kabul edildikten sonra ele alınacaktır, şimdi Kerem'den bir işlem beklenmiyor. Talep geçerlidir; ilgili iş tamamlanmış sayılmaz.
> **Ön koşul:** Auth kuralı gereği alıcısı olmayan izin tanımlanmaz (`docs/service-docs/docs-auth/servis-sozlesmeleri.md` §3.5). Bu talep, `docs/service-docs/docs-content/notification-service/talep/req-01.md` sözleşmesi Notification sahibi tarafından kabul edildikten **sonra** uygulanmalıdır.
> Gereksinim: **CONT-10** ve **CONT-19**; `docs/SECURITY.md` §5 (moderasyon sonucu sahibine bildirilir).
> Doğrulama tabanı: `main` `e5dc7b17` (2026-11-29) alınmış `feature/content-service`.

## İhtiyaç ve gerekçe

**İhtiyaç:** content-service'in `aud=notification-service`, `events:ingest` token'ı alabilmesi. **Gerekçe:** CONT-19 notification-service ile sözleşme bazlı entegrasyon ister; moderasyon sonucu içeriğin sahibine bildirilmelidir (`docs/SECURITY.md` §5).

## 1. Kullanım senaryosu

Content-service bir haberi moderasyon kararıyla kaldırdığında yazarın bilgilendirilmesi için `notification-service`'e olay gönderir (`ContentRemoved`). Kabul edilirse resmî duyuru bildirimi de (`ContentPublished`, `docs/service-docs/docs-content/notification-service/talep/req-02.md`) aynı çifti kullanır.

## 2. Mevcut destek ve eksik

- **Var:** `content-service` istemcisi (`AUTH_CONTENT_SERVICE_CLIENT_SECRET`, boşsa kapalı) ve tek hedefi `game-service = game-identity:decision:read` (Auth `application.properties`, main). Bu hedef GAME-26 kapsam genişletmesine aittir; bildirimle ilgisi yoktur.
- **Var:** `community-service → notification-service = events:ingest` çifti (aynı model).
- **Eksik:** `content-service → notification-service` çifti tanımlı değil. Yalıtılmış gerçek servis denemesi (2026-11-29; gerçek Auth ve content-service, geçici PostgreSQL): bu token isteği `403 SERVICE_AUDIENCE_FORBIDDEN` döndü.
- **Eksik (Compose, ortak dosya):** main'deki `docker-compose.yml` `AUTH_CONTENT_SERVICE_CLIENT_SECRET` değerini ne auth-service'e ne content-service'e aktarıyor; content-service ortamında yalnız ortak DB bloğu ve `DB_CONTENT_NAME` var.

## 3. İstenen sözleşme (ÖNERİ)

```properties
ltz.auth.service-clients.clients.content-service.targets.notification-service=events:ingest
```

Ek olarak §3.5 tablosuna ilgili satır eklenmeli. Compose aktarımı için yeni bir anahtar **adı** gerekmez, fakat `docker-compose.yml` ve ENV şablonu ortak dosyadır; `docs/SECURITY.md` §1 gereği ayrıca açık onay ister. Content-service bu dosyalara dokunmadı.

Örnek istek (gizli anahtar yer tutucudur):

```json
{ "clientId": "content-service", "clientSecret": "<AUTH_CONTENT_SERVICE_CLIENT_SECRET>", "audience": "notification-service" }
```

Beklenen yanıt (mevcut token ucu biçimi):

```json
{ "accessToken": "…", "tokenType": "Bearer", "expiresIn": 60, "scope": "events:ingest" }
```

## 4. Kimlik, yetki ve hata davranışı

- Token: `typ=svc+jwt`, RS256, `aud=notification-service`, `sub=svc:content-service`, `scope=events:ingest`, 60 sn.
- Auth bir hedefin tanımlı tüm kapsamlarını token'a yazar; `notification-service` hedefinde yalnız `events:ingest` olmalıdır.
- Gizli anahtar boşsa istemci kapalıdır (`401 INVALID_CLIENT`); çift tanımsızsa `403 SERVICE_AUDIENCE_FORBIDDEN`. Her iki durumda content-service olayı teslim edilmiş saymamalıdır.

## 5. Content-service tarafındaki hazırlık ve engellenen akış

- **Hazırlık yok:** content-service'te servis token istemcisi, outbox tablosu ve relay **uygulanmadı**. Alıcı sözleşmesi kabul edilmeden olay biçimi sabitlenmez.
- Engellenen: `ContentRemoved` ve `ContentPublished` teslimi.

## 6. Kabul kriterleri

1. `content-service` istemcisi `audience=notification-service` ile `scope=events:ingest` token'ı alır.
2. Aynı istemci `admin-service`, `community-service` ya da Auth iç uçları için bu kapsamı alamaz (`403`).
3. Mevcut `content-service → game-service` çiftinin davranışı değişmez; iki hedefin token'ları birbirinin yerine geçmez.
4. Gizli anahtar boşken token alınamaz (fail-closed).
