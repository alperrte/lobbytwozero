# EVT-22 — Content Service bağlantısı (content ayağı)

> **2026-12-11:** Organizatör iptali (EVT-15) eklendi; "iptal eden tek akış hesap silme" ifadesi artık geçerli değildir. İptal edilen etkinliğin duyurusu yayında ve bağlı kalır (gerçek content-service ile denendi). content kodu değişmedi.

> Tarih: 2026-11-30 · Sahip: Nisa · Karar: `docs/service-docs/docs-content/decisions/CONT-tamamlama-kararlari-2026-11-30.md` (karar 5)
> **EVT-22 ve EVT-24 tamamlanmadı.** Bu belge yalnız content ile ilgili ayağı anlatır. **event-service kodu, migration'ı, yapılandırması ve API davranışı değişmedi.**

## Ne yapıldı

Yönetici etkinlik duyurusunu content-service'te elle açar ve bir etkinliğe bağlar (`PUT /api/v1/content/contents/{id}/event`). İlişki content'te tutulur (`contents.event_id`, REF); Event hiçbir content verisi tutmaz.

## content'in dayandığı Event sözleşmesi

`GET /api/v1/event/events/{eventId}` (mevcut uç, EVT-03). content bağlama sırasında çağıran yöneticinin kendi access token'ıyla bir kez okur.

| content'in kullandığı | Beklenti |
| --- | --- |
| `200` gövdesinde `id` | İstenen kimlikle aynı |
| `status` | `PLANNED`, `ACTIVE`, `COMPLETED`, `CANCELLED`. Yalnız ilk ikisi bağlanabilir; tanınmayan değer “doğrulanamadı” sayılır |
| `endsAt` | Geçmişse bağlanamaz. Event süresi geçen etkinliğin durumunu bugün değiştirmediği için ayrıca denetlenir |
| `404` | Etkinlik yok |
| Yetki | Geçerli kullanıcı token'ı yeterli (KD-4) |

Bu alanların adı ya da anlamı değiştirilecekse (özellikle EVT-15/16 yazılırken yeni bir durum eklenirse) content birlikte güncellenmelidir: yeni bir durum değeri bugün bağlamayı `503` ile reddettirir.

## Etkinlik sonradan iptal olur ya da biterse

- content'e bildirim ya da olay **gitmez**; duyuru yayında ve bağlı kalır, değişmez.
- İptal ya da bitmiş etkinliğe yeni bağlantı kurulamaz.
- Güncel durumu arayüz Event'ten okur ve bant gösterir; misafir Event detayını okuyamaz.
- Gerekirse yönetici duyuruyu elle günceller, bağlantıyı kaldırır ya da duyuruyu siler.
- Bugün iptal eden tek akış organizatör hesabının silinmesidir (EVT-15 yazılmadı).

## Doğrulama

- content testleri: `ContentCampaignAndEventLinkHttpIntegrationTest` (**sahte** event sunucusu).
- Yalıtılmış gerçek servis denemesi (2026-11-30; gerçek Auth, content, Event, Gateway): bağlama `200`; olmayan etkinlik ve süresi geçmiş (`PLANNED`) etkinlik `422`; Event kapalıyken `503`; organizatör silmesinden sonra Event `CANCELLED`, duyuru bağlı ve yayında, yeni bağlama `422`.
- event-service'in mevcut testleri `pre-push backend` içinde çalıştırıldı (sonuç: content tamamlama tablosu).
- Dağıtılmış dev ortamında doğrulama yapılmadı.

## Açık kalanlar

| Madde | Açık olan |
| --- | --- |
| EVT-22 | Notification Service üzerinden duyuru (ortak servis aşaması). Otomatik duyuru, iptal/güncelleme eşitlemesi ve organizatörün kendi duyurusunu açması yoktur (karar gereği) |
| EVT-24 | user, notification, mail ve admin entegrasyonları |
