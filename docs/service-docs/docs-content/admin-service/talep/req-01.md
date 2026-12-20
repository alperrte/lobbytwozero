# Admin Talebi 01 — Haber/duyuru için `ModerationActionTaken` göndericisi

> Tarih: 2026-11-25 · Gönderen: Nisa (content-service) → `admin-service`
> Sorumlu geliştirici: **atanmamış.** Admin ortak servistir (`AGENTS.md` §1). Değişiklikten önce sorumlu belirlenmelidir.
> Durum: **UYGULANDI (2026-12-20, Nisa; kullanıcının açık izniyle).** Admin, Content vakalarının (V164; haber ve haber yorumu raporları) kararlarını `ModerationActionTaken` ile content-service `POST /internal/events` ucuna gönderir. Kararlar yalnız raporla açılan vakalardan verilir (raporsuz doğrudan haber kaldırma ekranı yoktur). DEV'de karar teslimi henüz doğrulanmadı. Aşağıdaki metin talebin özgün halidir.
> **Aşama (2026-11-29): ortak servis aşamasında yapılacak.** Admin ortak servisi en son yapılacak işler arasındadır. Talep geçerlidir; ilgili iş tamamlanmış sayılmaz.
> Gereksinim: **CONT-10** (moderatör tarafından yayından kaldırma; akış ortak `admin-service` üzerinden), **CONT-04** (resmî duyuru yetkisi), **CONT-19**.
> Doğrulama tabanı: `main` `e5dc7b17` (2026-11-29) alınmış `feature/content-service`.
> İlgili: community-service'in aynı alıcıya ait talebi (main'de `docs/service-docs/docs-community/admin-service/talep/req-01.md`). Zarf ortaktır; **yük farklıdır** (§3).

## İhtiyaç ve gerekçe

**İhtiyaç:** moderasyon kararını content-service'e gönderen admin-service tarafı. **Gerekçe:** CONT-10 yayından kaldırmanın gerekçe, karar veren ve zamanla kaydedilmesini ve akışın ortak admin-service üzerinden yürümesini ister; bu gönderici olmadan content'teki alıcıyı çağıran yoktur.

## 1. Kullanım senaryosu

1. Moderatör ya da yönetici yayımlanmış bir haberi inceler ve gerekçeyle kaldırma kararı verir.
2. Admin kararı veren kullanıcının güncel rolünü doğrular, denetim kaydına yazar ve olayı content-service'e gönderir.
3. Content-service içeriği akıştan, detaydan ve görsel adresinden kaldırır; yazar gerekçeyi görür.
4. Gerekirse aynı yoldan `RESTORE` kararı ile içerik geri alınır.

## 2. Mevcut destek ve eksik

- Admin: `backend/services/admin-service/src/main` altında yalnız `AdminServiceApplication` ve `application.properties` vardır. Karar ekranı/ucu, denetim kaydı, servis token istemcisi ve olay göndericisi **yoktur**. `docs/api.md` ADMIN: `_Kayıt yok._`
- Auth: `admin-service → content-service` çifti tanımsızdır (`docs/service-docs/docs-content/auth-service/talep/req-01.md`).
- Content: `POST /internal/events` uygulanmış ve testlidir (`InternalEventController`, `InboundEventService`, `ContentModerationService`; `docs/api.md` → CONTENT → İç Olay Girişi). Yalıtılmış gerçek servis denemesi (2026-11-29; gerçek Auth ve content-service, geçici PostgreSQL), eksik Auth çifti simüle edilerek: gerçek Auth token'ıyla `REMOVE` uygulandı, aynı `eventId` `DUPLICATE` döndü, duyuruya `MODERATOR` kararı `403` aldı. Olayı admin-service yerine test betiği gönderdi; **admin-service ile entegrasyon doğrulanmadı.**

## 3. Sözleşme

**Content tarafı mevcut sözleşmedir** (uygulanmış). **Admin tarafındaki gönderici bir öneridir.**

`POST {CONTENT_SERVICE_URL}/internal/events` (Gateway'de route edilmez).

```json
{
  "eventId": "0198a3c2-eeee-7d44-9a55-3f1c2b4d5e66",
  "eventType": "ModerationActionTaken",
  "eventVersion": 1,
  "occurredAt": "2026-11-25T10:00:00Z",
  "producer": "admin-service",
  "aggregateId": "0198a3c2-1111-7d44-9a55-3f1c2b4d5e66",
  "payload": {
    "targetType": "CONTENT",
    "targetId": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
    "action": "REMOVE",
    "moderatorId": "0198a3c2-8c2f-7d44-9a55-3f1c2b4d5e66",
    "moderatorRole": "MODERATOR",
    "reason": "Örnek gerekçe: kurallara aykırı içerik",
    "reportId": "0198a3c2-2222-7d44-9a55-3f1c2b4d5e66"
  }
}
```

- `action`: `REMOVE` | `RESTORE` | `DISMISS`. `HIDE` **desteklenmez** (`400`).
- `moderatorId`, `moderatorRole` (`MODERATOR` | `ADMIN`) ve `reason` (1-500) `REMOVE`/`RESTORE` için zorunludur; `reportId` isteğe bağlıdır.
- **Community yükünden farkı:** hedef `CONTENT`'tir; `moderatorId`, `moderatorRole` ve `reason` zorunludur.
- Zarfta tanımsız alan reddedilir (`400`). Yükte yalnız yukarıdaki alanlar okunur; Admin ek yük alanlarının işlendiğini ya da reddedileceğini varsaymamalıdır.
- `reason` içeriğin yazarına gösterilir; kişisel veri ya da iç not yazılmamalıdır.

Yanıt `200`: `{ "eventId": "UUID", "outcome": "PROCESSED | DUPLICATE | IGNORED" }`.

## 4. Kimlik, yetki ve hata davranışı

- Token: `POST {AUTH_SERVICE_URL}/internal/v1/service-tokens`, `audience=content-service` → `svc+jwt`, `sub=svc:admin-service`, `scope=events:ingest`, 60 sn.
- **Karar veren insanı Admin doğrular** (güncel `MODERATOR`/`ADMIN`). Content-service token ile yalnız çağıranın admin-service olduğunu bilir ve yükteki role güvenir.
- Resmî duyuru (`ANNOUNCEMENT`) için `REMOVE`/`RESTORE` yalnız `moderatorRole=ADMIN` ile uygulanır; content-service bunu kendi verisinden ayrıca denetler.

| Content yanıtı | Admin'in yapması gereken |
| --- | --- |
| `200 PROCESSED` / `DUPLICATE` | Teslim edildi. İçerik yoksa ya da durum zaten uygunsa da `PROCESSED` döner (etkisiz) |
| `200 IGNORED` | Yalnız tanınmayan olay türünde; karar teslimi için beklenmez, yapılandırma hatası sayılmalı |
| `400` | Geçersiz yük: kalıcı red, aynı yükle yeniden denenmez |
| `403` (yetersiz karar yetkisi) | Kalıcı red; olay işlenmiş sayılmaz. Yetkili kararla aynı `eventId` gönderilebilir |
| `403` (kapsam / `sub` uyuşmazlığı), `401` | Yapılandırma ya da token sorunu: token yenilenir, sürerse alarm |
| `5xx`, zaman aşımı, bağlantı hatası | Aynı `eventId` ile üstel beklemeyle yeniden denenir; vaka `PENDING_APPLY` kalır |

Not: content-service iki `403` nedenini aynı durum koduyla döner; Admin ayrımı yanıt gövdesine bağlamamalıdır. Üç kuralı kendisi sağlamalıdır: doğru kapsam, `sub`–`producer` eşleşmesi ve duyuru için `ADMIN` kararı.

Aynı içerik için kararlar **sıralı** iletilmelidir: content-service olay sırası işareti tutmaz; önceki karar `2xx` almadan sonraki gönderilmemelidir.

## 5. Content-service tarafındaki hazırlık ve engellenen akış

- Hazır ve testli: servis token doğrulaması, yük ve rol doğrulaması, yetki matrisi, `eventId` tekilleştirmesi (inbox), kaldırma/geri alma, değişmez geçmiş kaydı, salt okunur `GET /api/v1/content/moderation/contents/{contentId}/actions`.
- Engellenen: **CONT-10 uçtan uca.** Admin göndericisi olmadan canlıda hiçbir haber/duyuru moderasyonla kaldırılamaz; content-service'te bunun için ikinci bir yol açılmaz.
- Bu talep rapor akışı (`ContentReported`) istemez: Content gereksinimlerinde kullanıcı raporlama görevi yoktur ve content-service rapor üretmez.

## 6. Kabul kriterleri

1. Dev'de gerçek Auth token'ıyla `MODERATOR` kararı `NEWS` içeriğini kaldırır: akış, detay ve görsel adresi misafire `404`/boş olur; geçmişte tek kayıt vardır (`actorRole=MODERATOR`, `source=ADMIN_SERVICE`).
2. Aynı `eventId` yeniden gönderilince `DUPLICATE` döner ve ikinci kayıt oluşmaz.
3. `ANNOUNCEMENT` için `MODERATOR` kararı `403` alır, içerik değişmez; aynı kararın `ADMIN` ile gönderimi uygulanır.
4. `RESTORE` içeriği geri açar; öne çıkarma geri gelmez.
5. Content-service kapalıyken karar kaybolmaz; servis dönünce aynı `eventId` ile teslim edilir.
6. Moderatör olmayan kullanıcı Admin'de karar veremez; content-service'e olay gitmez.
7. Aynı içeriğe ardışık `REMOVE` → `RESTORE` kararları sırası bozulmadan uygulanır.

## 7. Bilgi

Admin-service'in kendi hesap silme ucu da eksiktir (`docs/service-docs/docs-auth/verilen-cevaplar/hatirlatma-2026-11-18-silme-ucu.md`). Bu talebin parçası değildir.
