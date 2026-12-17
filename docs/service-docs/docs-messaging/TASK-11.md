# Messaging Service — Sohbet arayüzü eksikleri ve mesaj bildirimleri (TASK-11)

> Tarih: 2026-12-15 · Sorumlu: Umut · Servisler: `messaging-service`, `notification-service` (ortak, ekip onaylı), web · Dal: `feature/messaging-service`

## 1. Sonuç

| İş | Durum |
| --- | --- |
| Sohbet listesi ve arama, sohbet/mesaj sabitleme, sessize alma, sohbet silme, medya, sohbette arama | DONE |
| Sesli mesaj kaydı ve oynatıcı, görsel ekleme düzeltmeleri, GIF | DONE |
| Ayrıntılar paneli ve küçük sohbet penceresi | DONE |
| Hiç yazılmamış birebir sohbetlerin geçmişte görünmemesi | DÜZELTİLDİ |
| Mesaj bildirimleri (MSG-16): bildirim servisi ve zil | DONE |
| Bildirim sesi ve tarayıcı bildirimi | DONE (yalnız birim testli) |
| Sohbetten engelleme, grup adını değiştirme | DONE |
| Çevrimiçi durumu ve "yazıyor…" | DONE |

## 2. Değişiklikler

- **Messaging:** V139 (sabitler), V140 (sessize alma, sohbet silme). Yeni uçlar `docs/api.md` MESSAGING bölümünde. Outbox varsayılan hedefi artık `notification`.
- **Notification:** V151; bildirim listesi, okunmamış sayısı, okundu işaretleme, `POST /internal/events` (yalnız `MessageSent`), hesap silme, 30 günlük temizlik. Tablolar `docs/database.md` §3.17 ile uyumlu.
- **Auth:** yalnız `application.properties`; `messaging-service` → `notification-service` `events:ingest` izni.
- **Web:** `features/messaging`, `features/notification` (yeni).
- **Ortak dosyalar:** `security-headers.ts`, iki grup layout'u, kenar çubuğu ve navigasyon, `navbar.tsx`, `notification-menu.tsx`, bildirim context'i, ikonlar, `tr.json`, `en.json`, `docs/database.md`, `docs/architecture.md`.

## 3. Doğrulama

| Kontrol | Sonuç |
| --- | --- |
| `pre-push full dev` | NOT SAFE: yalnız `recommendation-service` (bu işte değişmedi) yerelde onaylı Python 3.14.10 bulunmadığı için FAIL (132 testin 26'sı); diğer modüller derlendi ve testleri geçti; gizli bilgi taraması, Docker ayarı, HTTP sağlık PASS |
| Servis bazlı `pre-push` (`messaging`, `notification`, `auth`) | PASS: 456 / 15 / 713 test; değişen satır kapsamı messaging %99,2, notification %90,7; yeni lint ihlali yok |
| `npm run lint`, `npm run typecheck`, `npm run build` | PASS |
| `npm run test:coverage` (tümü) | 2433 PASS, 1 atlandı |
| `node pre-push/ci/node-tests.mjs` | 298 PASS |
| Gerçek yığın, iki tarayıcı oturumu | Bildirim zili, engelle / engeli kaldır, grup adı, çevrimiçi, "yazıyor…" (birebir ve grup): PASS |
| SonarQube | ÇALIŞTIRILMADI |

## 3.1 Sonradan eklenenler (ilk commit'ten sonra)

- Arkadaşlık isteği ve kabul bildirimleri (SOC-13): `notification-service` V152, `social-service` `NotificationEventPublisher`, `auth-service` `social-service` → `notification-service` `events:ingest` izni.
- "Üye Ekle" ve "Grup oluştur" pencereleri: ortak kişi listesi, adla arama, grup formunda alan hataları.
- Arkadaşlar ekranında çevrimiçi / çevrimdışı (yalnız arkadaşlara; `GET /api/v1/messaging/presence`, social `POST /internal/v1/friends/check`); çevrimiçi arkadaşlar listenin başında.
- Bunlardan sonra `pre-push` henüz koşulmadı. Servis `verify`: social 260, messaging 461 test PASS; arayüz 2410 test PASS.

## 4. Açık noktalar

1. Çevrimiçi durumu bellekte ve örnek başınadır; birden çok `messaging-service` örneğinde eksik görünebilir.
2. Bildirim sesi ve tarayıcı bildirimi elle denenmedi.
3. `notification-service` yalnız `MessageSent` alır; başka olaylar 422 döner. Tür bazlı bildirim tercihi yoktur (sohbet sessize alma mesajları kapsar).
4. Messaging migration aralığı (V131–V140) doldu; yeni migration için ekip kararı gerekir.
5. GIF arama `GIPHY_API_KEY` ister.
