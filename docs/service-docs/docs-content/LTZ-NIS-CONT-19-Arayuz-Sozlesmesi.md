# Content arayüz sözleşmesi

> Tarih: 2026-11-30 · Servis: content-service (Nisa) · Hedef okur: content ekranlarını yazacak frontend geliştiricisi.
> Alan, doğrulama ve hata ayrıntılarının kaynağı `docs/api.md` → CONTENT, USER, GAME ve EVENT'tir. Bu belge hangi ekranın hangi ucu kullanacağını ve birden fazla servisi nasıl birleştireceğini söyler. **Content arayüzü henüz yazılmadı.**

## 1. Ortak kurallar

- Bütün istekler Gateway'den geçer. Çerezle yapılan `POST/PUT/PATCH/DELETE` için `X-XSRF-TOKEN` gerekir.
- Hatalar `ProblemDetail`'dir. Doğrulama hatasında `violations[]`, yayın kuralında `issues[]` (`tr:BODY_TOO_SHORT`) bulunur.
- Süresi dolmuş ya da geçersiz oturum çerezi herkese açık uçlarda da `401` verir; misafir sayılmaz. Oturum yenilenir ya da istek kimliksiz yinelenir.
- `413`: gövde (JSON 256 KiB, görsel 2 MiB) büyük. `429`: `Retry-After` süresi gösterilir, istek otomatik yinelenmez. `503`: dış doğrulama ya da görsel işleme geçici olarak yapılamadı; kullanıcı yeniden deneyebilir.
- Metinler düz metindir; HTML ya da Markdown yorumlanmaz, `dangerouslySetInnerHTML` kullanılmaz.
- Zamanlar UTC döner; kullanıcının saat diliminde gösterilir.
- URL slug'ı backend'de yoktur. Kararlı adres için rota `{kimlik}` ya da `{başlıktan-slug}-{kimlik}` olarak arayüzde üretilebilir; arama her zaman kimlikle yapılır.

## 2. Ekran → uç

| Ekran / işlem | Uç | Kim |
| --- | --- | --- |
| Haber ve duyuru listesi, arama | `GET /api/v1/content/contents` (`q`, `type`, `category`, `gameId`, `eventId`, `campaignStatus`, `featured`, `from`, `to`, `locale`, `limit`≤50, `cursor`) | Herkes |
| Detay | `GET /contents/{id}?locale=` | Herkes (yayımlanmış); sahibi her durum |
| Görsel | `contentUrl` / `coverImageUrl`; `alt` = `altTr`/`altEn` ya da `coverImageAlt` | Görünürlük içerikle aynı |
| Kategoriler | `GET /categories` | Herkes |
| Kendi içeriklerim | `GET /me/contents?status=DRAFT\|PUBLISHED\|REMOVED&type=&cursor=` | Oturum |
| Resmî duyuru yönetimi | `GET /me/contents?scope=OFFICIAL` | `ADMIN` |
| Yeni taslak / düzenle / sil | `POST /contents`, `PATCH /contents/{id}`, `DELETE /contents/{id}` | Sahibi; duyuruda her `ADMIN` |
| Yayımla | `POST /contents/{id}/publish` | Sahibi; duyuruda her `ADMIN` |
| Çeviri | `PUT/DELETE /contents/{id}/translations/{tr\|en}` | Aynı |
| Kategori, kaynak | `PUT /contents/{id}/categories`, `.../sources` (tam değiştirme) | Aynı |
| Görsel ekle / sil | `POST /contents/{id}/images` (`file`, isteğe bağlı `altTr`, `altEn`), `DELETE .../images/{imageId}` | Aynı |
| Oyun bağla / kaldır | `PUT/DELETE /contents/{id}/game` | Aynı |
| Etkinlik bağla / kaldır | `PUT/DELETE /contents/{id}/event` | `ADMIN`, yalnız duyuru |
| Kampanya | `PUT/DELETE /contents/{id}/campaign` | `ADMIN` |
| Öne çıkar | `PUT/DELETE /contents/{id}/featured` | `ADMIN` |
| Moderasyon geçmişi | `GET /moderation/contents/{id}/actions` | `MODERATOR`, `ADMIN` |

Tablodaki yolların öneki `/api/v1/content`'tir.

**“Yönetici başkasının haberini yönetemez”:** `type` duyuru değilse ve `authorId` oturum sahibi değilse düzenleme, silme ve yayın düğmeleri `ADMIN`'e de gösterilmez.

## 3. Taslak ve yayın akışı

- Taslakta yalnız başlık zorunludur. Yayın için her dilde başlık ≥ 5, gövde ≥ 30 karakter gerekir.
- Sınırlar: saatte 10 yeni içerik (`CONTENT_CREATOR` 30), 20 etkin taslak (50); içerikte 6 görsel, 5 kategori, 3 kaynak.
- Aynı yazarın aynı türde aynı metni `409` alır. Eşzamanlı düzenlemede `409`: sayfa yeniden yüklenir.
- Yayımlanmış içerik düzenlenebilir; kuralı bozan düzenleme `422` alır ve yayındaki metin değişmez.
- Kaldırılmış içerik düzenlenemez. “Kendi içeriklerim”de `removalReason` gösterilir; karar veren gösterilmez.
- **Kullanım hakkı uyarısı** (CONT-16, `web-rules.md`): görsel yükleme ekranında telif uyarısı, haberde kaynak alanı gösterilir. Sunucu hak denetimi yapmaz.
- Alternatif metin yalnız yüklerken verilir; değiştirmek için görsel silinip yeniden yüklenir. Boşsa arayüz görseli dekoratif saymamalı, başlığa dayalı bir metin üretmelidir.

## 4. Yazar adı

Content yazar için yalnız `authorId` döndürür. Ad ve avatar User Service'tedir.

| Ekran | İzleyici | Çağrı |
| --- | --- | --- |
| Detay | Misafir ve üye | `GET /api/v1/user/profiles/{authorId}` |
| Liste | Üye | `POST /api/v1/user/profiles/batch`: sayfadaki **benzersiz** kimlikler, tek istek, en çok 50; CSRF gerekir |
| Liste | Misafir | **Bugün toplu uç yok** (`401`). Talep: `docs/service-docs/docs-content/user-service/talep/req-01.md` |

Misafir listesinde kart başına tekil istek atılmaz (`web-rules.md` toplu okuma kuralı). Toplu uç gelene kadar nötr yer tutucu gösterilir; bu sürede “misafir listede yazar adını görür” kararı karşılanmış sayılmaz.

Gösterilecek ad `displayName`, yoksa `username`. İki uç da e-posta döndürmez.

| Durum | Arayüz |
| --- | --- |
| Tekil uç `404` ya da kimlik toplu yanıtta yok | Nötr anonim etiket (ör. “LTZ kullanıcısı”). Yasaklı, silinmeyi bekleyen, engelli ve profilsiz hesap ayırt edilemez |
| User `429`, `5xx`, zaman aşımı | İçerik gösterilir, ad yerine yer tutucu |
| `authorId` ya da `actorId` = `00000000-0000-0000-0000-000000000000` | “Silinmiş hesap”; User'a **gönderilmez** |

Ad kalıcı önbelleğe alınmaz. Hesap kalıcı silinince yazdığı içerik de silinir (bugünkü kural).

## 5. Oyun kartı

Benzersiz `gameId` değerleri tek istekte `POST /api/v1/game/games/batch` (≤ 50, anonim, `application/json`). `unavailable` içindeki oyun için kart gösterilmez; içerik gösterilir.

## 6. Resmî duyuru ve etkinlik duyurusu

- `type=ANNOUNCEMENT` kullanıcı haberlerinden görsel olarak ayrılır.
- Etkinlik duyurusu sırası: duyuru taslağı → `categories` `["EVENT"]` → `PUT .../event` `{ "eventId": "UUID" }` → isteğe bağlı oyun ve kaynak → yayımla.
- Bağlama hataları: `422` “etkinlik yok, iptal ya da bitmiş”; `503` “etkinlik servisi doğrulanamadı”.
- Etkinlik sayfasında duyurular: `GET /contents?eventId={id}` (misafire açık).
- **Güncel etkinlik durumu** duyuruda yoktur. Oturumlu kullanıcı için `GET /api/v1/event/events/{eventId}` okunur: `status=CANCELLED` ise “Etkinlik iptal edildi”, `COMPLETED` ya da `endsAt` geçmişse “Etkinlik sona erdi” bandı gösterilir. `404` ya da hata: bant gösterilmez. Misafir bu ucu okuyamaz (`401`); misafire “güncel durum için giriş yapın” notu gösterilebilir. Duyuru kendiliğinden güncellenmez ya da kaldırılmaz.
- Liste ekranında her kart için Event'e ayrı istek atılmaz; bant detay ekranındadır.

## 7. Kampanya

`campaign` doluysa `status` rozeti: `UPCOMING` “Yakında”, `ACTIVE` “Geçerli” (bitiş tarihiyle), `EXPIRED` “Süresi doldu”. Durum yanıt anınındır. Liste: `?category=CAMPAIGN&campaignStatus=ACTIVE`. Fiyat alanı yoktur. `CAMPAIGN` kategorisi kategori seçicisinde gösterilmez; kampanya formundan yönetilir (en çok 5 kategoriye sayılır).

## 8. Backend'de olmayanlar

Kullanıcının içerik raporlaması, bildirimler ve moderasyon ekranının karar düğmeleri (admin-service ve notification-service aşaması); başka kullanıcının yayımlanmış içeriklerini yazar kimliğiyle listeleme; alternatif metni sonradan düzenleme; denetim kaydını okuma.
