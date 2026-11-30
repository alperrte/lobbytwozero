# Notification Talebi 02 — Resmî platform duyurusu bildirimi (`ContentPublished`, `ANNOUNCEMENT`)

> Tarih: 2026-11-25 · Gönderen: Nisa (content-service) → `notification-service`
> Sorumlu geliştirici: **atanmamış.** Notification ortak servistir (`AGENTS.md` §1).
> Durum: **TALEP / ÖNERİ.** Uç, olay ve yük bugün yoktur. Hedef kitle kararı **verilmemiştir** (§3).
> **Aşama (2026-11-29): ortak servis aşamasında yapılacak.** Notification ortak servisi en son yapılacak işler arasındadır. Duyuru bildiriminin hedef kitlesi de o aşamada kararlaştırılacaktır (content kararı K4); resmî duyuru yayımlama yetkisi (`ADMIN`) değişmez. Talep geçerlidir; ilgili iş tamamlanmış sayılmaz.
> Gereksinim: **CONT-04** (platform duyuruları), **CONT-19**; `FR-NOT-07` ("yetkili kaynak tarafından oluşturulan bildirimler hedef kitleye iletilebilmelidir"), `FR-NOT-06` (tercihler).
> Doğrulama tabanı: `main` `e5dc7b17` (2026-11-29) alınmış `feature/content-service`.
> Ortak alıcı kuralları ve kimlik doğrulama: [req-01](req-01.md).

## İhtiyaç ve gerekçe

**İhtiyaç:** yayımlanan resmî duyuru için olay alıcısı ve dağıtımı. **Gerekçe:** CONT-04 resmî platform duyurularını ayrı bir içerik olarak tanımlar; `FR-NOT-07` yetkili kaynağın oluşturduğu içerik bildirimlerinin hedef kitleye iletilmesini ister; CONT-19 notification entegrasyonunu sayar.

## 1. Kullanım senaryosu

Yönetici resmî LTZ duyurusunu yayımladığında, bildirim tercihleri izin veren hedef kitle uygulama içinde bilgilendirilir.

## 2. Mevcut destek ve eksik

- Content: `ANNOUNCEMENT` oluşturma ve yayımlama yalnız `ADMIN` (`ContentPublishingService`); duyuru herkese açık akışta `type=ANNOUNCEMENT` ile listelenir.
- `docs/architecture.md` §6.3: `ContentPublished` (content → notification) ve `AnnouncementPublished` (admin/content → notification) **[ÖNERİ]** olarak geçer; iki ad aynı ihtiyacı anlatır ve yük tanımlı değildir. Olay adı Notification sahibiyle kesinleştirilmelidir.
- Notification: alıcı, tercih ve dağıtım yoktur.

**Eksik:** duyuru yalnız akışta görünür; kimseye bildirim gitmez.

Normal haber (`NEWS`, `USER_CONTENT`) için bildirim **istenmiyor**: gereksinimlerde yazar takibi ya da abonelik yoktur, alıcı kümesi tanımsızdır.

## 3. İstenen sözleşme (ÖNERİ)

`POST {NOTIFICATION_SERVICE_URL}/internal/events`

```json
{
  "eventId": "0198a3c2-ffff-7d44-9a55-3f1c2b4d5e66",
  "eventType": "ContentPublished",
  "eventVersion": 1,
  "occurredAt": "2026-11-25T10:00:00Z",
  "producer": "content-service",
  "aggregateId": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
  "payload": {
    "contentId": "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66",
    "contentType": "ANNOUNCEMENT"
  }
}
```

- **Alıcı listesi yoktur.** Content-service kullanıcı listesi ve bildirim tercihi tutmaz; kitle seçimi ve dağıtım Notification'ındır.
- **Açık karar (Notification sahibi + ürün):** hedef kitle (tüm kullanıcılar mı, tercihi açık olanlar mı) ve dağıtım yöntemi. Bu karar verilmeden talep uygulanmamalıdır.
- Olay yalnız ilk yayında (`DRAFT → PUBLISHED`) üretilir; yayımlanmış duyurunun düzenlenmesi ve moderasyon sonrası geri alınması yeni duyuru bildirimi üretmez.
- Başlık/metin taşınmaz. Bildirimin gösterim metni için duyuru herkese açık `GET /api/v1/content/contents/{contentId}?locale=tr|en` ucundan okunabilir (mevcut sözleşme, anonim).
- Duyuru bu arada silinmiş ya da kaldırılmışsa okuma `404` döner; bu durumda bildirim gösterilmemelidir.

Beklenen yanıt `200` (olay kalıcı kaydedildikten sonra):

```json
{ "eventId": "0198a3c2-ffff-7d44-9a55-3f1c2b4d5e66", "outcome": "PROCESSED" }
```

## 4. Kimlik, yetki ve hata davranışı

[req-01](req-01.md) §4 ile aynıdır. `ContentPublished` yalnız `sub=svc:content-service` ile kabul edilir. Dağıtım uzun sürerse Notification olayı kalıcı kaydedip `200` döner, dağıtımı kendi işçisinde yapar.

## 5. Content-service tarafındaki hazırlık ve engellenen akış

- **Uygulanmadı:** outbox, relay ve token istemcisi yok; olay üretilmiyor.
- Sözleşme kabul edilince outbox kaydı yayın transaction'ına eklenecektir.
- Ön koşullar: bu talebin ve `req-01`'in alıcı modelinin kabulü, `docs/service-docs/docs-content/auth-service/talep/req-02.md`.
- Engellenen: resmî duyurunun bildirim olarak iletilmesi. Duyurunun yayımlanması ve okunması bu talepten **etkilenmez**.

## 6. Kabul kriterleri

1. `ANNOUNCEMENT` yayımlanınca kararlaştırılan hedef kitledeki her kullanıcı için en çok bir bildirim oluşur.
2. Duyuru bildirimini kapatan kullanıcıya bildirim gitmez (`FR-NOT-06`).
3. Aynı `eventId` tekrar teslim edilince yeni bildirim oluşmaz.
4. `NEWS` / `USER_CONTENT` yayını ve duyuru düzenlemesi bildirim üretmez.
5. Notification kapalıyken duyuru yine yayımlanır; olay bekler ve sonradan teslim edilir.
