# LTZ kullanım kılavuzu

Bu kılavuz, LobbyTwoZero'yu GitHub'dan indirip kendi bilgisayarında çalıştırmak isteyenler içindir. Proje tek komutla açılır. İstersen ikinci bir komutla içine gerçekçi test verisi de yükleyebilirsin.

## 1. Gereksinimler

- **Docker Desktop** çalışır durumda olmalı. Docker'a en az ~8,5 GB bellek ayır, 10 GB önerilir (Settings > Resources).
- **Node 24.7 veya üstü.**
- Git, yalnız repoyu klonlayacaksan gerekir.

Java, Maven veya npm kurman gerekmez; derleme Docker içinde yapılır.

## 2. Projeyi indir

İki yoldan birini seç:

- **Sürüm paketi:** [Releases](https://github.com/alperrte/lobbytwozero/releases) sayfasından son sürümün `lobbytwozero-<sürüm>.zip` dosyasını indir, aç ve klasörüne gir.
- **Git:**

  ```powershell
  git clone https://github.com/alperrte/lobbytwozero.git
  cd lobbytwozero
  ```

Bundan sonraki tüm komutlar proje klasörünün kökünde çalıştırılır.

## 3. Projeyi aç

```powershell
node start.mjs
```

Betik şunları yapar:

1. Gerekli anahtarları kendisi üretir.
2. Steam, Google gibi dış servis anahtarlarını tek tek sorar. Anahtarın yoksa Enter'a basıp geçebilirsin; o anahtara bağlı özellik kapalı kalır, proje yine çalışır.
3. E-posta için Mailpit'i (varsayılan) veya Gmail'i seçtirir.
4. Tüm servisleri Docker'da kurar ve açar.

İlk açılış imajlar derlendiği için birkaç dakika sürer.

Açıldığında:

| Adres | Ne |
| --- | --- |
| http://localhost:5001 | Uygulama |
| http://localhost:8025 | Mailpit gelen kutusu (kayıt ve doğrulama mailleri buraya düşer) |
| http://localhost:5080 | API Gateway |

Hazır geliştirme hesapları: `user`, `creator`, `developer`, `moderator`, `admin` (`@ltz.com`). Parolaları `.env.dev` dosyasındaki `DEV_ACCOUNTS_PASSWORD` değeridir.

## 4. Test verisi yükle (isteğe bağlı)

Proje boş bir veritabanıyla açılır. Uygulamayı dolu görmek istersen hazır test verisini tek komutla yükleyebilirsin:

```powershell
node insert.mjs
```

Komut şunları yapar:

1. Paketi GitHub Releases'tan indirir. Paket ~10 MB'tır ve `test-data/` klasörüne kaydedilir.
2. Paketin SHA-256 özetini depodaki `ops/test-data.manifest.json` ile karşılaştırır. Uyuşmazsa durur.
3. Paketin kodundaki veritabanı şemasıyla uyumlu olduğunu denetler.
4. Ne yapacağını gösterir ve onay ister.
5. Servisleri durdurur ve veritabanlarını paketten yeniden kurar.
6. Örnek hesaplara parola verir.
7. Servisleri yeniden açar ve geliştirme hesaplarını yeniden kurar.

Projen açıkken çalıştır. Tamamı yaklaşık bir dakika sürer.

### Paketin içeriği

Veriler uydurmadır ve gerçek kişilere ait değildir. Tüm e-postalar `@example.com` adresindedir.

| Alan | İçerik |
| --- | --- |
| Hesaplar | 157 hesap: 1 yönetici, 2 moderatör, 4 içerik üreticisi, 150 oyuncu (3'ü askıda) |
| Profil ve sosyal | Profiller, 754 arkadaşlık, arkadaşlık istekleri, engellemeler |
| Oyun | 100 oyunluk katalog, 2.523 kütüphane kaydı, 293 inceleme, 591 puan |
| Mesajlaşma ve takım bulma | 93 konuşma, 472 mesaj, 42 takım ilanı |
| Topluluk | 20 forum, 174 gönderi, 601 yorum, beğeniler ve raporlar |
| İçerik ve etkinlik | 35 içerik (haber, rehber, inceleme), 15 etkinlik, katılımlar ve anketler |
| Donanım | 125 bilgisayar profili, 88 donanım incelemesi, 26 fırsat paylaşımı |
| Bildirim ve yönetim | 626 bildirim, moderasyon vakaları |

Örnek hesapların hepsinin parolası, geliştirme hesaplarıyla aynı olan `DEV_ACCOUNTS_PASSWORD` değeridir. Komutun sonunda her rolden bir örnek adres yazılır. Örneğin bir oyuncu hesabıyla giriş yapıp akışı, mesajları ve kütüphaneyi dolu görebilirsin.

Örnek moderatör ve yönetici hesaplarında iki adımlı doğrulama (2FA) kurulu değildir. Varsayılan geliştirme ayarında (`.env.dev` içinde `AUTH_2FA_REQUIRED_ROLES` boş) bu hesaplarla parolayla giriş yapılır. Bu ayara `ADMIN,MODERATOR` yazdıysan örnek moderatör ve yönetici hesapları giriş yapamaz (`TWO_FACTOR_ENROLLMENT_REQUIRED`). O durumda `moderator@ltz.com` ve `admin@ltz.com` geliştirme hesaplarını kullan; doğrulama kodlarını şu komut verir:

```powershell
node ops/dev.mjs accounts totp admin
```

Veri 21 Aralık 2026 tarihine göre üretildi. Zaman geçtikçe yaklaşan etkinlikler geçmişte kalır. Servisler 90 günden eski mail kayıtlarını kendiliğinden temizler.

### Komutlar

| Komut | Ne yapar |
| --- | --- |
| `node insert.mjs` | İndirir (yoksa), doğrular, onay ister ve yükler. |
| `node insert.mjs --dry-run` | Yalnız indirir, doğrular ve yapılacakları gösterir; hiçbir şeyi değiştirmez. |
| `node insert.mjs --yes` | Onay sormadan yükler. |
| `node insert.mjs --replace` | Veritabanında kendi açtığın hesaplar varken de yükler. Bu hesaplar silinir. |
| `node insert.mjs --file <yol>` | Elle indirilmiş `ltz-test-data-v1.tar` dosyasını kullanır. |

### Dikkat

- **Yükleme mevcut verinin üzerine yazar.** Hesaplar, mesajlar, incelemeler ve diğer kayıtlar silinip paketteki veriyle değiştirilir. Kendi açtığın hesaplar varsa komut durur ve `--replace` ister.
- Geliştirme hesapları (`@ltz.com`) yüklemeden sonra kendiliğinden yeniden kurulur.
- İnternet yoksa paketi tarayıcıdan indir ve `--file` ile ver: [ltz-test-data-v1.tar](https://github.com/alperrte/lobbytwozero/releases/download/test-data-v1/ltz-test-data-v1.tar)

### Boş veritabanına dönmek

```powershell
node ops/dev.mjs reset
node start.mjs
```

`reset` onay ister ve tüm yerel veriyi siler. Ardından `start.mjs` her şeyi temiz kurar.

## 5. Durdurma ve sorunlar

| Komut | Ne yapar |
| --- | --- |
| `node ops/dev.mjs stop` | Tüm konteynerleri durdurur, veri korunur. Tekrar açmak için `node start.mjs`. |
| `node ops/dev.mjs status` | Hangi servislerin çalıştığını gösterir. |
| `node ops/dev.mjs reset` | Konteynerleri ve tüm yerel veriyi siler (onay ister). |

- **Docker belleği yetmiyor:** Docker Desktop'ta belleği artır (Settings > Resources) ve `node start.mjs` komutunu yeniden çalıştır.
- **Bir servis açılmıyor:** `docker logs ltz-dev-<servis>-1` ile logunu incele. Örnek: `docker logs ltz-dev-auth-service-1`.
- **`insert.mjs` "paket doğrulanamadı" diyor:** `test-data/` klasöründeki dosyayı sil ve komutu yeniden çalıştır.
- **`insert.mjs` "daha yeni bir şemayla alınmış" diyor:** Projenin eski bir sürümünü kullanıyorsun. Son sürümü indir.

Ayrıntılı kurulum aşamaları ve ekip kılavuzu: [ops/KULLANIM.md](ops/KULLANIM.md).
