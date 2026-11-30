# Notification Talebi 01 — Moderasyonla kaldırılan haberin yazarına bildirim (`ContentRemoved`)

> Tarih: 2026-11-25 · Gönderen: Nisa (content-service) → `notification-service`
> Sorumlu geliştirici: **atanmamış.** Notification ortak servistir (`AGENTS.md` §1).
> Durum: **TALEP / ÖNERİ.** Aşağıdaki uç ve yük bugün ne Notification'da ne content-service'te vardır.
> **Aşama (2026-11-29): ortak servis aşamasında yapılacak.** Notification ortak servisi en son yapılacak işler arasındadır. Talep geçerlidir; ilgili iş tamamlanmış sayılmaz.
> Gereksinim: **CONT-10**, **CONT-19** (notification-service ile sözleşme bazlı entegrasyon); `docs/SECURITY.md` §5 ("Moderasyon sonucu sahibine bildirilir"); `FR-NOT-01`.
> Doğrulama tabanı: `main` `e5dc7b17` (2026-11-29) alınmış `feature/content-service`.

## İhtiyaç ve gerekçe

**İhtiyaç:** moderasyonla kaldırılan içeriğin sahibini bilgilendirecek bir olay alıcısı. **Gerekçe:** `docs/SECURITY.md` §5 moderasyon sonucunun sahibine bildirilmesini ister; CONT-19 notification-service ile sözleşme bazlı entegrasyonu sayar. Bugün yazar kaldırmayı yalnız içeriğini kendisi açarsa görür.

## 1. Kullanım senaryosu

Admin kararıyla bir haber/duyuru yayından kaldırıldığında yazarı uygulama içinde bilgilendirilir. Yazar ayrıntıyı ve gerekçeyi content-service'ten kendi kimliğiyle okur.

## 2. Mevcut destek ve eksik

- Notification: `backend/services/notification-service/src/main` altında yalnız `NotificationServiceApplication` ve `application.properties` vardır. Olay alıcısı, bildirim tablosu ve kullanıcı API'si yoktur. `docs/api.md` NOTIFICATION: `_Kayıt yok._`
- `docs/architecture.md` §6.3 `ContentPublished` / `ContentRemoved` olaylarını (content → notification) yalnız **[ÖNERİ]** olarak listeler; yük tanımlı değildir.
- Auth: `content-service → notification-service` çifti yoktur (`docs/service-docs/docs-content/auth-service/talep/req-02.md`).
- Content: yazar kaldırılmış içeriğinde `removedAt` ve `removalReason` alanlarını görür; ancak bunu öğrenmesi için içeriği kendisinin açması gerekir.

**Eksik:** kaldırma yazara bildirilmiyor.

Alternatif: katalog `ModerationActionTaken` olayını Notification'ın da tüketmesini öngörür; fakat bu olay yazarın kimliğini taşımaz (yazar yalnız `content_db`'dedir). Bu yüzden alıcıyı bilen olayın content-service'ten çıkması önerilir.

## 3. İstenen sözleşme (ÖNERİ)

`POST {NOTIFICATION_SERVICE_URL}/internal/events` (Gateway'e açılmaz). Zarf `docs/architecture.md` §6.2'dir; community-service'in Notification talebiyle aynı alma modeli kullanılır.

```json
{
  "eventId": "0198a3c2-eeee-7d44-9a55-3f1c2b4d5e66",
  "eventType": "ContentRemoved",
  "eventVersion": 1,
  "occurredAt": "2026-11-25T10:00:00Z",
  "producer": "content-service",
  "aggregateId": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
  "payload": {
    "contentId": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
    "contentType": "NEWS",
    "recipientId": "0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66"
  }
}
```

- `aggregateId` = `contentId`; `occurredAt` = kaldırma zamanı; `contentType` = `NEWS` | `ANNOUNCEMENT` | `USER_CONTENT`; `recipientId` = içeriğin yazarı.
- Yük **başlık, metin, gerekçe ve karar veren kimliği taşımaz**. Karar veren yazara gösterilmez; gerekçe content-service'in yetkili okumasından alınır.
- Yalnız karar gerçekten uygulandığında (`PUBLISHED → REMOVED`) üretilir. Etkisiz, tekrarlanan, reddedilen ve `DISMISS` kararları olay üretmez. Aynı içerik geri alınıp yeniden kaldırılırsa yeni `eventId` ile yeni olay üretilir.
- `RESTORE` için bildirim istenmiyor (gereksinimde yok).

Beklenen yanıt `200` (content-service yalnız durum kodunu kullanacaktır; `outcome`: `PROCESSED` | `DUPLICATE` | `IGNORED`):

```json
{ "eventId": "0198a3c2-eeee-7d44-9a55-3f1c2b4d5e66", "outcome": "PROCESSED" }
```

## 4. Kimlik, yetki ve hata davranışı

- Notification doğrular: `typ=svc+jwt`, RS256/JWKS, `iss=ltz-auth`, `aud=notification-service`, `scope` içinde `events:ingest`, `sub=svc:content-service` = `svc:<producer>`, `jti`, ömür ≤ 60 sn. Kullanıcı token'ı kabul edilmez. `ContentRemoved` yalnız `content-service` üreticisinden kabul edilir.
- Kalıcı kabul: `200` yalnız kayıt commit edildikten sonra döner. Aynı `eventId` ikinci bildirim üretmez.
- Bilinmeyen `eventType` ya da desteklenmeyen `eventVersion`: `200 IGNORED`.
- `400` geçersiz zarf/yük, `401` kimlik, `403` kapsam ya da `sub`–`producer`, `429/503` geri basınç. Content-service her 2xx dışı yanıtı ve zaman aşımını (5 sn) teslim edilmemiş sayacaktır.
- Bildirim yalnız `recipientId` sahibine gösterilir. Hesap silinince o alıcının bildirimleri temizlenir.

## 5. Content-service tarafındaki hazırlık ve engellenen akış

- **Uygulanmadı:** outbox tablosu, relay ve servis token istemcisi yok; `ContentRemoved` **üretilmiyor**. Sözleşme kabul edilmeden olay biçimi sabitlenmedi.
- Hazır olan veri: karar `ContentModerationService.applyDecision` içinde tek transaction'da uygulanır; yazar, tür ve kaldırma zamanı bu noktada bellidir. Sözleşme kabul edilince outbox kaydı aynı transaction'a eklenecektir (boş content migration aralığı V108–V110).
- Sözleşme öncesi yapılan kaldırmalar için geriye dönük bildirim üretilmez (kararlar `content_moderation_actions` içinde durur; istenirse ayrıca kararlaştırılır).
- Relay'in açılması için `docs/service-docs/docs-content/auth-service/talep/req-02.md` ve gizli anahtarın Compose aktarımı da gerekir.
- Engellenen: `docs/SECURITY.md` §5'teki "moderasyon sonucu sahibine bildirilir" kuralının content için karşılanması.

## 6. Kabul kriterleri

1. Yayımlanmış haber admin kararıyla kaldırılınca yazar için **tek** bildirim oluşur; başka kullanıcı görmez.
2. Aynı `eventId` yeniden teslim edilince ikinci bildirim oluşmaz.
3. Reddedilen karar (`ANNOUNCEMENT` + `MODERATOR`), `DISMISS` ve etkisiz karar bildirim üretmez.
4. Notification kapalıyken moderasyon kararı yine uygulanır; olay content outbox'ında bekler ve servis dönünce teslim edilir.
5. Yanlış `aud`, `scope`, `sub`≠`producer` ve kullanıcı token'ı alıcıda reddedilir.
6. Bildirimde ve olay yükünde karar veren kimliği, gerekçe ve içerik metni bulunmaz.
