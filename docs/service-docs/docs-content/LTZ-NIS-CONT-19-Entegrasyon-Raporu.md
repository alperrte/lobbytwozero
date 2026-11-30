# LTZ-NIS-CONT-19 — Content-service entegrasyon ve doğrulama raporu

> Tarih: 2026-11-30 · Servis: content-service (Nisa) · Dal: `feature/content-service`
> Kod tabanı: `main` `e5dc7b17` + commit edilmemiş çalışma kopyası. Uzak `main` `d3bc8d85`'e ilerledi (yalnız hardware, frontend ve ilgili belgeler; content, event, auth, user, game ve gateway kodu değişmedi); dala alınmadı. `api.md`, `database.md` ve `er-diagram.md` deneme birleştirmesinde çakışmadı.

**Sonuç:** onaylanan content backend kapsamı kodlandı, test edildi ve belgelendi. **CONT-10 ve CONT-19 uçtan uca tamamlanmış sayılmaz:** moderasyon göndericisi ve bildirimler ortak servis aşamasındadır; misafir listesinde yazar adı, hesap silme teyitleri ve ortak dev denemesi Kerem'i bekler. `pre-push backend` bu makinede **geçmedi** (§2.3); `full dev` ve SonarQube çalıştırılmadı.

Gereksinim bazında kod ve test karşılığı: [LTZ-NIS-CONT-Tamamlama-Tablosu.md](LTZ-NIS-CONT-Tamamlama-Tablosu.md). Kararlar: [tamamlama](decisions/CONT-tamamlama-kararlari-2026-11-30.md), [entegrasyon](decisions/CONT-19-entegrasyon-kararlari.md). Arayüz: [sözleşme](LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md).

## 1. Entegrasyon matrisi

| Bağlantı | Content tarafı | Durum |
| --- | --- | --- |
| Auth → Content: JWT ve roller | `SecurityConfig`, `JwtConfig` | Tamam (gerçek servis, yalıtılmış) |
| Auth → Content: hesap silme | `AccountErasureController`, `AccountErasureService` | Content tamam; teyit ve ortak dev denemesi bekliyor (Kerem). Duyuru saklama **kapalı** |
| Content → Game | `GameServiceClient` | Tamam (gerçek servis, yalıtılmış) |
| Content → Event (yeni) | `ContentEventLinkService`, `EventServiceClient` | Tamam (gerçek servis, yalıtılmış). Event kodu, Auth izni ve ENV değişmedi |
| Gateway → Content | Ek kod yok | Tamam (gerçek Gateway, yalıtılmış) |
| Content ↔ User: yazar adı | `authorId`; arayüz birleştirir | Content tamam; misafir listesi bekliyor (Kerem) |
| Admin → Content: moderasyon | Alıcı hazır | Ortak servis aşaması |
| Content → Notification | Gönderen kod yok | Ortak servis aşaması |
| GAME-26 | Uygulanmadı | Hamza'nın kararı bekleniyor; Game entegrasyonunu engellemiyor |

Başka servisin veritabanına erişim yoktur. content'in bugünkü entegrasyonları için yeni ENV, Compose ya da Gateway route'u gerekmez (`EVENT_SERVICE_URL`, `GAME_SERVICE_URL`, `AUTH_SERVICE_URL` Compose'ta mevcuttur).

**Neden olay üretimi (outbox) yazılmadı:** bildirim için kabul edilmiş alıcı sözleşmesi, olay yükü ve Auth çifti yoktur. Bu aşamada yazılacaklar tamamlama tablosu §3'tedir.

## 2. Doğrulama (2026-11-30, son koda göre)

### 2.1 content-service izole CI kontrolü

`node pre-push/ci/backend.mjs --modules services/content-service` (gerçek ENV okumadan, geçici PostgreSQL, JDK 25): **geçti.** 418 test, 0 hata; satır coverage'ı %97,41; değişen executable satırlar %97,30 (1223/1257); Checkstyle/PMD yeni ihlal 0; Trivy bağımlılık taraması PASS (0 bulgu).

| Tür (418'in içinde) | Örnekler | Ne kanıtlar |
| --- | --- | --- |
| Mock / sahte karşı taraf | servis birim testleri, `*ControllerTest`, `ContentSecurityTest` (yerel JWKS), `GameServiceClientTest`, `GameCatalogClientWiringTest` (sahte Game) | Content'in kendi davranışı |
| Gerçek veritabanı | `*IntegrationTest`; gerçek HTTP portu + PostgreSQL: `ContentManagementHttpIntegrationTest`, `ContentCampaignAndEventLinkHttpIntegrationTest` (**sahte** Event), `ContentSafeguardsHttpIntegrationTest`, `AnnouncementRetentionHttpIntegrationTest`, `ContentProductDecisionsHttpIntegrationTest`, `AccountErasureHttpIntegrationTest` | Şema, sorgu, transaction, yetki, yanıt |

İki testin gerçekten hata yakaladığı ayrıca görüldü: EXIF yön testi düzeltmeden önce başarısızdı (40×20 kaldı); eşzamanlı kota testi kilit geçici olarak kapatıldığında 10 yerine 12 içerik oluşunca başarısız oldu (dosya sonra aynen geri yüklendi).

### 2.2 Yalıtılmış gerçek servis denemeleri (son derlemeyle) — 106/106

Jar'lar, geçici PostgreSQL ve Mailpit; anahtarlar çalıştırma başına üretildi ve yazılmadı; `.env` ve dev ortamı kullanılmadı; kaynaklar silindi. Content, Event ve Gateway loglarında token, `Authorization` başlığı ya da test e-postası bulunmadı; iki `WARN` bilerek kapatılan Game ve Event içindir.

| Deneme | Servisler | Sonuç |
| --- | --- | --- |
| Önceki entegrasyonlar (tekrar) | Auth, Content, Game, Gateway | 41/41. Moderasyon alıcısı bölümü **simülasyondur** (eksik Auth çifti yalnız o çalıştırmada tanımlanır, olayı test betiği gönderir) |
| Yazar adı, yasak, silme, içerik akışları (tekrar) | Auth, User, Content, Game, Gateway | 33/33 |
| Onaylanan yeni davranışlar | Auth, Content, Game, **Event**, Gateway | 32/32 |

Üçüncü denemenin kapsadıkları: başka yöneticinin taslağını ve yayındaki duyuruyu yönetmesi; **yayımlanmış haberin düzenlenmesi**; yöneticinin başkasının haberine dokunamaması; kendi içeriklerim ve resmî duyuru listesi; kampanya; gerçek Event ile bağlama, olmayan/bitmiş etkinlik `422`, Event kapalıyken `503`; organizatör silmesiyle etkinlik iptali sonrası duyurunun davranışı; EXIF yönü, alternatif metin, `413`; eski yöneticinin silinmesi (ayar kapalı: duyurular silinir, denetim aktörü anonimleşir).

**Denemede bulunan Auth kuralları:** `ADMIN` hesabı silinemez (`409`); rol kaldırıldıktan sonra 2FA'lı hesap silme destek talebi ve başka yöneticinin onayıyla silinir. Betik bu gerçek akışa göre düzeltildi (ilk iki çalıştırma bu adımda durdu; diğer kontroller geçmişti).

**Fixture kısayolları:** ilk `ADMIN` rolü geçici Auth veritabanında SQL ile verildi (2FA gerçek akışla kuruldu); silme bekleme süresi kısaltıldı; HTTP ve `Secure` olmayan çerez; e-posta Auth dev SMTP adaptörüyle Mailpit'e; Docker imajı yerine jar.

### 2.3 Repo pre-push

`pre-push.cmd backend`, **bütün veritabanı ayarları tek kullanımlık PostgreSQL'e yönlendirilerek** çalıştırıldı. Çalıştırmadan önce `lib/profile-env.mjs` ile doğrulandı: 22 DB ayarının hiçbiri `.env.dev`'den gelmiyordu (betik dosyayı okur; içerik ekrana ya da kayda yazılmadı). İlk denemede Türkçe yerel ayar 9 değişken adını bozmuştu; testler başlamadan düzeltildi.

| Çalıştırma | Sonuç |
| --- | --- |
| `pre-push backend` (18 modül) | **BACKEND TEST CHECK FAILED.** 17 modül test ve coverage `PASS` (content 418, event 256). `auth-service` 697 testte 1 hata (`MailpitEndToEndTest`, 15 sn bekleme aşımı). Build başarısız olduğu için betik kalite adımını **çalıştırmadı** (tablodaki `FAIL`) |
| `pre-push auth-service` (tekrar) | **FAILED.** 6 hata: geçici PostgreSQL'e bağlanırken `Read timed out` ve bunun zincirlediği bağlam hataları |
| `node pre-push/ci/backend.mjs --modules services/auth-service` | **PASS.** 697/697, yeni lint ihlali 0, Trivy 0 bulgu |
| `node pre-push/ci/lint-ratchet.mjs check` (18 modül, üretilen raporlarla) | **Yeşil:** yeni ihlal 0 (mevcut borç: social 126, community 6) |

**Yorum:** auth kodu bu çalışmada değişmedi; hata sayısı çalıştırmadan çalıştırmaya değişti ve izole CI'da kayboldu. Neden büyük olasılıkla yük altındaki yerel veritabanı bağlantısıdır (deneme sırasında dev yığını ve SonarQube açıktı); **kanıtlanmış kök neden değildir.** Bu sonuç `pre-push` geçti sayılmaz.

### 2.4 Çalıştırılmayanlar ve doğrulanamayanlar

| Ne | Gereken |
| --- | --- |
| `pre-push full dev` | Servis sahibi çalıştıracak. Testleri **dev veritabanında** koşturur; önce yedek önerilir. Dev servisleri güncel koddan yeniden build edilmiş olmalıdır |
| SonarQube taraması | Servis sahibi: `.\sonarqube\sonar.cmd scan dev` (bütün backend testlerini dev veritabanında koşturur) |
| V108 ve V109'un dev veritabanına uygulanması | content-service yeni koddan yeniden build edilince |
| Ortak dev / dağıtılmış ortam, HTTPS, `Secure` çerez | `main`, dağıtım; hesap silme için [auth req-03](auth-service/talep/req-03.md) |
| Admin ve Notification akışları | Servislerin yazılması |
| Tarayıcıda content ekranları | Content arayüzü |
| Gerçek yığında kampanya kaldırma ve etkinlik bağını kaldırma uçları | Yalnız gerçek veritabanı testlerinde sınandı |
| Oran sınırının gerçek yığında tetiklenmesi, IP sınırı | Yalnız gerçek veritabanı testlerinde; IP sınırı Gateway'de yok |
| Yanıt süresi hedefi (NFR-PERF-01) | Yük ölçümü yapılmadı |

## 3. Bekleyen ve ertelenen işler

- **Kerem:** [KEREM-TALEP-INDEKSI.md](KEREM-TALEP-INDEKSI.md) (5 madde).
- **Hamza:** [HAMZA-TALEP-INDEKSI.md](HAMZA-TALEP-INDEKSI.md) (1 madde; engel değil).
- **Ortak servis aşaması, frontend ve teslim:** [tamamlama tablosu](LTZ-NIS-CONT-Tamamlama-Tablosu.md) §3–§4.
