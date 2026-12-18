# Karar: Kampanyalar kullanıcı gönderili forum (HW V2 §F)

V194 kampanya akışı, V195 görsel, V196 çift yönlü oy ve bağlantı önizlemesi 2026-11-30 tarihinde yerel Gateway üzerinden Playwright ile doğrulandı. Sorumlu Alper.

## Bağlam
Kampanyalar sayfası yalnız admin kataloğunu (`hardware_campaigns`) gösteriyordu; kullanıcı paylaşımı yoktu.

## Karar
- Yeni bounded context: `/api/v1/hardware/deal-posts`. Eski `/campaigns` uçları değişmedi.
- Upvote/downvote (V196): kullanıcı başına gönderi başına bir oy, yön değiştirilebilir ve geri alınabilir. Yanıtlar tek seviye.
- Sıralama NEW / POPULAR (son 7 gün, `(upvote − downvote)*2 + yorum`) / COMMENTED; hepsinde `createdAt DESC, id DESC`.
- Düz metin, yalnız https bağlantı. Kayıtlı bağlantı sunucu tarafından çağrılmaz; tek dış çağrı bağlantı önizlemesidir (aşağıda). Arayüzdeki "doğrulanmamış" etiketi kullanıcı isteğiyle kaldırıldı (2026-11-30).
- `authorId` principal'dan gelir. Gönderi yanıtlarında yalnız `mine` döner (gönderi yazarsızdır). Yorum yanıtları (BE-07) görünür yorumda `authorId` taşır; silinmiş yorumda `authorId` null'dır, böylece silinen yorum yazarını ele vermez. Sebep: arayüzün yorum yazarının adını/avatarını User servisinin herkese açık toplu ucundan (`POST /api/v1/user/profiles/batch`) çözebilmesi. `mine` ve silme yetkisi (yalnız sahibi) değişmedi.
- Sayaçlar atomik SQL ile güncellenir; yazar düzenlemesi oy/yorum yüzünden 409 almaz.
- Ayrı `hardware_deal_audit` tablosu (append-only); outbox yok.

## Paylaşım sayfası ve taslak

- Kampanya paylaşma popup değil tam sayfadır: `/hardware/campaigns/new` (TR: `/donanimlar/kampanyalar/yeni`). Breadcrumb: Donanımlar / Kampanyalar / Kampanya paylaş; Kampanyalar bağlantısı listeye döner. Detay ve düzenleme de tam sayfadır (`/hardware/campaigns/[dealId]`, `/hardware/campaigns/[dealId]/edit`); içerik için popup yoktur.
- Yarım kalan form tarayıcıda `localStorage` anahtarı `ltz.hardware.deal-draft.v1` altında 24 saat saklanır (500 ms debounce). Sunucuya gitmez, gizli veri içermez; yayınlama, "Taslağı sil" veya süre dolması silmeye yol açar. Bozuk/süresi dolmuş kayıt okunurken temizlenir.
- Taslak yalnız o tarayıcıda geçerlidir; cihazlar arası senkron yoktur (bilinçli, backend değişikliği gerektirmez).

## Görsel (V195)

- Gönderi başına isteğe bağlı tek görsel, `hardware_db` içinde `bytea`. Sunucu yeniden kodlar (EXIF atılır); yalnız JPEG/PNG, ≤ 2 MiB, ≤ 6000 px, ≤ 12 MP.
- `HardwareRequestBodyLimitFilter` genel gövde sınırı gerçek görsel yüklemelerini engelliyordu; yalnız görsel ucu için 2560 KiB sınırı tanımlandı.
- Gönderi kaydı başarılı olup görsel işlemi aksarsa kullanıcı görseli yeniden deneyebilir veya kayda dönebilir. Kayıtlı alanlar bu sırada kilitli kalır. Görsel okuması oturum süresi nedeniyle 401 alırsa ortak API istemcisi çerezi yenileyip isteği tekrarlar.

## Bağlantı önizlemesi (OpenGraph)

- Form, isteğe bağlı bağlantıdan başlık, açıklama ve görseli okur; yalnız boş alanları doldurur, kullanıcının yazdığını ezmez. Sunucuda saklanmaz.
- SSRF riski nedeniyle SECURITY.md §7'ye uygun izin listesi vardır (mağaza ve görsel sunucusu ayrı; `DealLinkAddressPolicy`). Yalnız https/443, genel IP, yönlendirme yok, süre ve boyut sınırlı.
- Listede olmayan mağazada önizleme gelmez, gönderi yine paylaşılabilir. Listeyi tüm sitelere açmak SECURITY.md değişikliği ve ekip kararı gerektirir.
- 2026-11-30 tarihinde Steam bağlantısı yerel Gateway üzerinden `OK` döndürdü. Diğer mağazalar botu engelleyebilir, yönlendirebilir veya yalnız WebP sunabilir.

## Ekip dışı/yorum gerektiren seçimler (Alper onayına sunuldu)
- Okuma da oturum ister. Kendi gönderine oy ve kendi içeriğini raporlama 400.
- 24 saatte 10 gönderi sınırı (429); aynı başlık aktif gönderi tekrarı 409; kök yorum başına 100 yanıt.
- Moderasyon uçları yok (`HIDDEN` ileriye dönük); raporlar `PENDING` kaydedilir.
- user-service engel/kitle politikası yok (yazar nötr gösterilir).
- Migration V194 kullanıcı onayıyla Hardware'e tahsis edildi. V195 (2026-11-29) ve V196 (2026-11-30) ayrıca onaylandı; V197+ tahsis edilmedi.
