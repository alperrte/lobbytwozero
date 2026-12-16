# Messaging Service — Gerçek yığın doğrulaması, menü rozeti ve görsel görüntüleyici (TASK-10)

> Tarih: 2026-12-14 · Sorumlu: Umut · Servis: `messaging-service` (+ web) · Dal: `feature/messaging-service`

## 1. Sonuç

| İş | Durum |
| --- | --- |
| Arayüzün gerçek DEV yığınıyla iki kullanıcıyla denenmesi (TASK-09 §6.1) | DONE |
| Kenar menüsünde toplam okunmamış rozeti (MSG-13, TASK-09 §6.3) | DONE |
| Sohbet açılınca son mesajın görünmemesi (görseller sonradan yüklenince) | DÜZELTİLDİ |
| Görselin ham dosya olarak yeni sekmede açılması | Uygulama içi tam ekran görüntüleyiciyle değiştirildi |

## 2. Değişiklikler

- **Yeni uç:** `GET /api/v1/messaging/unread-count` (`docs/api.md`). Sayım sohbet listesiyle aynı kuralları kullanır, 100'de durur.
- **Rozet:** `features/messaging` içinde `MessagesNavBadge`; grup layout'ları `AppShell`'e `navBadges` ile verir (`shared` katmanı özellik import etmez). İkinci bir canlı akış açmamak için 30 sn'de bir yoklar; Mesajlar sayfası sayıyı değiştirince hemen yeniler.
- **Kaydırma:** Görsel yüklenmeden yer kaplamadığı için sohbet son mesajın 400 px yukarısında kalıyordu; yüklenince, kullanıcı alttaysa en alta kaydırılır.
- **Görüntüleyici:** `image-viewer.tsx`; Esc, ✕ ve tıklama kapatır.
- **Ortak dosyalar:** `app-shell.tsx`, `sidebar.tsx`, `nav-item.tsx`, iki grup layout'u, `tr.json`, `en.json`.

## 3. Doğrulama

| Kontrol | Sonuç |
| --- | --- |
| Gerçek yığın, iki tarayıcı oturumu | Arkadaş ekleme, birebir ve grup, canlı teslim, okundu, yanıt, tepki, görsel, iletme, herkesten sil, sayfa yenileme, mobil genişlik, rozet, görüntüleyici: PASS |
| `backend.mjs --modules services/messaging-service` | 435 test PASS, değişen satır kapsamı %100, yeni Checkstyle/PMD ihlali yok; Trivy adımı yerelde çalışmadı |
| `npm run typecheck`, `npm run lint` | PASS |
| `npm run test` (tümü, görüntüleyiciden önce) | 2354 PASS, 1 atlandı |
| `vitest run src/features/messaging src/shared` (görüntüleyiciden sonra) | 579 PASS, 1 atlandı |
| `pre-push.cmd`, SonarQube | ÇALIŞTIRILMADI |

## 4. Açık noktalar

1. GIF arama DEV'de 503: `GIPHY_API_KEY` tanımlı değil (ayar, kod değil).
2. Sesli mesaj kaydı (MSG-21, opsiyonel) yok.
3. Mesaj bildirimleri (MSG-16) `notification-service`'i bekliyor.
4. Görüntüleyicide indirme düğmesi yok.
