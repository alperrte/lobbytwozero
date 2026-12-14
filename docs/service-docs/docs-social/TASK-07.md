# TASK-07 — Social eksiklerinin kapatılması

> Tarih: 2026-12-14 · Sorumlu: Umut · Servis: `social-service` (backend + `features/social`)

## 1. Yapılanlar
- **Önizleme verisi kaldırıldı:** çevrimiçi durumu, oynanan oyun, ortak arkadaş sayısı ve durum süzgeci artık yok (kaynakları yok). TASK-05'teki "sahte veriyle gösterilir" ürün kararının yerini alır.
- **Kullanıcı adıyla ekleme:** `GET /api/v1/user/search` + `POST /api/v1/social/friend-requests`.
- **Profili Gör:** herkese açık oyuncu profiline (`/players/[userId]`) bağlandı.
- **Gizlilik kartı:** `/profile/settings` sayfasına bağlandı.
- **Outbox:** relay yalnız alıcısı olan türleri alır; `FriendRequestSent/Accepted` artık `FAILED` olmaz.
- **Saklama:** `SENT` kayıtlar ve eskiyen bildirim olayları 7 gün sonra silinir.

## 2. Doğrulama
- Frontend: `typecheck`, `lint` temiz; 242 dosyada 2351 test geçti, 1 atlandı.
- Backend: `test-compile` başarılı.
- **Koşulmadı:** backend testleri (yeni `OutboxTargetsTest` dahil; Docker kapalı), pre-push, SonarQube, tarayıcıda deneme.

## 3. Açık noktalar
- SOC-13 bildirim teslimi: notification-service bekleniyor.
- Başkasının arkadaş listesi ekranı (SOC-12): profil sayfasının sahibiyle konuşulmalı.
