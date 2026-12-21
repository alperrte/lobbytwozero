# LTZ yerel kurulum kılavuzu (aşama aşama)

> **Tek komut:** `node start.mjs` bu kılavuzdaki tüm aşamaları sırayla yapar: anahtarları üretir, dış servis anahtarlarını tek tek sorar (geçilebilir), Mailpit veya Gmail seçtirir ve frontend dahil tüm yığını Docker'da kaldırır. Kurulum için önerilen yol odur; ayrıntı README'nin "hızlı başlangıç" bölümünde. Bu kılavuz, bir aşamayı tek başına tekrarlamak ya da bir sorunu ayıklamak için.

> Projeyi Releases'tan indirip yalnız kullanmak isteyenler için kılavuz kökteki [KULLANIM.md](../KULLANIM.md) dosyasıdır (açılış ve `node insert.mjs` ile test verisi).

Bu kılavuz, `node ops/dev.mjs` tek komutunu **parçalara böler**: önce secret/ENV, sonra servisleri **sen Docker'dan** kaldırırsın, katalog import'unu ayrıca yaparsın. Böylece bellek yetmeyen servisler, yanlış ENV dosyası ve takılan istemler gibi sorunlardan kaçınırsın.

Genel kurallar:

- Komutlar repository kökünden çalıştırılır (PowerShell).
- Gereksinim: Node 24.7+, Docker Desktop açık.
- `.env`, `.env.dev` ve `frontend/.env.local` dosyalarını açıp içeriğini paylaşma; araçlar bunları senin yerine okur/yazar.
- Compose proje adı her zaman `ltz-dev`'dir ve her Docker komutunda `--env-file .env.dev --profile dev-mail` kullanılır. Düz `docker compose up --build -d` de çalışır ve aynı JVM/bellek ayarlarıyla açılır (ayarlar `docker-compose.yml` içindedir); yalnız `.env.dev` yerine `.env` dosyasını okur. `.\ops\env.cmd status` iki dosyanın farklı olduğunu söylüyorsa önce `.\ops\env.cmd use dev` çalıştır, yoksa servisler eksik ayarla (ör. Google girişi, gerçek e-posta) açılabilir. Düz komut bütün imajları aynı anda derler; Compose derleme eşzamanlılığını dosyadan sınırlamaya izin vermez. Bellek dar ise `node ops/dev.mjs accounts up` (en çok 4 eşzamanlı derleme) veya tek servis için `node ops/dev.mjs rebuild <servis>` kullan.

Kolaylık için bu oturumda bir kez tanımla:

```powershell
$C = @("compose","-p","ltz-dev","--env-file",".env.dev","-f","docker-compose.yml","--profile","dev-mail")
# kullanım: docker @C up -d --build postgres mailpit
```

---

## Aşama 1 — Secret ve ENV (üret + doğrula)

Docker gerekmez; hiçbir servis başlamaz.

```powershell
node ops/dev.mjs keys          # eksik anahtarları üretir (.env ve .env.dev), sonra kontrol sonucunu yazar
node ops/dev.mjs env-check     # dosyalara dokunmadan yalnız doğrular
```

Beklenen çıktı: her anahtar için `[OK  ]` (`AUTH_OTP_HMAC_KEY`, `AUTH_TOTP_ENCRYPTION_KEY`, `AUTH_JWT_PRIVATE_KEY`, `MAIL_PAYLOAD_ENCRYPTION_KEY`) ve sonda "Hata yok". Bir anahtar `[HATA]` ise önce onu düzelt; sonraki aşamalara geçme.

Anahtarları yenilemek gerekirse: `node ops/dev.mjs keys --rotate-totp` / `--rotate-hmac` (mevcut TOTP kayıtları geçersiz olur; yalnız dev'de).

**E-posta (isteğe bağlı):**

```powershell
node ops/dev.mjs mail status   # Mailpit mi gerçek SMTP mi, şifre dolu mu
node ops/dev.mjs mail on       # gerçek e-posta: Google uygulama şifresi sorar (yazarken görünmez)
node ops/dev.mjs mail off      # Mailpit'e dön (gerçek mail gitmez)
```

Gerçek e-posta için gereken, hesabın normal parolası değil, 16 harfli **Google uygulama şifresidir**. Gerek yoksa Mailpit'te kal (varsayılan). Uygulama şifresini sohbete ya da repoya yazma.

---

## Aşama 2 — Servisleri Docker'dan kaldır

Önce bellek payını düşün: Docker'a ayrılan bellek, servis başına yaklaşık 330 MB (Java) + Postgres 768 MB + frontend 150 MB + Mailpit 30 MB kadar olmalı, üzerine %15 pay bırak. Tümünü (~6,7 GB) kaldırmak için Docker'a en az ~8,5 GB gerekir, 10 GB önerilir; servisler ayaktayken imaj da derleyeceksen 10-12 GB rahattır. Bu sayılar `docker-compose.yml` içindeki sınırlarla geçerlidir (8 GB sunucu için ek katman: `docker-compose.small-server.yml`).

**Çekirdek (giriş, kayıt, profil, e-posta):**

```powershell
docker @C up -d --build postgres mailpit mail-service auth-service user-service api-gateway
docker @C ps
```

**Ek servisler** (ihtiyacın kadar; ör. Hardware hariç iş için community):

```powershell
docker @C up -d --build community-service
```

**Tek servisi yenilemek** (kod değişikliğinden sonra; diğer konteynerlere dokunmaz):

```powershell
node ops/dev.mjs rebuild community-service
node ops/dev.mjs rebuild --changed            # commit edilmemiş değişikliklerin etkilediği kurulu servisler
node ops/dev.mjs rebuild --changed ORIG_HEAD  # git pull ile gelenler dahil
```

**Konu bazlı küme** (çekirdek dahil; `core`, `catalog`, `performance`, `recommendation`, `social`, `community`):

```powershell
docker @C -f docker-compose.profiles.yml --profile catalog up -d
```

Sağlık kontrolü: `docker @C ps` çıktısında hepsi `healthy` olana kadar bekle. Bir servis düşerse: `docker @C logs <servis> --tail 50`.

Durdurmak için:

```powershell
docker @C down              # konteynerleri durdurur; veritabanı verisi kalır
# docker @C down -v         # DİKKAT: tüm yerel veriyi siler
```

---

## Aşama 3 — Test hesapları

Çekirdek servisler `healthy` olduktan sonra:

```powershell
node ops/dev.mjs accounts          # her role bir test hesabı oluşturur/günceller ve girişi doğrular
node ops/dev.mjs accounts list     # hesaplar ve roller
node ops/dev.mjs accounts totp admin   # admin/moderator için anlık 2FA kodu
```

Hesaplar: `user@`, `creator@`, `developer@`, `moderator@`, `admin@` + alan adı (`DEV_ACCOUNTS_DOMAIN`, varsayılan `ltz.com`). Yalnız yerel geliştirme içindir; hesaplar doğrudan veritabanına yazılır.

---

## Aşama 4 — Hardware kataloğu içe aktarma

Katalog, Hardware servisi **başlamadan önce** aktarılır. Postgres ayakta olmalı (Aşama 2).

```powershell
# 1) Hardware imajını derle (içe aktarma bu imajdan tek seferlik konteyner açar)
docker @C build hardware-service

# 2) Veri setini indir (yoksa; SHA-256 doğrulanır, internet gerekir)
node ops/hardware-catalog-import.mjs download "$env:TEMP\ltz-pc-part-dataset"

# 3) İçe aktar (Hardware konteyneri gerekmez)
node ops/hardware-catalog-import.mjs import "$env:TEMP\ltz-pc-part-dataset" --standalone

# 4) Şimdi Hardware'i başlat
docker @C up -d hardware-service
```

Hata alırsan: veri seti eskiyse `$env:TEMP\ltz-pc-part-dataset` klasörünü silip 2. adımdan tekrarla. Hardware'i katalogsuz başlatıp sonradan da aktarabilirsin; 3. adım Hardware açıkken de çalışır.

---

## Aşama 4b — Game kataloğu içe aktarma (isteğe bağlı)

Oyun verisi (oyunlar, terimler, açıklamalar, DLC ilişkisi) hazır dökümden yüklenir; Steam/IGDB anahtarı gerekmez. Dump'taki fiyatlar en geç 48 saat sonra "güncelliği doldu" olur; fiyatların güncel kalması için `.env.dev` içine `ITAD_API_KEY` yazılır (`ops/game-catalog.md` → "Fiyatlar güncel kalsın"). Postgres ayakta olmalı, Game servisi **başlamadan önce** yapılır.

```powershell
# 1) Ekipten aldığın ltz-game-catalog.dump dosyasını depo kökündeki game-catalog-dump klasörüne kopyala (adı değişmesin)
# 2) İsteğe bağlı: bütünlük ve şema uyumu
node ops/game-catalog-import.mjs verify

# 3) Boş game_db'ye yükle (doluysa atlar; üzerine yazmak için --replace)
node ops/game-catalog-import.mjs import

# 4) Game'i başlat
docker @C up -d game-service
```

**Test kataloğu (100 oyun):** `node start.mjs` varsayılan olarak bunu kullanır. Elle: `node ops/game-catalog-import.mjs download --catalog=test` ve ardından `node ops/game-catalog-import.mjs import --catalog=test` (dosya: `ltz-game-catalog-100.dump`, manifest: `ops/game-catalog-test.manifest.json`). `node ops/dev.mjs --all --test-catalog` de aynısını yapar.

`node ops/dev.mjs --with=game-service` (veya `--all`) bunu Game'den önce kendisi yapar (`--no-catalog` ile atlanır). Klasör `game-catalog-dump` yoksa betik oluşturur; `*.dump` Git'e girmez. Daha önce kurduysan ve yeni dump aldıysan dosyayı değiştirmek yetmez; adımlar için [game-catalog.md](game-catalog.md) içindeki "Daha önce kurduysan" bölümüne bak.

---

## Aşama 5 — Frontend

**Docker'da (üretim derlemesi):** `docker-compose.yml` içindeki `frontend` servisi. `node start.mjs` ve `node ops/dev.mjs --all` onu da kaldırır. Elle:

```powershell
docker @C up -d --build frontend      # ilk kez ya da frontend kodu değişince (ya da: node ops/dev.mjs rebuild frontend)
```

`NEXT_PUBLIC_API_BASE_URL` ve `NEXT_PUBLIC_SITE_URL` derleme anında imaja girer; değiştirdiysen imajı yeniden derle.

**Host'ta (hızlı geliştirme, sıcak yeniden yükleme):** önce konteyneri durdur (`docker stop ltz-dev-frontend-1`; 5001 portunu o kullanır), sonra:

```powershell
cd frontend
npm ci                                  # yalnız ilk kurulumda ya da package-lock.json değişince
npx next dev -H localhost -p 5001
```

Adres: `http://localhost:5001`. Giriş için Aşama 3'teki hesapları kullan.

---

## Aşama 6 — Doğrulama

```powershell
node ops/dev.mjs status        # e-posta modu, frontend (5001) ve ltz-dev konteynerleri
node ops/dev.mjs e2e auth      # gerçek-HTTP Auth kabul testi (geçici kaynaklar kullanır, gerçek ENV okumaz)
```

---

## Aşama 7 — Test verisi paketi (yeniden üretme)

`node insert.mjs` GitHub Releases'taki `test-data-v1` paketini yükler. Kullanımı kökteki [KULLANIM.md](../KULLANIM.md) dosyasında. Bu aşama paketi yeniden üretmek içindir; örneğin bir migration şemayı değiştirdiğinde.

Paket, `ltz-dev`'den tamamen ayrı bir Compose yığınında (`ltz-testdata`, port yayınlamaz, ayrı volume) üretilir. Canlı geliştirme verisine dokunulmaz.

```powershell
$T = @("compose","-p","ltz-testdata","--env-file",".env.dev","-f","docker-compose.yml","-f","ops/test-data/docker-compose.testdata.yml","--profile","dev-mail")

# 1) Temiz Postgres + şemalar: servisleri 5'erli aç (Flyway migration'ları uygular), "Started" görünce durdur
docker @T up -d postgres
docker @T up -d --no-build auth-service user-service social-service library-service review-service
# ... messaging/lfp/community/event/content, hardware/notification/mail/admin/game için de aynısı

# 2) Kataloglar: 100 oyunluk Game dökümünü ve Hardware veri setini bu yığına yükle (ops/game-catalog.md ve bu kılavuzdaki Hardware katalog aşaması)

# 3) Veriyi üret (yalnız ltz-testdata-* konteynerine yazar; --reset önceki üretimi siler)
node ops/test-data/generate.mjs --reset

# 4) Servisleri 5'erli açıp loglarda ERROR olmadığını gör, sonra durdur

# 5) Paketle: test-data/ltz-test-data-v1.tar ve ops/test-data.manifest.json yazılır
node ops/test-data/pack.mjs

# 6) Dene: ayrık yığına aktar
node insert.mjs --project ltz-testdata --yes
```

- Veri deterministiktir: aynı tohum ve aynı katalog aynı satırları üretir (`ops/test-data/test-data.test.mjs`).
- Hesapların parola özeti pakette boştur. Token, oturum, TOTP ve kimlik bilgisi tabloları boş olmalıdır; `pack.mjs` doluysa durur.
- Bekleyen doğrulama hesabı üretilmez (Auth 24 saatte anonimleştirir). Mail kayıtları son 85 günle sınırlıdır (Mail 90 günde siler).
- Yayınlama: `gh release upload test-data-v1 test-data/ltz-test-data-v1.tar --clobber`. Sonra `ops/test-data.manifest.json` dosyasını commit et. Paketin SHA-256 özeti manifestle aynı olmalı; yoksa `insert.mjs` paketi reddeder.
- Bitince ayrık yığını sil: `docker @T down -v`.

## Sık sorunlar

| Belirti | Neden | Çözüm |
| --- | --- | --- |
| `dev.mjs` "Uygulama şifresi" isteminde bekliyor | 3/5 e-posta adımı girdi bekliyor | Enter (Mailpit) ya da `--no-mail`; bu kılavuzu kullanırsan `dev.mjs` başlatma akışı gerekmez |
| "N servis X GB ister, Docker'a Y GB ayrılmış" | Bellek yetersiz | Daha az servis kaldır ya da `~/.wslconfig` içinde `memory=` artır, `wsl --shutdown`, Docker'ı yeniden başlat. Fiziksel RAM'in en az 4 GB'ı Windows'a kalmalı |
| Servis sürekli yeniden başlıyor | Yanlış ENV dosyası ya da bellek | `docker @C logs <servis> --tail 50`; komutta `--env-file .env.dev` olduğundan emin ol |
| Hardware'de parça listesi boş | Katalog aktarılmadı | Aşama 4'ü çalıştır |
| `docker compose up` sonrası bazı servisler öldü | Düz komut tüm servisleri kaldırır | `docker @C down`, sonra Aşama 2 |

Bu kılavuz `ops.md` içindeki komut referansını tamamlar; `dev.mjs` davranışı değiştirilmedi.
