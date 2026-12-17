# TASK-08 — Arkadaşlar ekranı düzenlemesi ve profil sosyal düğmeleri

> Tarih: 2026-12-14 · Sorumlu: Umut · Servis: `social-service` (backend + `features/social`)

## 1. Yapılanlar
- **Arkadaş ekleme:** sekmelerin yanındaki "Arkadaş Ekle" düğmesi ve penceresi (adla arama, davet kodu, kendi kodun).
  Davet kodu kutusu giriş alanıyla aynı yükseklikte.
- **Adla arama:** kendi hesabın listelenmez; arkadaşta "Arkadaşın", bekleyen istekte "Gönderildi" yazar.
- **Kartlar:** dikey ve küçük kart; karta ya da ada tıklayınca oyuncu profili açılır.
- **Sayfalama:** dört sekmede 20'şer kayıt; Takım Bul'daki sayfalama `shared/components/ui/pager.tsx`'e taşındı.
  Arkadaş araması tüm listede çalışır.
- **Arkadaşlar yan sütunu:** gelen istek kutusu kaldırıldı (sayı sekmede görünüyor); yalnız öneriler var.
- **Gelen İstekler:** alttaki "Gönderilen İstekler" özeti kaldırıldı (Gönderilenler sekmesi zaten var).
- **Gizlilik bağlantıları:** düğmeye çevrildi.
- **Profil düğmeleri:** `GET /api/v1/social/relationships/{userId}` eklendi (`docs/api.md`). Oyuncu profilinde
  ilişkiye göre ekle / gönderildi-iptal / kabul-ret / mesaj / engeli kaldır ve ⋯ (çıkar, engelle).
- **Gezinme:** Arkadaşlar kenar çubuğundan kullanıcı menüsüne taşındı.

## 2. Başka sahiplerin alanındaki değişiklikler
- **Kerem (`features/user`):** `player-profile.tsx` içine `ProfileSocialActions` eklendi; testine taklit eklendi.
- **Ortak kabuk:** `navigation.ts`, `profile-menu.tsx`; `globals.css` (tıklanabilir öğelerde el imleci, tüm uygulama);
  `modal-dialog.tsx` (iç içe pencerede Esc yalnız üsttekini kapatır).

## 3. Doğrulama
- Frontend: `typecheck`, `lint` temiz; `features/social`, `features/user`, `shared` testleri geçti.
- Backend: `RelationshipControllerTest` 5/5.
- Tarayıcı (yerel DEV): profil düğmeleri gerçek servisle baştan sona; 390px genişlik ve açık tema.
- **Henüz koşulmadı:** pre-push, SonarQube.

## 4. Açık noktalar
- Adla arama yalnız adın başından eşleşir (`user-service`, Kerem).
- Arkadaş önerisi sonucu görülmedi: test profilinde tür/platform seçili değil.
- Profil "Özet" kutusundaki arkadaş sayısı arkadaş varken "Henüz yok" görünüyor (`user-service` yansıması; nedeni incelenmedi).
