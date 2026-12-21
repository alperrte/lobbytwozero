<p align="center">
  <img src="docs/assets/readme/header.svg" width="100%" alt="LobbyTwoZero (LTZ) — oyun odaklı sosyal platform">
</p>

<p align="center">
  <b>Oyuncuların keşfettiği, konuştuğu, arkadaş edindiği ve takım kurduğu tek lobi.</b><br>
  <sub>17 mikroservis · 5 oyuncu · 301 görev · tek bir dünya</sub>
</p>

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-story.svg" width="100%" alt="Stage 01 — Story Mode: proje hakkında"></p>

**LobbyTwoZero (LTZ)**, oyun odaklı bir sosyal platformdur. Oyuncular burada oyun keşfeder, puan verir ve inceleme yazar, kütüphanelerini düzenler, arkadaş edinip mesajlaşır, birlikte oynayacak takım arkadaşı bulur, topluluk gönderileri ve etkinliklerle bir araya gelir. Buna ek olarak bilgisayarlarının donanımını tanıtıp oyunlarda ne kadar performans alacaklarını görebilir ve kendilerine özel öneriler alabilirler.

**Vizyon:** Oyuncuların oyunu keşfettiği, tartıştığı, arkadaş edindiği ve takım kurduğu sosyal merkez olmak.

| 🎮 Karakter sınıfı | Bu dünyada ne yapar? |
| --- | --- |
| **Oyuncu** | Oyun keşfeder, kütüphanesini yönetir, inceleme yazar, arkadaş ve takım bulur |
| **Donanım meraklısı** | Bilgisayar profilini oluşturur, FPS ve sıcaklık ölçümlerini takip eder, yükseltme önerisi alır |
| **İçerik üreticisi** | Haber, rehber ve topluluk gönderileri paylaşır, etkinlik düzenler |
| **Oyun geliştiricisi** | Oyununu toplulukla buluşturur, geri bildirim toplar |
| **Moderatör / Admin** | Raporları inceler, içerik ve kullanıcı moderasyonu yapar |
| **Misafir** | Giriş yapmadan kataloğu ve herkese açık içerikleri gezer |

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-abilities.svg" width="100%" alt="Stage 02 — Abilities: özellikler"></p>

<p align="center">
  <img src="docs/assets/readme/features.svg" width="100%" alt="LTZ özellik kartları: kimlik, oyun keşfi, kütüphane, inceleme, sosyal ve mesaj, takım bulma, topluluk ve etkinlik, donanım ve FPS, akıllı öneri">
</p>

<details>
<summary><b>🛡️ Kimlik & Hesap</b> — auth · user · mail</summary>

- E-posta kodu ile kayıt doğrulama, iki adımlı doğrulama (2FA)
- Steam ve Google ile giriş, hesap bağlama
- JWT tabanlı oturum, rol tabanlı yetki (oyuncu, moderatör, admin)
- Profil, gizlilik ayarları ve bağlı hesaplar
- Kuyruklu ve tekrar denemeli e-posta gönderimi

</details>

<details>
<summary><b>🕹️ Oyun Keşfi, Kütüphane & İnceleme</b> — game · library · review</summary>

- Steam destekli oyun kataloğu, dış sağlayıcılardan zenginleştirilmiş oyun verisi
- Tür, platform, dil, popülerlik ve puana göre arama, filtreleme ve sıralama
- Kişisel kütüphane, favoriler, bitirilen oyunlar
- Puan verme, inceleme yazma, beğenme; spam ve uygunsuz içerik raporlama

</details>

<details>
<summary><b>💬 Sosyal, Mesajlaşma & Takım Bulma</b> — social · messaging · lfp</summary>

- Arkadaşlık istekleri, engelleme, davet kodu
- Birebir ve grup sohbetleri, gerçek zamanlı mesajlaşma, okundu bilgisi
- GIF, emoji ve mesaj tepkileri
- **LFP (Looking For Party):** oyun, platform, rol, mikrofon ve saat tercihine göre takım arkadaşı ilanları

</details>

<details>
<summary><b>📅 Topluluk, İçerik & Etkinlik</b> — community · content · event</summary>

- Gönderiler, yorumlar, forumlar ve yeniden paylaşım
- Haberler, duyurular, rehberler ve içerik üretici taslakları
- Turnuvalar, oyun geceleri, topluluk oylamaları ve etkinlik takvimi
- Katılım taahhüdünü bozan kullanıcılar için katılım cezası

</details>

<details>
<summary><b>🖥️ Donanım, Performans & Akıllı Öneri</b> — hardware · performance · recommendation</summary>

- Bilgisayar profilleri, donanım kataloğu ve karşılaştırma
- Masaüstü istemciyle CPU/GPU sıcaklık ve kullanım, RAM/VRAM ve FPS ölçümleri, performans raporları
- Zevke ve donanıma göre kişisel oyun önerileri, tahmini FPS, grafik ayarı ve yükseltme önerileri
- Arkadaş ve etkinlik önerileri. Öneriler LLM ile değil, Python tabanlı algoritmalarla üretilir

</details>

<details>
<summary><b>🔔 Bildirim & Yönetim</b> — notification · admin</summary>

- Uygulama içi bildirimler ve bildirim tercihleri
- Admin paneli: raporlar, moderasyon, kullanıcı ve içerik yönetimi

</details>

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-world.svg" width="100%" alt="Stage 03 — World Map: mimari"></p>

<p align="center">
  <img src="docs/assets/readme/world-map.svg" width="100%" alt="LTZ mimarisi: Next.js istemcisi API Gateway üzerinden 17 mikroservise bağlanır, her servisin kendi PostgreSQL veritabanı vardır">
</p>

LTZ'nin dünyası **mikroservislerden** oluşur. Web istemcisi tüm isteklerini tek kapıdan, **API Gateway** üzerinden gönderir. Gateway `/api/v1/<servis>/**` yolunu ilgili servise yönlendirir. Her servis kendi işinden ve **kendi veritabanından** sorumludur. Hiçbir servis başka bir servisin veritabanına dokunmaz. Servisler birbirine anlık bir şey soracaksa `RestClient` ile senkron çağrı yapar. Olaylar ise **outbox → inbox** deseniyle asenkron taşınır.

| Bölge | Servisler | Port aralığı |
| --- | --- | --- |
| 🟢 Kimlik & hesap | `auth` · `user` · `mail` | 5081–5083 |
| 🟡 Oyun & katalog | `game` · `library` · `review` | 5084–5086 |
| 🔴 Sosyal & iletişim | `social` · `messaging` · `lfp` | 5087–5089 |
| 🩷 Topluluk & içerik | `community` · `content` · `event` | 5090–5092 |
| 🟥 Donanım & performans | `hardware` · `recommendation` · `performance` | 5093–5095 |
| ⚪ Paylaşılan | `admin` · `notification` | 5096–5097 |
| 🏰 Kapı | `api-gateway` | 5080 |
| 🏠 İstemci | `frontend` (Next.js) | 5001 |

> Ayrıntılı topoloji, akışlar ve veri sahipliği için: [architecture.md](docs/architecture.md) · [database.md](docs/database.md) · [er-diagram.md](docs/er-diagram.md)

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-inventory.svg" width="100%" alt="Stage 04 — Inventory: tech stack"></p>

<p align="center">
  <img src="docs/assets/readme/tech-stack.svg" width="100%" alt="Tech stack: Java 25, Spring Boot 4.1.1, Spring Cloud Gateway, Maven, springdoc OpenAPI, JJWT, PostgreSQL 17, Flyway, Hibernate/JPA, Next.js 16, React 19, TypeScript 5, Tailwind CSS 4, next-intl, JUnit, JaCoCo, Vitest, Playwright, ESLint, SonarQube, Docker Compose, Node.js, Git pre-push">
</p>

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-party.svg" width="100%" alt="Stage 05 — The Party: ekip"></p>

<p align="center">
  <img src="docs/assets/readme/authors.svg" width="100%" alt="LTZ ekibi: Alper Temiz, Nisa Camcı, Umut Yeşilyurt, Hamza Taşbay, Kerem Kalyoncu">
</p>

| Oyuncu | Sınıf | Sorumlu olduğu bölge | Görev |
| --- | --- | --- | --- |
| **P1 · Alper Temiz** | Tech Oracle | hardware · recommendation · performance (+ web) | 72 |
| **P2 · Nisa Camcı** | Guild Master | community · content · event | 64 |
| **P3 · Umut Yeşilyurt** | Party Summoner | social · messaging · lfp | 60 |
| **P4 · Hamza Taşbay** | Lore Keeper | game · library · review | 59 |
| **P5 · Kerem Kalyoncu** | Gate Paladin | auth · user · mail | 46 |

<sub>`notification` ve `admin` servisleri ekibin ortak bölgesidir.</sub>

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-quests.svg" width="100%" alt="Stage 06 — Quest Log: yol haritası"></p>

```text
 WORLD 1 ─ ALTYAPI                                              [■■■■■■■■■■] CLEAR
   ✔ Maven multi-module backend · 17 servis iskeleti + API Gateway
   ✔ Docker Compose: PostgreSQL + API Gateway + 17 servis
   ✔ Servisler arası RestClient yapılandırması
   ✔ Feature tabanlı Next.js mimarisi, TR/EN dil desteği
   ✔ Mimari, güvenlik, veri, API ve ajan kuralları belgeleri

 WORLD 2 ─ TEMEL AKIŞLAR (FAZ 1)                                [■■□□□□□□□□] IN PROGRESS
   ▶ Kayıt / giriş / profil
   ▶ Oyun kataloğu, kütüphane, inceleme ve puanlama
   ▶ Arkadaşlık, mesajlaşma, takım bulma (LFP)
   ▶ Topluluk gönderileri ve etkinlikler, bildirimler

 WORLD 3 ─ GELİŞMİŞ ÖZELLİKLER (FAZ 2)                          [□□□□□□□□□□] LOCKED
   🔒 Donanım profilleri ve masaüstü performans istemcisi
   🔒 Kişisel öneri motoru (oyun · FPS · arkadaş · etkinlik)
   🔒 İçerik üretici araçları, admin ve moderasyon paneli
```

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-lore.svg" width="100%" alt="Stage 07 — Lore Library: dokümantasyon"></p>

| 📜 Parşömen | İçinde ne var? |
| --- | --- |
| [architecture.md](docs/architecture.md) | Servis topolojisi, iletişim desenleri, akışlar |
| [database.md](docs/database.md) | Veritabanı sahipliği, tablo kuralları, Flyway stratejisi |
| [er-diagram.md](docs/er-diagram.md) | Her veritabanı için ER diyagramları |
| [api.md](docs/api.md) | Tüm servislerin API kataloğu |
| [SECURITY.md](docs/SECURITY.md) | Güvenlik kuralları |
| [web-rules.md](docs/web-rules.md) | Frontend, UX ve erişilebilirlik kuralları |
| [folder-structure.md](docs/folder-structure.md) | Klasör yapısı ve "ne nereye gider" rehberi |
| [decisions/migrations.md](docs/decisions/migrations.md) | Servis başına Flyway sürüm aralıkları |
| [AGENTS.md](AGENTS.md) · [CLAUDE.md](CLAUDE.md) | Yapay zekâ ajanları için çalışma kuralları |

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-coop.svg" width="100%" alt="Stage 08 — Co-op Mode: iletişim"></p>

<p align="center">Partiye katılmak, soru sormak ya da sadece selam vermek için oyunculara buradan ulaşabilirsin.</p>

<table align="center">
  <tr>
    <td align="center">
      <img src="docs/assets/readme/player-alper.svg" width="140" alt="P1 Alper Temiz — Tech Oracle"><br>
      <a href="https://github.com/alperrte"><img src="docs/assets/readme/btn-github.svg" width="140" alt="Alper Temiz GitHub"></a><br>
      <a href="https://www.linkedin.com/in/alpertemizz/"><img src="docs/assets/readme/btn-linkedin.svg" width="140" alt="Alper Temiz LinkedIn"></a><br>
      <a href="mailto:alpertemiz15@gmail.com"><img src="docs/assets/readme/btn-mail.svg" width="140" alt="Alper Temiz e-posta"></a><br>
      <a href="docs/assets/cv/Alper_Temiz_CV.pdf"><img src="docs/assets/readme/btn-cv.svg" width="140" alt="Alper Temiz CV"></a>
    </td>
    <td align="center">
      <img src="docs/assets/readme/player-nisa.svg" width="140" alt="P2 Nisa Camcı — Guild Master"><br>
      <a href="https://github.com/Camcinisa"><img src="docs/assets/readme/btn-github.svg" width="140" alt="Nisa Camcı GitHub"></a><br>
      <a href="https://www.linkedin.com/in/nisa-camci/"><img src="docs/assets/readme/btn-linkedin.svg" width="140" alt="Nisa Camcı LinkedIn"></a><br>
      <a href="mailto:nscmc34@gmail.com"><img src="docs/assets/readme/btn-mail.svg" width="140" alt="Nisa Camcı e-posta"></a><br>
      <a href="docs/assets/cv/Nisa%20Camc%C4%B1%20CV%20T%C3%BCrk%C3%A7e.pdf"><img src="docs/assets/readme/btn-cv.svg" width="140" alt="Nisa Camcı CV"></a>
    </td>
    <td align="center">
      <img src="docs/assets/readme/player-umut.svg" width="140" alt="P3 Umut Yeşilyurt — Party Summoner"><br>
      <a href="https://github.com/Umutys61"><img src="docs/assets/readme/btn-github.svg" width="140" alt="Umut Yeşilyurt GitHub"></a><br>
      <a href="https://www.linkedin.com/in/umut-ye%C5%9Filyurt"><img src="docs/assets/readme/btn-linkedin.svg" width="140" alt="Umut Yeşilyurt LinkedIn"></a><br>
      <a href="mailto:umutyesilyurt6134@gmail.com"><img src="docs/assets/readme/btn-mail.svg" width="140" alt="Umut Yeşilyurt e-posta"></a><br>
      <a href="docs/assets/cv/Umut%20Ye%C5%9Filyurt%20CV.pdf"><img src="docs/assets/readme/btn-cv.svg" width="140" alt="Umut Yeşilyurt CV"></a>
    </td>
    <td align="center">
      <img src="docs/assets/readme/player-hamza.svg" width="140" alt="P4 Hamza Taşbay — Lore Keeper"><br>
      <a href="https://github.com/HmzT270"><img src="docs/assets/readme/btn-github.svg" width="140" alt="Hamza Taşbay GitHub"></a><br>
      <a href="https://www.linkedin.com/in/hamza-tasbay/"><img src="docs/assets/readme/btn-linkedin.svg" width="140" alt="Hamza Taşbay LinkedIn"></a><br>
      <a href="mailto:tasbayh@gmail.com"><img src="docs/assets/readme/btn-mail.svg" width="140" alt="Hamza Taşbay e-posta"></a><br>
      <a href="docs/assets/cv/Hamza_Tasbay_CV_English.pdf"><img src="docs/assets/readme/btn-cv.svg" width="140" alt="Hamza Taşbay CV"></a>
    </td>
    <td align="center">
      <img src="docs/assets/readme/player-kerem.svg" width="140" alt="P5 Kerem Kalyoncu — Gate Paladin"><br>
      <a href="https://github.com/KeremKalyoncu"><img src="docs/assets/readme/btn-github.svg" width="140" alt="Kerem Kalyoncu GitHub"></a><br>
      <a href="https://www.linkedin.com/in/kerem-kalyoncu/"><img src="docs/assets/readme/btn-linkedin.svg" width="140" alt="Kerem Kalyoncu LinkedIn"></a><br>
      <a href="mailto:keremkalyoncu.dev@gmail.com"><img src="docs/assets/readme/btn-mail.svg" width="140" alt="Kerem Kalyoncu e-posta"></a><br>
      <a href="docs/assets/cv/Kerem%20Kalyoncu%20CV.pdf"><img src="docs/assets/readme/btn-cv.svg" width="140" alt="Kerem Kalyoncu CV"></a>
    </td>
  </tr>
</table>

<p align="center"><img src="docs/assets/readme/divider.svg" width="100%" alt=""></p>

<p align="center"><img src="docs/assets/readme/section-start.svg" width="100%" alt="Stage 09 — New Game: hızlı başlangıç"></p>

```text
> INSERT COIN ...
```

Bütün proje tek komutla açılır: 17 backend servisi ve API Gateway, PostgreSQL, Mailpit ve frontend, dev profilinde Docker'da çalışır.

**Gereksinimler:** Git, Node 24.7+ ve Docker Desktop (çalışır durumda; Docker'a en az ~8,5 GB bellek ayrılmış olmalı, 10 GB önerilir, Settings > Resources). Java, Maven veya npm kurmana gerek yok; derleme Docker içinde yapılır.

**1. Repoyu indir ve klasörüne gir:**

```powershell
git clone https://github.com/alperrte/lobbytwozero.git
cd lobbytwozero
```

**2. Repo kökünde başlatıcıyı çalıştır:**

```powershell
node start.mjs
```

Çalıştırman gereken tek dosya kökteki `start.mjs`'dir; `ops/` altındaki diğer `.mjs` betiklerini o kendisi çağırır. İlk çalıştırmada imajlar derlendiği için birkaç dakika sürer. Sonraki açılışlarda da aynı komutu kullan: dolu anahtarlar korunur, yalnız eksikler sorulur.

Betik sırasıyla şunları yapar:

1. Node, Docker ve bellek kontrolü.
2. Otomatik ENV: `.env.dev` yoksa `.env.example`'dan oluşturur. JWT, OTP, TOTP, servis istemci anahtarları ve e-posta şifreleme anahtarını üretir. Yeni kurulumda veritabanı parolalarını da üretir. `.env` ve `.env.dev` birlikte güncellenir, dolu satırlara dokunulmaz.
3. Elle girilmesi gereken dış servis anahtarlarını tek tek sorar. Anahtarı yapıştırıp Enter'a basman yeterli; yoksa yalnız Enter'a bas, geçilir. Kayıtlı bir anahtarda Enter onu korur. Girdi ekranda yıldızla gösterilir.
4. E-posta seçimi: Mailpit (varsayılan; gerçek mail gitmez, gelen kutusu http://localhost:8025) ya da Gmail SMTP (uygulama şifresi sorulur).
5. İmajları 4'lü gruplarla derler. Hardware kataloğunu ve 100 oyunluk test oyun kataloğunu (GitHub Releases'tan, SHA-256 doğrulamalı) içe aktarır. Servisleri başlatır ve test hesaplarını oluşturur.
6. Anahtarı girilmediği için çalışmayacak özellikleri listeler.

| Anahtar | Boş bırakılırsa |
| --- | --- |
| `STEAM_WEB_API_KEY` | Steam katalog senkronu ve başarımlar çalışmaz; oyun verisi dökümden gelir. Steam ile giriş çalışır. Doluysa senkronun açılıp açılmayacağı ayrıca sorulur (varsayılan kapalı). |
| `IGDB_CLIENT_ID` + `IGDB_CLIENT_SECRET` | IGDB zenginleştirmesi (açıklama, çıkış tarihi, firmalar, diller) yapılmaz. |
| `ITAD_API_KEY` | Fiyat istekleri yapılmaz; dökümdeki fiyatlar en geç 48 saat sonra "güncelliği doldu" olur. |
| `GOOGLE_CLIENT_ID` + `GOOGLE_CLIENT_SECRET` | Google ile giriş ve hesap bağlama kapalı kalır. Gereken iki yönlendirme adresini betik ekrana yazar. |
| `GIPHY_API_KEY` | Mesajlaşmada GIF arama ve gönderme 503 döner. |
| `OPENAI_MODERATION_API_KEY` | Otomatik içerik moderasyonu kapalı kalır (anahtara göre `OPENAI_MODERATION_ENABLED` kendiliğinden ayarlanır). |
| `SONAR_TOKEN` | Proje çalışır; yalnız `sonarqube/sonar.mjs` analizi çalışmaz. |

Açılış sonrası adresler: uygulama http://localhost:5001, Gateway http://localhost:5080. Test hesapları `user`, `creator`, `developer`, `moderator` ve `admin` (`@ltz.com`); parola `.env.dev` içindeki `DEV_ACCOUNTS_PASSWORD`.

| Komut | Ne yapar |
| --- | --- |
| `node start.mjs --yes` | Soru sormaz: dolu anahtarları korur, boşları geçer, e-posta ayarını değiştirmez. |
| `node start.mjs --full-catalog` | 100 oyunluk test dökümü yerine tam oyun kataloğunu yükler. |
| `node start.mjs --no-build` | İmajları yeniden derlemeden başlatır. |
| `node start.mjs --dry-run` | Dosyalara ve Docker'a dokunmadan yapılacakları gösterir. |
| `node ops/dev.mjs stop` | Tüm konteynerleri durdurur (veri korunur). |
| `node ops/dev.mjs rebuild frontend` | Frontend değişikliğinden sonra yalnız onu yeniden derler. Hızlı geliştirme için `frontend/` içinde `npx next dev -H localhost -p 5001` de kullanılabilir (önce konteyneri durdur: `docker stop ltz-dev-frontend-1`). |

**İsteğe bağlı test verisi:** Proje boş veritabanıyla açılır. Uygulamayı dolu görmek istersen, proje açıkken şu komutu çalıştır:

```powershell
node insert.mjs
```

Komut ~10 MB'lık test verisi paketini GitHub Releases'tan indirir ve SHA-256 ile doğrular. Onay aldıktan sonra veritabanlarını bu paketle yeniden kurar. Pakette 157 örnek hesap (`@example.com`) ve bunlara ait arkadaşlıklar, kütüphaneler, incelemeler, mesajlar, forum gönderileri, içerikler, etkinlikler, donanım profilleri ve bildirimler var. Örnek hesapların parolası `DEV_ACCOUNTS_PASSWORD`'dür. Mevcut verinin üzerine yazar; kendi açtığın hesaplar varsa `--replace` ister. Ayrıntı: [KULLANIM.md](KULLANIM.md).

Gerçek değerleri asla commit etme. Aşama aşama kurulum ve sık sorunlar: [ops/KULLANIM.md](ops/KULLANIM.md). Push etmeden önce kalite kapısı: `.\pre-push\pre-push.cmd full dev` veya `sh ./pre-push/pre-push.sh full dev`.

> Ayrıntılar: [ops/ops.md](ops/ops.md) · [pre-push/pre-push.md](pre-push/pre-push.md)

<p align="center"><img src="docs/assets/readme/footer.svg" width="100%" alt="In development — LTZ aktif geliştirme aşamasında. Thanks for playing!"></p>
