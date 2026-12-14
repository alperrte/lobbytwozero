# LFP Service — Arama eklemeleri ve arayüz düzeltmeleri (TASK-06)

> Tarih: 2026-12-14 · Sorumlu: Umut · Servis: `lfp-service` (backend + web) · Dal: `feature/lfp-service` · Kapsam: Takım Bul'da saat aralığı süzgeci, toplam ilan sayısı ve arayüz düzeltmeleri

## 1. Sonuç

| İşlev | Durum | Not |
| --- | --- | --- |
| Saat süzgeci (`hourFrom`, `hourTo`, `timeZone`) | DONE | "Saatten" ve "Saate" ayrı alanlar, biri boş kalabilir; gece yarısını aşabilir; ilanın **başlangıç** saatine bakar |
| Arama yanıtında `total` | DONE | Yalnız ilk sayfada; engelli sahiplerin ilanları sayılmaz |
| İlan önizlemesi ve mobil kart düzeltmeleri | DONE | Seçilmemiş platform gösterilmez; kart tam genişlik |
| Üstteki görselli başlık kutusunun kaldırılması | DONE | Takım Bul ve Arkadaşlar sayfaları; eylem düğmesi sekmelerin yanında, başlık ekran okuyucu için korunur |
| İlanlarım'da tekrar eden sayaç kutuları | DONE | Durum sekmeleri kaldı |
| Yuvarlak köşeler | DONE | `.ltz-rounded` kapsayıcısı; Takım Bul ve sosyal sayfalar |
| Oyun seçme | DONE | Pencere yerine `SearchField` altında açılan liste: en az 2 harf, ilk 8 sonuç, yalnız ad |
| Süzgeç yerleşimi | DONE | Sol sütun yerine sonuçların üstünde yatay çubuk; saat, mikrofon, seviye ve rol "Daha fazla filtre" ile açılır; dar ekranda "Filtreler" düğmesiyle açılır |
| Numaralı sayfalama ve kart düzeni | DONE | Sayfada 12 ilan, geniş ekranda üç sütun; Önceki / sayfa numarası / Sonraki. Aramada `cursor` yerine `page` |
| Oyun zamanı süzgeci | DONE | Bugün, Yarın, 7 gün, Bu ay ve takvimden gün |
| İlan formunda takvim | DONE | Ortak `DateTimePicker` |
| Oyuncu sayısı alanı boşaltılabilir | DONE | Boşken doğrulama hatası verir |
| Izgara / Liste seçimi ve kompakt kart | DONE | Sağ üstte ortak `ViewToggle`; seçim adres çubuğunda (`?view=list`) |
| Süzgeçlerin boş hâli | DONE | "Tümü", "Tüm seviyeler", "Tüm roller", "Tüm zamanlar"; oyun kutusunda "Oyun ara" |
| Profil fotoğrafı görünümü | DONE | Fotoğrafı olmayan kişi profildeki gibi baş harfiyle (Takım Bul, Arkadaşlar, Mesajlar); kendi ilanında kendi fotoğrafı |
| İlandan mesaj | DONE | Sohbet "… ilanın için yazıyorum." hazır metniyle açılır; gönderilmeden değiştirilebilir, adres çubuğuna yazılmaz |
| Sabit kart yapısı | DONE | Başlık ve etiketler tek satır (fazla rol "+N"), açıklama iki satır, altta 2×2 bilgi; tüm kartlar aynı boyda |
| İlan detayı | DONE | Aktif ilanlarda karta tıklayınca pencere: açıklamanın tamamı, bilgiler ve mesaj düğmesi |
| Açıklama doğrulaması ve küfür filtresi | DONE | Açıklama en az 10 karakter; açıklama, seviye ve rolde küfür `INAPPROPRIATE_LANGUAGE` ile reddedilir (sunucuda, kelime bazlı; liste eksiksiz değil) |

Sözleşme: `docs/api.md` → `### LFP — Aktif ilanları listele ve ara`. Migration yok.

## 2. Ortak dosyalarda değişiklik

- `social-hero.tsx` ve `hero-scene.tsx` silindi.
- `shared/components/ui/avatar.tsx`: isteğe bağlı `name` verilirse fotoğraf yokken baş harf çizilir; `name` vermeyen sayfalar aynı kalır.
- `shared/lib/messaging/draft.ts` (yeni): başka ekrandan açılan birebir sohbetin hazır metni (oturum deposu, bir kez okunur).
- `frontend/src/app/globals.css`: `--radius-control` ve `--radius-panel` artık `--ltz-radius-*` değişkenini okuyor; tanımlı değilse eski değerler (4px, 6px) geçerli. Diğer sayfaların görünümü değişmez.

## 3. Bilinen sınırlar

- Oyun araması game-service kuralı gereği adın başından eşleşir.
- Süzgece uyan ilan sahibi sayısı 100'ü geçerse ilk sayfada social-service'e birden fazla engel sorgusu gider.
- Saat süzgeci oyun aralığıyla kesişime değil, başlangıç saatine bakar.

## 4. Doğrulama

Komut sonuçları PR açıklamasındadır.
