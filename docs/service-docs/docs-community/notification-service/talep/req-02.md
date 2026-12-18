# Notification Talebi 02 — Gönderi oyu ve yorum bildirimleri (`PostLiked`, `PostDownvoted`, `CommentCreated`) ve yoruma derin bağlantı

> Tarih: 2026-12-18 · Gönderen: Nisa (community-service) → `notification-service`
> Sorumlu geliştirici: Notification ortak servistir (`AGENTS.md` §1). Ekip kararıyla Community entegrasyonu Nisa tarafından yapıldı (2026-12-18); Umut'un messaging/social ve Event bildirimlerine dokunulmadı.
> Durum: **UYGULANDI (2026-12-18).** Notification alıcısı, V154 migration'ı, kullanıcı API'sindeki `community` alanı ve frontend eşlemeleri eklendi; DEV'de uçtan uca doğrulandı. Gerçekleşen sözleşme §0'dadır; §2–§5 talep anındaki durumu ve öneriyi kayıt için korur.
> Önceki talep: `req-01.md` (2026-11-07; `CommentCreated`, `PostLiked`, `PostReposted` zarfı ve alıcı kuralları). Bu talep onu **günceller**: yeni `PostDownvoted` olayı, bildirim türleri ve derin bağlantı için gereken alanlar.
> Community gereksinimleri: **COM-18** (topluluk bildirimleri).

## 0. Uygulama sonucu (2026-12-18)

Gerçekleşen sözleşme (asıl kaynak: `docs/api.md` NOTIFICATION → "Olay alımı" ve "Bildirimleri listele"):

| Konu | Talep (§4) | Uygulanan |
| --- | --- | --- |
| Kabul edilen olaylar | `PostLiked`, `PostDownvoted`, `CommentCreated` | Aynı; `PostReposted` de alınır, işlenmiş sayılır, **bildirim üretmez** (204) |
| Bilinmeyen Community olayı | `200 IGNORED` önerildi | **`422 UNSUPPORTED_EVENT`** — Notification'ın diğer üreticilerdeki mevcut davranışı korundu; Community yalnız tanımlı dört olayı gönderir |
| Başarılı yanıt | 200 | **204** (mevcut sözleşme) |
| Türler | `POST_UPVOTED`, `POST_DOWNVOTED`, `POST_COMMENTED` (+ isteğe bağlı `COMMENT_REPLIED`) | İlk üçü; ayrı `COMMENT_REPLIED` türü yerine `community.reply = true` bayrağı. Migration **V154** |
| Hedef | `target_type = POST`, `subjectId = postId` | Aynı |
| Derin bağlantı alanı | `community: {postId, commentId}` | `community: {postId, commentId?, reply?}`; boş alan yazılmaz |
| Aşağı oyda aktör | Gösterilmesin | Kullanıcı API'sinde `actorId: null`; DB'de yalnız tekilleştirme ve hesap silme için tutulur |
| Gruplama | Notification kararı | Gönderi + tür başına okunmamış **tek** satır, `count` artar; oyda aynı kişinin tekrarı sayılmaz (yukarı → aşağı → yukarı seli tek satırda kalır) |
| Yanıt alıcısı | — | Community yüküne `parentAuthorId` eklendi (ek alan); alıcı üst yorumun yazarıysa `reply = true` |
| Doğrulama | — | `postId`/`commentId` ≠ `aggregateId`, 0 ya da 2'den çok alıcı, `isReply` boolean değil → 400 `INVALID_EVENT` (inbox'a yazılmaz, üreticide yeniden denenir) |
| Silinmiş hesap | Bildirim üretme | Aktör silinmişse olay işlenir ama bildirim yok; silinen hesabın bildirimleri de silinir |

Community tarafı ek düzeltmeler: `PostDownvoted` outbox yönlendirmesi eklendi (önceden yönlendirilemiyor ve FAILED oluyordu); relay varsayılan açıldı (`ltz.outbox.relay.enabled=true`).

Frontend: `notification.types.ts` (`CommunityNotificationType`, `community`, `actorId: string | null`), `notification-presenter.ts` (`communityTarget`), `notification-provider.tsx` (metin ve yönlendirme), `tr.json`/`en.json` (`postUpvoted`, `postDownvoted`, `postCommented`, `commentReplied`). Tıklama: oy → `/topluluk/gonderi/{postId}`, yorum → `…?comment={commentId}`.

Doğrulama: `CommunityNotificationTest` (15 entegrasyon testi) + modül `clean verify` (44 test, Checkstyle/PMD 0); frontend birim testleri; DEV uçtan uca (gerçek Gateway → Community outbox → Notification) 24/24 kontrol PASS; zilden yanıt bildirimine tıklama Playwright ile doğrulandı (gönderi açıldı, yorum vurgulandı). Etkinlik iptal bildirimi regresyon olarak tekrar doğrulandı.

§6 kabul kriterleri: 1–4 karşılandı. 5'in ilk yarısı karşılandı (Community olayları 422 almaz); ikinci yarısı yukarıdaki karar gereği farklıdır (tanınmayan olay 422).

## 1. İhtiyaç

Gönderi sahibi şu durumlarda uygulama içinde bilgilendirilmelidir:

| Durum | Community olayı | Önerilen bildirim türü | Bildirimin açtığı yer |
| --- | --- | --- | --- |
| Gönderisine yukarı oy (beğeni) | `PostLiked` | `POST_UPVOTED` | `/community/posts/{postId}` |
| Gönderisine aşağı oy | `PostDownvoted` (**yeni**) | `POST_DOWNVOTED` | `/community/posts/{postId}` |
| Gönderisine yorum ya da yorumuna yanıt | `CommentCreated` | `POST_COMMENTED` (yanıtta `COMMENT_REPLIED` de olabilir) | `/community/posts/{postId}?comment={commentId}` |

Kendine bildirim yoktur, başarısız ya da geri alınan işlem bildirim üretmez, aynı işlem iki bildirim üretmez (ayrıntı §3).

## 2. Talep anındaki durum (2026-12-18, uygulama öncesi)

- `InternalEventController` yalnız `messaging-service`, `social-service` ve `event-service` üreticilerini kabul eder. Community olayları **`422 UNSUPPORTED_EVENT`** ile reddedilir.
- `notifications.type` CHECK'i (V153) `MESSAGE`, `FRIEND_REQUEST`, `FRIEND_REQUEST_ACCEPTED`, `EVENT_*` değerleriyle sınırlıdır; `target_type` `CONVERSATION | USER | EVENT`'tir.
- Kullanıcı API'si bildirimi tek bir `subjectId` ile döner. Yorum bildiriminden yoruma gitmek için **hem `postId` hem `commentId`** gerekir; tek kimlik yetmez.
- Community relay'i varsayılan kapalıdır (`ltz.outbox.relay.enabled=false`). Alıcı hazır olmadan açılırsa olaylar `422` ile 10 denemede `FAILED` olur; bu nedenle açılmamıştır.

## 3. Community'nin ürettiği olaylar (uygulanmış)

Zarf `req-01.md` §3 ile aynıdır (`eventId`, `eventType`, `eventVersion = 1`, `occurredAt`, `producer = community-service`, `aggregateId`, `payload`). Yükler yalnız kimlik taşır; içerik metni ve görünen ad yoktur.

| Olay | `aggregateId` | `payload` | Ne zaman üretilir |
| --- | --- | --- | --- |
| `PostLiked` | gönderi | `postId`, `actorId`, `recipientId` | Yukarı oy **yeni eklendiğinde** ya da aşağı oy yukarıya **çevrildiğinde** |
| `PostDownvoted` (**yeni**) | gönderi | `postId`, `actorId`, `recipientId` | Aşağı oy **yeni eklendiğinde** ya da yukarı oy aşağıya **çevrildiğinde** |
| `CommentCreated` | yorum | `commentId`, `postId`, `parentCommentId` (yanıt değilse `null`), `actorId`, `recipientIds[]` (1–2), `isReply` | Yorum ya da yanıt yazıldığında; alıcılar gönderi sahibi ve yanıtsa üst yorumun yazarı |

Community tarafı garantileri (gerçek PostgreSQL testleriyle doğrulandı):

1. **Kendine bildirim yok:** `actorId == recipientId` ise olay hiç yazılmaz; `recipientIds` içinden yorumu yazan çıkarılır.
2. **Geri alınan işlem olay üretmez:** olay iş verisiyle aynı transaction'da outbox'a yazılır; transaction geri alınırsa olay da yoktur.
3. **Tekrar olay üretmez:** aynı oyun tekrar gönderilmesi, oy geri alma (`DELETE /vote`, `DELETE /like`) ve beğeni geri alma olay üretmez. Eşzamanlı oy değiştirmede her gerçek değişiklik için tek olay yazılır.
4. **Erişim:** etkileşim yalnız çağıranın görebildiği, herkese açık gönderide mümkündür; engelleme ilişkisi varsa işlem `404` ile reddedilir.

Not: Bir kullanıcı oyunu sık değiştirirse (yukarı → aşağı → yukarı) her değişiklik ayrı olaydır. Bildirim seli istenmiyorsa gruplama ya da aynı `(actorId, postId)` için son durumun gösterilmesi **Notification'ın kararıdır** (öneri §4.4).

## 4. İstenen değişiklikler (ÖNERİ)

### 4.1 Olay alımı

- `community-service` üreticisini `eventVersion = 1` için kabul et; bilinmeyen Community olayları (`PostReposted` dahil, karar verilene kadar) `req-01.md` §3 kural 3 gereği `200 IGNORED` dönsün, `422` değil.
- Tekilleştirme `eventId` (+ alıcı) ile; `actor_id NOT NULL` kısıtı Community olaylarında her zaman `actorId` ile dolar.
- Hesap silinmişse (`isErased(actor)`) bildirim üretme (mevcut messaging davranışıyla aynı).

### 4.2 Bildirim türleri ve hedef

Yeni migration (Notification aralığı V151–V160; numara Notification sahibince seçilir):

- `type`: `POST_UPVOTED`, `POST_DOWNVOTED`, `POST_COMMENTED` (isteğe göre `COMMENT_REPLIED`)
- `target_type`: `POST`
- `subjectId` = `postId`

### 4.3 Derin bağlantı için kullanıcı API'si

Yorum bildiriminde yoruma gidebilmek için yanıt şu alanı taşımalıdır (etkinlik bildirimindeki `event` alanının benzeri):

```json
{
  "type": "POST_COMMENTED",
  "subjectId": "postId",
  "community": { "postId": "UUID", "commentId": "UUID | null" }
}
```

Frontend bağlantıyı **kendisi kurar**; Notification URL üretmez ya da saklamaz:

- oy bildirimi → `/community/posts/{postId}`
- yorum bildirimi → `/community/posts/{postId}?comment={commentId}`

Community frontend'i bu bağlantıyı bugün destekler: gönderi detayı açılır, yorumlar açılır, hedef yorum `GET /api/v1/community/comments/{commentId}` ile okunur, yanıtsa üst yorum zinciri açılır, hedefe kaydırılıp 4 sn vurgulanır. Yorum silinmişse "yorum silindi", gizli/erişilemez ise "yorum bulunamadı" uyarısı gösterilir; erişim Community'nin kurallarıyla denetlenir (bildirim erişim izni vermez).

### 4.4 Gizlilik ve görünüm önerileri

- Bildirim metni içerik metni taşımaz; yalnız tür + aktör + bağlantı.
- **Aşağı oy bildiriminde aktörün kimliğini göstermeyin** (ör. "Gönderin aşağı oy aldı"). Aşağı oy verenin ifşası taciz riskini artırır. `actorId` yine de saklanabilir (tekilleştirme/silme için), ama kullanıcı API'sinde `POST_DOWNVOTED` için döndürülmemesi önerilir.
- Oy bildirimleri gönderi başına gruplanabilir ("Gönderin 5 yukarı oy aldı"); karar Notification'ındır.
- Engelleme sonrası bildirim bastırma (`UserBlocked`) `req-01.md` §3'teki gibi Notification'ın işidir.

### 4.5 Frontend (Notification sahibi ya da Nisa, karar sonrası)

`features/notification` yalnız `MESSAGE`, arkadaşlık ve `EVENT_*` türlerini tanır. Yeni türler eklendiğinde `notification.types.ts` ve sunum katmanına bu türler ve §4.3 bağlantıları eklenmelidir. Community, sözleşme kesinleşmeden tür eşlemesi **eklememiştir** (tahmine dayalı sözleşme yazılmadı).

## 5. Community'de bekleyen iş

- ~~Relay'i açmak ve uçtan uca doğrulamak~~ — yapıldı (2026-12-18): relay varsayılan açık, DEV'de doğrulandı.
- ~~Auth'ta `community-service → notification-service` çiftini doğrulamak~~ — yapıldı: DEV'de gerçek servis token'ıyla teslim edildi.

## 6. Kabul kriterleri

1. A kullanıcısı B'nin gönderisine yukarı oy verince B'ye tek `POST_UPVOTED` bildirimi oluşur; aynı oyun tekrarı ikinci bildirim üretmez.
2. A oyunu aşağıya çevirince B'ye `POST_DOWNVOTED` bildirimi oluşur ve bildirimde A'nın kimliği gösterilmez.
3. A kendi gönderisine oy verir ya da yorum yazarsa bildirim oluşmaz.
4. A, B'nin gönderisine yorum yazınca B'ye `POST_COMMENTED` oluşur; bildirime tıklanınca gönderi açılır ve yorum vurgulanır. Yorum sonradan silinmişse kullanıcı "yorum silindi" uyarısını görür.
5. Community olayı `422` ile reddedilmez; tanınmayan Community olayı `200 IGNORED` döner.
