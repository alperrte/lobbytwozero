# CONT-19 — content-service entegrasyon kararları

> Tarih: 2026-11-29 · Karar sahibi: Nisa (content-service ve event-service) · Durum: **kabul edildi**
> Bu belge `docs/decisions/` altındaki ADR'lerin yerine geçmez; content'e özgü kararların kaydıdır.
> Hiçbir gereksinim maddesi silinmedi ya da değiştirilmedi. Ertelenen işler açık kalır.

Karşılaştırılan kaynaklar: `LTZ_Servis_Icerikleri_Nisa.md`, `LTZ_Servis_Icerikleri_Kerem.md`, gereksinim dokümanı (FR-AUTH-07, FR-ADM-02/05, FR-NOT-07, FR-CONT-*), `docs/SECURITY.md`, `docs/architecture.md`, `docs/web-rules.md`, `docs-auth/servis-sozlesmeleri.md`, `docs-user/decisions/kararlar.md`. Aşağıdaki dört kararla **çelişen onaylı karar ya da zorunlu gereksinim bulunmadı.**

## K1 — Yazarın herkese açık adı gösterilir

**Karar:** Haber listesi ve detayında yazarın herkese açık görünen adı gösterilir; habere erişebilen misafir de görür. E-posta gibi özel bilgi açılmaz. Silinen hesap anonim gösterilir.

**Uyum:** User kararı K5 misafirin ad, avatar ve kapağı görmesine izin verir. K6 gereği yasaklı ve devre dışı hesabın profili `404`'tür; bu hesapların haberinde ad yerine anonim gösterim çıkar.

**Uygulama biçimi — adlar arayüzde birleştirilir, content-service User'ı çağırmaz.** Gerekçe:

- Projedeki mevcut desen budur: community, messaging, review, social, recommendation ve user arayüzleri adı istemcide `profiles/batch` ile alır; hiçbir Java servisi yanıtına başkasının adını eklemez.
- Sunucuda birleştirme bugünkü User uçlarıyla temiz yapılamaz: toplu uç kullanıcı token'ı ister (misafirde token yok); anonim uç tekildir ve akış sayfası için en çok 50 ayrı çağrı gerektirir (`docs/architecture.md` §6.1: N+1 yerine toplu okuma).
- Content'in herkese açık akışı User'ın erişilebilirliğine bağlanmaz; content kişi adı saklamaz, böylece silinen hesabın adı content'te kalmaz.

**Content tarafında gereken ve sağlanan:** liste kartı ve detay misafire de `authorId` verir; başka kişi alanı yoktur; akış `limit` üst sınırı (50) User toplu ucunun sınırıyla aynıdır. `ContentProductDecisionsHttpIntegrationTest` bu alan kümesini sabitler. Arayüz kuralları: `LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md` §2.

**Açık kalan:** misafir **listesinde** ad için User'da anonim toplu okuma yoktur (`user-service/talep/req-01.md`, Kerem). Arayüz ayrıca henüz yazılmadı. Karar bu iki iş bitmeden karşılanmış sayılmaz.

**“Silinen hesap anonim” ve silme kuralı:** Onaylı politika (`LTZ-NIS-CONT-AUTH-01`) kalıcı silmede yazarın **tüm içeriğini siler**; K2 mevcut silme kurallarını korur. Bu yüzden kalıcı silmeden sonra gösterilecek haber kalmaz. Anonim gösterim (a) silme bekleme süresinde (içerik yayında, User profili gizler), (b) başkasının içeriğindeki anonimleştirilmiş moderasyon referanslarında uygulanır. Silinen hesabın haberlerinin anonim olarak **yayında tutulması** istenirse bu, `LTZ-NIS-CONT-AUTH-01` politikasının ve hesap silme ucunun değişmesi demektir ve ayrı bir karar gerekir.

## K2 — Yasaklama haberleri kendiliğinden kaldırmaz

**Karar:** Kullanıcının yasaklanması mevcut haberlerini kaldırmaz. İçerik kaldırma ayrı bir moderasyon kararıdır. Hesap silme kuralları korunur.

**Uyum:** FR-AUTH-07 ve AUTH-12 kısıtlı hesabın **korumalı işlemlerini** engellemeyi ister; mevcut içeriğin kaldırılmasını istemez. FR-ADM-02 yasaklamayı gerekçe ve audit kaydıyla ister. `docs/architecture.md` §6.3'te `AccountStatusChanged` tüketicileri arasında content yoktur. CONT-10 kaldırmayı gerekçeli moderatör işlemi olarak tanımlar.

**Content tarafı:** davranış zaten böyledir; kod değişmedi. `AccountStatusChanged` gelirse `IGNORED` döner. Yasaklı kullanıcının yeni yazma yapması Auth'un oturum iptaliyle engellenir; content'te gecikme en fazla access token ömrü kadardır (`docs-auth/servis-sozlesmeleri.md` §2 #8).

**Sonuç:** yasaklı yazarın haberi yayında kalır ve adı anonim görünür (User K6).

## K3 — Etkinlik duyurusu bu aşamada elle oluşturulur

> **2026-11-30 güncellemesi:** duyuru yine elle açılır, ancak artık etkinliğe **bağlanır** ([tamamlama kararı 5](CONT-tamamlama-kararlari-2026-11-30.md)). Aşağıdaki “yeni kod yoktur” ve “EVT-24 açık kalır” ifadeleri o tarihten önceki durumdur. Otomatik Event → Content akışı hâlâ ertelenmiştir.

**Karar:** Etkinlik duyurusunu yönetici elle oluşturur. Otomatik Event → Content bağlantısı sonraya bırakılır.

**Uygulama:** mevcut uçlar yeterlidir: `ADMIN` `ANNOUNCEMENT` oluşturur, `EVENT` kategorisi atar, yayımlar (arayüz sözleşmesi §4). Yeni kod, tablo ve `eventId` alanı yoktur. Resmî duyuru yetkisi değişmedi (CONT-04).

**Gereksinimlere etkisi:**

| Madde | Bu aşamadaki durum |
| --- | --- |
| CONT-19 (“gerektiğinde event-service”) | Content'in hiçbir görevi Event verisi istemediği için bu aşamada Content ↔ Event bağlantısı kurulmaz. Otomatik akış istenirse o zaman sözleşme gerekir |
| EVT-22 (Content Service ve Notification Service üzerinden duyuru) | **Tamamlanmadı.** Content üzerinden yalnız elle duyuru mümkündür: etkinlik kaydıyla bağ, değişiklik/iptal eşitlemesi ve organizatörün (`MODERATOR`) kendi duyurusunu açması yoktur. Notification yarısı hiç yoktur |
| EVT-24 (`content-service` ile sözleşme bazlı entegrasyon) | **Açık kalır.** Elle duyuru servisler arası entegrasyon değildir |

**Bilinen sınırlar:** duyuruyu yalnız oluşturan yönetici düzenleyip silebilir; o hesabın silinmesi duyuruyu da siler (mevcut silme kuralı).

## K4 — Duyuru bildirimi hedef kitlesi Notification aşamasında

**Karar:** Resmî duyuru bildiriminin hedef kitlesi Notification aşamasında kararlaştırılır. Resmî duyuru yayımlama yetkisi (`ADMIN`) korunur.

**Uyum:** FR-NOT-07 ertelenir, kaldırılmaz. content bildirim olayı üretmez (`notification-service/talep/req-02.md`, ortak servis aşaması).

## GAME-26 hakkında tutum

`GAME-26-Servis-Sahipleri-Entegrasyon-Sozlesmesi.md` kendi metnine göre **ÖNERİ / PLANNED** durumundadır ve servis sahiplerinin incelemesini bekler; asıl GAME-26 5 Kasım kapsamıyla kapalıdır; `docs/decisions/0002-oyun-dis-kimlik-duzeltme.md` TASLAK'tır. Performance sahibi katılmama kararı almıştır. Kabul edilmiş bir katılımcı sözleşmesi olmadığından content-service **uygulamaz**; bu bir ret değildir. İstenen teyit ve content envanteri: `game-service/talep/req-01.md`.
