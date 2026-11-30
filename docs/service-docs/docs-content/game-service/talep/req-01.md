# Game Talebi 01 — GAME-26 katılımcı sözleşmesi: teyit, düzeltme ve content envanteri

> Tarih: 2026-11-29 · Gönderen: Nisa (content-service) → `game-service` / GAME-26 koordinatörü (**Hamza**)
> Durum: **AÇIK.** Kod istenmiyor; karar ve belge güncellemesi isteniyor.
> İlgili: `docs/service-docs/docs-Game Service/GAME-26-Servis-Sahipleri-Entegrasyon-Sozlesmesi.md` (7 Kasım), `docs/decisions/0002-oyun-dis-kimlik-duzeltme.md`.
> Doğrulama tabanı: `main` `13d826f6` (migration taraması) ve `feature/content-service`.

## İhtiyaç ve gerekçe

**İhtiyaç:** content-service'in GAME-26 katılımcısı olarak bir şey yazıp yazmayacağının ve hangi sürümü yazacağının netleşmesi.
**Gerekçe:** sözleşme kendi metnine göre **ÖNERİ / PLANNED** ve servis sahiplerinin incelemesini bekliyor; 0002 kaydı TASLAK; asıl GAME-26 kapalı. Content kabul edilmemiş bir protokolü uygulamıyor. Bu bir ret değildir. GAME-26 bir CONT görevi değildir.

## 1. Mevcut Game sözleşmesi: content için eksik yok

content-service Game'den yalnız `POST /api/v1/game/games/batch` ucunu kullanır (oyun bağlarken). ACTIVE oyunlar (yetişkin ve mağazadan kaldırılmış olanlar dahil) döner; arşivlenen ve olmayan kimlik `unavailable` olur. Gerçek servislerle doğrulandı: bağlama `200`, olmayan/arşivli oyun `422`, Game kapalıyken `503`. **CONT görevleri için Game'den yeni uç ya da alan istenmiyor.** Auth'ta tanımlı `content-service → game-service` `game-identity:decision:read` iznini content bugün kullanmıyor; Game'de karar sorgusu ucu da yok.

## 2. Taslakta düzeltilmesi gerekenler

**2.1 Katılımcı envanteri güncel değil.** §3 “Event, LFP, Hardware ve Recommendation için kalıcı `gameId` ilişkisi bulunmadı” diyor. `main`'deki migration'larda bugün:

| Servis | Migration (eklenme tarihi) | Sahip |
| --- | --- | --- |
| event-service | `V114__add_event_game_link.sql` → `events.game_id` (2026-11-09) | Nisa |
| lfp-service | `V141__create_lfp_listings.sql` → `game_id NOT NULL` (2026-11-13) | Umut |
| recommendation-service | `V12__create_personal_recommendation_history.sql` → `game_id NOT NULL` (2026-11-15) | Alper |

Üçü de taslaktan sonra eklendi. Tarama yalnız migration'lardaki `game_id` sütun adına bakar; JSON alanları ve başka adlar sahiplerince ayrıca doğrulanmalı. Hardware için böyle bir sütun bulunmadı.

**2.2 Performance katılmayacağını bildirdi** (`docs/service-docs/docs-performance/decisions/game-26-participant-decision.md`, 2026-11-18). Taslak onu hâlâ beş katılımcıdan biri sayıyor; taslağın “eksik katılımcı 0 referans sayılmaz” kuralıyla birlikte gerçek taşıma/ayırma bu haliyle açılamaz.

## 3. Content envanteri (taslak §9, 1–3. sorular)

1. **Kalıcı ilişki:** yalnız `contents.game_id` (V104, isteğe bağlı). Taslak, yayımlanmış, kaldırılmış, arşivlenmiş ve silme işaretli (`deleted_at`) satırlar `game_id`'yi korur; taslak §4'e göre hepsi sayılır. Oyun verisi önbelleği, bekleyen iş, kuyruk ve outbox yoktur; `inbox_events` oyun kimliği tutmaz.
2. **Referans oluşturan yollar:** yalnız `PUT /api/v1/content/contents/{contentId}/game` (`ContentMetadataController.linkGame` → `ContentMetadataService.linkGame`). Oluşturma ve düzenleme istekleri `gameId` kabul etmez; yayımlama, moderasyonla kaldırma ve geri alma `game_id`'yi değiştirmez. Referansı azaltan yollar: bağ kaldırma ve hesap silmenin kalıcı silmesi (içerik silme işareti satırı ve `game_id`'yi korur).
3. **Ortak DB kilidi:** **yok.** Bugün Game doğrulaması transaction dışında yapılır, ardından bağ kısa bir yazmayla kaydedilir (iyimser sürüm kilidi). Taslak §2'nin istediği güvence için guard satırı ya da transaction kapsamlı advisory kilit gerekir.

4–7. sorular (uçlar, testler, migration, ortak kabul sürümü): **uygulanmadı.** Content aralığında yalnız **V110** boştur ve ertelenen bildirim gönderimi için ayrılmıştır; katılımcı uçları yazılacaksa yeni numara aralığı ekip kararı gerektirir.

2026-11-30 güncellemesi: resmî duyuruyu artık her yönetici yönetebildiği için `PUT .../game` yolunu yazar dışındaki yönetici de kullanabilir; yol ve sütun aynıdır. Etkinlik bağlantısı (`contents.event_id`) oyun referansı eklemez.

## 4. İstenen cevap

1. Genişletme **devam edecek mi?** Edecekse hangi öncelikle; etmeyecekse content için “uygulanmayacak” kaydı.
2. Devam edecekse güncel sözleşme sürümü: §2.1 envanteri, Performance kararı, sürüm numarası (`contractVersion`) ve durumun ÖNERİ'den kabul edilmişe geçme koşulu.
3. Game koordinatörünün ve `GET /internal/v1/game-identity/operations/{operationId}/decision` ucunun teslim sırası: katılımcılar neye karşı ortak kabul yapacak?
4. Hesap silme ile açık operasyon etkileşimi (§8): content'in silmesi engelli oyundaki satırları da silebilmeli mi? Önerimiz evet; silme yalnız referans azaltır ve Auth'un 5 saniyelik silme görevi bekletilmemelidir.

İstek/yanıt biçimi için ek öneri yoktur; taslak §5'teki uçlar kabul edilirse aynen uygulanır.

## 5. Güvenlik

Yeni iç uçlar Gateway'e açılmamalı; yalnız `svc+jwt`, doğru `aud`, `sub=svc:game-service` ve `game-identity:*` kapsamıyla çalışmalı (taslak §7). Gerekli Auth çiftlerinin son hali koordinatör teslimiyle birlikte Kerem'le netleşir.

## 6. Kabul kriterleri

1. “Devam / durduruldu” kararı yazılı.
2. Devam ise: envanter ve katılımcı listesi güncellenmiş, belge durumu ve sürümü belirtilmiş, koordinatör teslim planı yazılmış.
3. Content ancak 2 sağlandıktan sonra kendi uçlarını, guard'ını ve migration'ını yazar. Mevcut `409 FOREIGN_REFERENCE_SAFETY_UNVERIFIED` koruması bu süre boyunca kalır.
