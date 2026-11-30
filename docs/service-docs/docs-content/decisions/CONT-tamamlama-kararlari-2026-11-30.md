# content-service — tamamlama kararları

> Tarih: 2026-11-30 · Karar sahibi: Nisa (content-service ve event-service) · Durum: **kabul edildi** (karar 3 devrede değil)
> Önceki entegrasyon kararları: [CONT-19-entegrasyon-kararlari.md](CONT-19-entegrasyon-kararlari.md). Hiçbir gereksinim maddesi silinmedi.

| # | Karar | Uygulama |
| --- | --- | --- |
| 1 | Resmî duyuruyu ve taslaklarını **her `ADMIN`** görür ve yönetir; her işlem denetim kaydına yazılır | Uygulandı. Yazar alanı değişmez |
| 2 | Yönetici başkasının haber ya da kullanıcı içeriğini **doğrudan yönetemez**; kaldırma ve geri alma Admin aşamasında moderasyonla | Uygulandı (ek yetki yok) |
| 3 | Silinen yöneticinin yayımlanmış ve kaldırılmış duyuruları anonim saklanır; taslaklar ve silme işaretliler silinir | **Kod hazır, ayar kapalı.** Auth sahibi teyit edene kadar mevcut politika (hepsi silinir) uygulanır |
| 4 | “Kendi içeriklerim” listesi; yöneticiye resmî duyuru taslakları listesi | Uygulandı: `GET /api/v1/content/me/contents` |
| 5 | Etkinlik duyurusu elle açılır ve **etkinliğe bağlanır**; Event'in mevcut detay ucu, yöneticinin kendi token'ıyla | Uygulandı. Event kodu, Auth izni ve ENV değişmedi |
| 6 | Yalnız **kampanya içeriği** için: `CAMPAIGN` kategorisi, geçerlilik tarihleri, durum ve filtre; yalnız `ADMIN` | Uygulandı. Kullanıcıların diğer haber hakları aynen sürer |
| 7 | `pre-push backend` geçici veritabanıyla çalıştırılır; `full dev` ve Sonar'ı servis sahibi çalıştırır | Sonuçlar tamamlama tablosunda |

## Karar 3 — neden kapalı

Onaylı politika (`LTZ-NIS-CONT-AUTH-01`) yazarın bütün içeriğini siler. Silme rehberi §3 saklama istisnasının Auth sahibiyle birlikte kararlaştırılmasını ister. Bu yüzden `ltz.content.erasure.retain-official-announcements=false`. Teyit gelince tek satırlık değişiklik yapılır; açık davranış `AnnouncementRetentionHttpIntegrationTest` ile sınanır. Talep: [auth req-03](../auth-service/talep/req-03.md). Teyit gelmezse ayar kapalı kalır ve ilgili kod kaldırılabilir.

**Auth kuralı (2026-11-30'da canlı denemede görüldü):** `ADMIN` rolündeki hesap silinemez (`409 ADMIN_DELETION_FORBIDDEN`, `AccountDeletionService`). Başka bir yönetici rolü kaldırdıktan sonra 2FA'lı hesap silme destek talebiyle silinir. Yani karar 3'ün gerçek senaryosu **eski** yöneticinin hesabının silinmesidir. Content davranışı role değil yazar kimliğine ve içerik türüne baktığı için değişmez.

## Karar 5 — etkinlik sonradan iptal olursa ya da biterse

- Doğrulama **yalnız bağlama anındadır.** İptal, tamamlanma ya da süre dolması content'e bildirilmez; olay ve eşitleme yoktur.
- Duyuru yayında ve bağlantılı kalır; metni ve durumu değişmez. Taslağı yayımlarken etkinlik yeniden sorulmaz.
- Aynı bağlantıyı yinelemek etkisizdir. İptal edilmiş ya da bitmiş etkinliğe **yeni** bağlantı kurulamaz (`422`).
- Güncel durumu arayüz Event'ten okur. Event detayı oturum ister (KD-4); misafir duyuruyu görür, etkinliğin güncel durumunu göremez.
- Gerekirse bir yönetici duyuruyu düzenler, bağlantıyı kaldırır ya da duyuruyu siler.
- Event bugün süresi geçen etkinliğin durumunu değiştirmez (EVT-16 yazılmadı); content bu yüzden bitiş zamanını da denetler. Bugün bir etkinliği iptal eden tek akış organizatörün hesabının silinmesidir (EVT-15 yazılmadı).

**Gereksinimlere etkisi:** EVT-22'nin ve EVT-24'ün **content ayağı** sözleşme bazlı entegrasyonla karşılanır (yön: content → event; “etkinlik Content Service üzerinden duyurulabilir”). EVT-22'nin bildirim yarısı ve EVT-24'ün diğer entegrasyonları açıktır; EVT-22 ve EVT-24 tamamlanmış sayılmaz.

## Karar 6 — sınırlar

Kampanya = bitiş tarihi olan içerik; kategori ve tarihler tek uçtan yönetilir. Fiyat ya da indirim alanı yoktur: donanım kampanyaları HW-14 (hardware-service), oyun fiyatları GAME-24 (game-service) kapsamındadır. Süresi dolan içerik yayında kalır ve `EXPIRED` görünür. Kampanya haberi yazan yönetici rolünü kaybederse içeriği değiştiremez, silebilir; başka yönetici onun **haberini** yönetemez (karar 2), resmî duyuru türündeki kampanyayı yönetebilir.

## Karar gerektirmeyen tamamlamalar

| Eksik | Dayanak | Seçilen değer |
| --- | --- | --- |
| Yönetici denetim kaydı | NFR-SEC-06, FR-ADM-07, `database.md` §2.4 | `audit_logs`, veritabanında append-only |
| Yazma oran sınırları | `SECURITY.md` §12 | Görsel 30/saat, bağlama 20/dk, yönetici 120/dk, diğer 60/dk (kullanıcı başına; yapılandırılabilir) |
| Gövde sınırı | `SECURITY.md` §10 | 256 KiB (multipart: mevcut 2 MiB dosya sınırı) |
| Eşzamanlı oluşturmada kota aşımı | CONT-18; CONT-02 notlarında bilinen sınır | Yazar başına transaction kilidi |
| Fotoğraf yönünün kaybı | Yeniden kodlama EXIF'i atıyordu | Yön piksellere uygulanır; eşzamanlı işleme sınırı 2 |
| Görsel alternatif metni | CONT-02/`database.md`: sonraki faza bırakılmıştı | İsteğe bağlı `altTr`, `altEn` (yükleme sırasında) |

Yapılmayan, bilinen sınırlar: alternatif metin sonradan düzenlenemez; arama noktasız `ı` ile `I`'yı eşleştirmez ve mükerrer parmak izi bu farkı eşitlemez (önceden kabul edilmiş sınır); oran sayaçları tek örnek belleğindedir.
