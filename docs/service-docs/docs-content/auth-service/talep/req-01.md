# Auth Talebi 01 — `admin-service → content-service` için `events:ingest` çifti

> Tarih: 2026-11-25 · Gönderen: Nisa (content-service) → `auth-service` (Kerem)
> Durum: **UYGULANDI (2026-12-20, Nisa; kullanıcının açık izniyle).** `admin-service → content-service: events:ingest` Auth yapılandırmasına eklendi (ayrıca `content-service → admin-service: events:ingest`). Aşağıdaki metin talebin özgün halidir.
> **Aşama (2026-11-29): ortak servis aşamasında yapılacak.** Admin Service'e bağlıdır; admin-service yazılırken birlikte ele alınacaktır, şimdi Kerem'den bir işlem beklenmiyor. Talep geçerlidir; ilgili iş tamamlanmış sayılmaz.
> Gereksinim: **CONT-10** (moderatör tarafından yayından kaldırma), **CONT-19** (servis sınırları).
> Doğrulama tabanı: `main` `e5dc7b17` (2026-11-29) alınmış `feature/content-service`.

## İhtiyaç ve gerekçe

**İhtiyaç:** admin-service'in `aud=content-service`, `events:ingest` servis token'ı alabilmesi. **Gerekçe:** CONT-10 moderasyon akışının yalnız admin-service üzerinden yürümesini ister; content-service'te moderatör için doğrudan yazma ucu yoktur.

## 1. Kullanım senaryosu

Moderasyon kararı `admin-service`'te verilir. Admin kararı content-service'e `ModerationActionTaken` olayıyla iletir (`POST /internal/events`); content-service yayımlanmış haberi yayından kaldırır ya da geri alır. Bu çağrı için admin-service'in Auth'tan `aud=content-service` servis token'ı alabilmesi gerekir.

## 2. Mevcut destek ve eksik

- **Var:** token ucu `POST /internal/v1/service-tokens` ve hedefe bağlı `events:ingest` modeli (`docs/service-docs/docs-auth/servis-sozlesmeleri.md` §3.5).
- **Var:** `admin-service` istemcisi ve `admin-service → community-service = events:ingest` çifti (`backend/services/auth-service/src/main/resources/application.properties`, `ltz.auth.service-clients.clients.admin-service.targets.community-service`).
- **Var:** content-service alıcısı hazır ve testlidir (`InternalEventController`, `SecurityConfig`, `JwtConfig.serviceTokenValidator`).
- **Eksik:** `ltz.auth.service-clients.clients.admin-service.targets.content-service` tanımlı değil. Admin-service yazılsa bile token isteği `403 SERVICE_AUDIENCE_FORBIDDEN` alır ve karar content-service'e ulaşamaz.
- **Kanıt:** Yalıtılmış gerçek servis denemesi (2026-11-29; gerçek Auth ve content-service, geçici PostgreSQL): depodaki yapılandırmayla bu istek `403 SERVICE_AUDIENCE_FORBIDDEN` döndü. Aynı çalıştırmada çift yalnız komut satırı ayarıyla tanımlanınca gerçek Auth `scope=events:ingest` token'ı üretti ve content-service bu token'la kararı uyguladı (`PROCESSED`, sonra `DUPLICATE`). Bu bir simülasyondur; depodaki Auth yapılandırması değiştirilmedi.

## 3. İstenen sözleşme (ÖNERİ)

Mevcut modele tek çift eklenmesi; yeni token türü, kapsam ya da ENV istenmez (`AUTH_ADMIN_SERVICE_CLIENT_SECRET` zaten tanımlıdır).

```properties
ltz.auth.service-clients.clients.admin-service.targets.content-service=events:ingest
```

`docs/service-docs/docs-auth/servis-sozlesmeleri.md` §3.5 tablosuna da `svc:admin-service → content-service → events:ingest` satırı eklenmelidir.

Örnek istek (gizli anahtar yer tutucudur):

```http
POST {AUTH_SERVICE_URL}/internal/v1/service-tokens
Content-Type: application/json

{ "clientId": "admin-service", "clientSecret": "<AUTH_ADMIN_SERVICE_CLIENT_SECRET>", "audience": "content-service" }
```

Beklenen yanıt biçimi (mevcut sözleşme):

```json
{ "accessToken": "…", "tokenType": "Bearer", "expiresIn": 60, "scope": "events:ingest" }
```

## 4. Kimlik, yetki ve hata davranışı

Content-service token'da şunları doğrular (uygulanmış ve testli): RS256 + JWKS, `typ=svc+jwt`, `iss=ltz-auth`, `aud` içinde `content-service`, `sub=svc:admin-service` (olay zarfındaki `producer` ile tam eşleşme), `scope` içinde `events:ingest`, `jti`, ömür en fazla 60 sn.

| Durum | Sonuç |
| --- | --- |
| Çift tanımsız (bugün) | Auth `403 SERVICE_AUDIENCE_FORBIDDEN` |
| Yanlış gizli anahtar | Auth `401 INVALID_CLIENT` |
| Token yok / geçersiz / yanlış `aud` / kullanıcı token'ı | content `401` |
| `events:ingest` yok ya da `sub` ≠ `svc:<producer>` | content `403` |

## 5. Content-service tarafındaki hazırlık ve engellenen akış

- Hazır: alıcı uç, `eventId` tekilleştirmesi, karar rolüne göre yetki denetimi, değişmez moderasyon kaydı (`docs/api.md` → CONTENT → İç Olay Girişi). Content tarafında bu talep için kod değişikliği gerekmez.
- Engellenen: **CONT-10'un tamamı.** Moderatör için doğrudan yazma ucu bilinçli olarak yoktur; bu çift ve admin-service göndericisi (`docs/service-docs/docs-content/admin-service/talep/req-01.md`) olmadan canlı ortamda hiçbir içerik moderasyonla kaldırılamaz.

## 6. Kabul kriterleri

1. `admin-service` istemcisi `audience=content-service` ile token alır; token'da `aud=content-service`, `sub=svc:admin-service`, `scope=events:ingest`, ömür 60 sn'dir.
2. Aynı token `community-service` ya da Auth iç uçlarında geçmez.
3. Bu çifti tanımlı olmayan başka bir istemci (ör. `community-service`) `audience=content-service` istediğinde `403 SERVICE_AUDIENCE_FORBIDDEN` alır.
4. Bu token ile geçerli bir `DISMISS` olayı content-service'te `200 PROCESSED` döner; aynı `eventId` tekrarında `200 DUPLICATE` döner.
5. Auth'un yapılandırma testleri (`ServiceClientPropertiesFileTest`, `ServiceClientConfigTest`) yeni çifti kapsar.

## 7. Bilgi: content-service hesap silme ucu hazır

> Bu bölümdeki teyit ve ortak dev doğrulaması isteği ertelenmedi; güncel hali [req-03](req-03.md)'tedir.

Talep değildir. `docs/service-docs/docs-auth/verilen-cevaplar/hatirlatma-2026-11-18-silme-ucu.md` content-service için ucun eksik olduğunu yazar. Uç `feature/content-service` çalışma kopyasında uygulanmıştır (henüz commit edilmedi, `main`'de yok): `DELETE /internal/v1/accounts/{accountId}` (`aud=content-service`, `sub=svc:auth-service`, `scope=account:erase`, `account_id` = yol; başarıda ve hesap yoksa `204`). Auth'ta değişiklik gerekmez.

- Yalıtılmış gerçek servis denemesi (2026-11-29; gerçek Auth ve content-service, geçici PostgreSQL): gerçek silme koordinatöründe `content` görevi ilk denemede `CONFIRMED` oldu (`AUTH_DELETION_GRACE_PERIOD=PT0S`). Dal `main`'e girip dağıtıldıktan sonra dev ortamında Auth sahibiyle birlikte doğrulama (rehber §6.5) **yapılmadı**.
- **Auth sahibiyle teyit edilmesi gereken nokta (rehber §3, saklama istisnası):** silinen hesap başkasının içeriğinde yönetici/moderatörse `featured_by`, `removed_by` ve `content_moderation_actions.actor_id` nil UUID yapılır. Karar, karar rolü, zaman ve içeriğe ilişkin gerekçe metni korunur.
