# GAME-26 — Tam entegrasyon, final kabul ve devir notu (11 Aralık 2026)

Sahip: Hamza. Bu tur, kullanıcının açık yetkisiyle GAME-26 kapsamındaki kalan tüm teknik işleri tamamlar: Event ve LFP katılımcı oldu, Auth 12 yönlü iletişime göre düzeltildi, Game koordinatörü altı zorunlu katılımcıya genişletildi, Community/Content yeniden incelendi, sekiz servislik gerçek ve tekrarlanabilir bir kabul koşucusu eklendi. Performance bilinçli olarak kapsam dışıdır (iptal). Hiçbir servisin ön yüz koduna dokunulmadı.

Taban: HEAD `8d790b3f`. Bu belgedeki değişiklikler commit edilmemiştir. **Bayrak `ltz.game.identity.coordination.enabled` varsayılan `false` kalır.**

## 1. Nihai mimari

| Rol | Servisler | Migration |
| --- | --- | --- |
| Koordinatör | Game | V177 (+ önceki) |
| Katılımcı (altı, zorunlu) | Library (V44), Review (V197), Community (V183), Content (V198), **Event (V118)**, **LFP (V142)** | |
| Kimlik | Auth (12 yönlü servis token iletişimi) | |
| Kapsam dışı | Performance (iptal, bilinçli); Recommendation (yalnız türetilmiş veri, güvenli) | |

Protokol: iki aşamalı prepare/finalize; karar Game'de değişmezdir. Katılımcı kümesi **operasyon başına dondurulur** (`game_identity_operation_participants`): eski dört katılımcılı operasyonlar kendi kümeleriyle kurtarılır/yeniden teslim edilir (geriye uyumlu). Kayıt tablosu (varchar(64) serbest) olduğundan yeni migration gerekmedi. Gerçek taşıma/ayırma yalnız kaynak ve hedef oyunda **her serviste sıfır referans** varsa yapılır.

Servis kapsamları: Game→katılımcı `game-identity:prepare|finalize|read` (`aud`=katılımcı); katılımcı→Game `game-identity:decision:read` (`aud=game-service`; çağıran o operasyonun kayıtlı katılımcısı olmalı). Event ve LFP servis JWT doğrulayıcıları çok-`aud`'lu token'ı reddeder (tek `aud` kuralı).

## 2. Önceki engellerin durumu

| Engel (önceki rapor) | Durum |
| --- | --- |
| Event katılımcı değil | ÇÖZÜLDÜ (V118, uçlar, koruma, 19 + 2 test) |
| LFP katılımcı değil | ÇÖZÜLDÜ (V142, uçlar, koruma, 160 test toplam) |
| `docker-compose.yml` Content secret boşluğu | ÇÖZÜLDÜ (auth/content/event ortamına satırlar; yeni değer yok, yalnız boş şablon) |
| `performance-service` Auth çiftleri | KALDIRILDI (game→performance artık 403, testli) |
| Gerçek kullanıcı girişi / Gateway kabulü | KOŞULDU (gerçek kayıt + SMTP OTP + Gateway çerez/CSRF) |
| Community/Content gerçek referansla çok servisli koşu | KOŞULDU (D grubu, altı katılımcı) |
| Süreç çökmesi senaryoları | KOŞULDU (F grubu, süreç öldürme) |
| Yükseltme (eski şemadan) | KOŞULDU (J grubu, Flyway `target` + örnek veri) |
| Community/Content/Event/LFP/Auth insan incelemesi | **BEKLİYOR** (aşağıda bildirimler) |
| DEV dağıtımı ve bayrak açma | **BEKLİYOR** (ayrı kullanıcı onayı) |

## 3. Çok servisli gerçek kabul

Çalıştırma: `node ops/game26-integration.mjs` (`--only=<grup,...>`, `--list`). Betik repoda (`ops/game26-integration.mjs`), kendi içinde yeterlidir. Tek etiketli geçici `postgres:17-alpine` ve Mailpit başlatır; `auth, game, library, review, community, content, event, lfp` için ayrı `*_it` veritabanları; sekiz servis jar'ı + `api-gateway`. Game→katılımcı trafiği, yalnız bu koşuya ait taşıma vekillerinden geçer (kesinti, kayıp ACK, 503, tutma enjekte etmek için). Sır değerleri her koşuda rastgele üretilir ve çıktıdan temizlenir. DEV kaynaklarına dokunmaz; yalnız kendi başlattığı süreç ve konteynerleri kapatır. Bayrak yalnız bu yalıtılmış yığında açıktır.

Sonuç sınıfları ayrı raporlanır: `gerçek-login` (gerçek kayıt/OTP/login, Gateway), `servis-token` (gerçek Auth'tan alınan servis token'ları), `fixture-token` (yalnız olumsuz testler), `altyapı` (yükseltme/DB).

| Koşu | Kapsam | Sonuç |
| --- | --- | --- |
| **Son tam koşu #5 (tüm gruplar A–J, tek koşu)** | A–J | **406/406 PASS** (gerçek-login 271, servis-token 72, fixture-token 7, altyapı 56; FAIL 0; temizlik hatası 0) |
| Tam koşu #3 (tüm gruplar, 361 kontrol) | A–J | 358/361: üç hata betik sorunuydu (E7 önbellek/JWKS sırası ×2, J kütüphane örnek SQL kolon adı); ürün hatası yok |
| Hedefli koşu #4 (`--only=failures,upgrade`) | E, J (düzeltilmiş betikle) | **106/106 PASS** |
| Önceki hatalar (ilk tam koşular) | Content D0 yinelenen gövde, F1 sıra, G2 denetim SQL'i | betikte düzeltildi (#3'te PASS) |

Gruplar: **A** gerçek login/yetki/Gateway sınırı; **B** 12 yönlü Auth servis kimlikleri ve olumsuz eşleşmeler; **C** başarılı 6/6 koordinasyon, replay, split, Gateway durum sorgusu; **D** altı katılımcının her birinde gerçek referans → 409 (eşleme değişmez, kullanıcı verisi korunur) ve çok katılımcılı eşzamanlı referans; **E** her katılımcı kapalı/zaman aşımı/kayıp ACK/finalize 503/Auth kesintisi (E7: Game soğuk token önbelleğiyle, Auth kapalıyken → 503, Auth dönünce yeni anahtarla başarı); **F** Game prepare sırasında, COMMITTED sonrası (Game işçisi kapalı, katılımcı çözücüleri kurtarır), ABORTED sonrası ve katılımcı PREPARED iken süreç öldürme; **G** deterministik eşzamanlılık (aynı kaynağa iki farklı anahtar: tam biri başarılı; ikinci Game örneği); **H** bayrak (kapalı → 409 `FOREIGN_REFERENCE_SAFETY_UNVERIFIED`, eksik katılımcıyla açılış reddi); **I** PostgreSQL bütünlük sorguları; **J** yükseltme.

Not (E7): Game servis token'ı önbelleğe alır; önbellek sıcakken kısa Auth kesintisi fark edilmez. Bu beklenen ve istenen davranıştır; kesinti etkisi yalnız önbellek soğukken/süresi dolunca görülür.

Bilinen sınırlamalar: Süreç düzeyinde dosya-sistemi hataları (disk dolu vb.) ve yüksek yük koşulmadı.

## 4. Test ve kalite

| Kontrol | Sonuç |
| --- | --- |
| Game `-Pci verify` | 856 test PASS, Checkstyle 0, PMD 0, coverage kapısı PASS |
| Event `-Pci verify` | 286 test PASS |
| LFP `-Pci verify` | 160 test PASS |
| Auth `-Pci verify` | 698 test PASS |
| Library / Review / Community / Content `-Pci verify` | bkz. §4.1 |
| `lint-ratchet check` (8 modül, `--base main`) | yeni ihlal 0 (Community taban 6) |
| `node --test ops/dev.test.mjs` | 100/100 PASS |
| Sonar, `pre-push`, tam `node pre-push/ci/backend.mjs` | **NOT RUN** — DEV DB ve `.env.dev` kullanırlar; kullanıcı onayı gerekir |
| Gateway | değişmedi (dahili yollar yönlendirilmez); gerçek koşuda sınır doğrulandı |

### 4.1 Library / Review / Community / Content

Tek Maven çalıştırması, `-Pci`, yalnız bu tur için açılmış geçici PostgreSQL (ayrı veritabanları sıfırdan): Library 169, Review 258, Community 541, Content 443 test, 0 hata, 0 atlanan; Checkstyle/PMD ve merkezi coverage kapısı dahil `BUILD SUCCESS`. Bu servislerin kaynak kodu bu turda değişmedi (Community/Content yeniden incelendi, değişiklik gerekmedi).

`git diff --check` temiz; yeni dosyalar LF.

## 5. Etkinleştirme hazırlık kontrol listesi (Faz 12)

| Madde | Durum |
| --- | --- |
| Altı katılımcı kodu, migration, testler | TAMAM |
| Auth 12 yön, performance çiftleri kaldırıldı | TAMAM |
| Compose/ENV şablonları (boş şablon, değer yok) | TAMAM; **DEV `.env.dev` değerleri kullanıcı tarafından üretilmeli** (`AUTH_EVENT_SERVICE_CLIENT_SECRET` yeni; `AUTH_CONTENT_SERVICE_CLIENT_SECRET` ve diğer katılımcı sırları dolu olmalı) |
| Çok servisli gerçek kabul ve yükseltme | TAMAM (yalıtılmış ortam) |
| Sahip incelemeleri: Nisa (Community V183, Content V198, Event V118), Umut (LFP V142), Kerem (Auth) | **BEKLİYOR** |
| DEV'e dağıtım (yedek + rollback etiketi, `game-dev-deploy-procedure`) | **BEKLİYOR** (kullanıcı onayı) |
| DEV'de katılımcı migration'larının uygulanması | **BEKLİYOR** |
| Bayrağın DEV'de açılması | **BEKLİYOR** (ayrı onay; varsayılan `false`) |
| Sonar/pre-push | NOT RUN (DEV kaynakları) |

### Etkinleştirme sırası (öneri)
1. Altı katılımcıyı ve Game'i bayrak KAPALI iken dağıt; migration'lar uygulansın (Library V44, Review V197, Community V183, Content V198, Event V118, LFP V142, Game V177).
2. Altı servisin de Auth istemci sırlarının dolu olduğunu doğrula (kimlik sırları kayıt dışı yönetilir; çıktıya yazma).
3. Her katılımcının sağlık ucu ve `GET /internal/.../game-identity` uçlarının (servis token'ı ile) erişilebilir olduğunu doğrula.
4. Bayrağı DEV'de aç (`LTZ_GAME_IDENTITY_COORDINATION_ENABLED=true` benzeri ENV; yeni ENV oluşturma kararı kullanıcıya aittir) ve önce **sıfır referanslı** bir test oyunuyla reassign dene.
5. İzleme: Game logunda `GAME-26 karar teslimi tekrar tekrar başarısız` WARN, katılımcılarda PREPARED engel sayısı.

### Geri alma (rollback)
- Bayrağı kapat: yeni operasyonlar 409 olur; işçi/durum/karar uçları çalışır, uçuştaki operasyonlar tamamlanır.
- Takılı PREPARING: `stale-after` sonunda Game `COORDINATOR_TIMEOUT` ile iptal eder; katılımcı çözücüleri ABORTED kararını alıp engeli kaldırır.
- Katılımcı kodu geri alınacaksa önce Game bayrağı kapatılır ve hiç PREPARED engel kalmadığı doğrulanır (`game_identity_operations`); migration'lar geri alınmaz (yalnız ek tablolar).
- Game ve imaj geri dönüşü: `game-dev-deploy-procedure` yedek/rollback etiketi.

## 6. İşletme ve müdahale (runbook)

- **Takılı PREPARING:** `stale-after` (varsayılan 2 dk) sonunda işçi iptal eder. Durum: `GET /api/v1/game/admin/identity/operations/{id}`.
- **Katılımcıda PREPARED engel kalıyor:** önce Game'de kararı doğrula. COMMITTED/ABORTED ise katılımcı çözücüsü (30 sn, 60 sn grace) engeli kendisi kaldırır. Game 404/PENDING dönüyorsa engel bilerek kalkmaz; elle müdahale yalnız kararı doğruladıktan sonra, katılımcı sahibiyle.
- **Teslim tekrar başarısız:** WARN satırı; katılımcıyı ve Auth kapsamını kontrol et.
- **Bayrağı kapatmak:** bkz. geri alma.
- **Temizlik:** idempotency ve tombstone kayıtları otomatik silinmez (bilerek); boyut/temizlik politikası ekip kararı.
- **ABORTED replay:** aynı anahtar aynı hatayı verir; yeniden deneme için yeni anahtar.

## 7. Devirler ve bildirimler

**Nisa (Community, Content, Event):** kullanıcının açık talimatıyla Community V183, Content V198 ve **Event V118** (katılımcı uçları, `EventWriter` yazma koruması, `EventService` yapıcı imzası değişti, `JwtConfig` tek-`aud` kuralı, `SecurityConfig`, testler) kod/migration/test olarak değiştirildi. Gözden geçirme bekleniyor; özellikle `EventService` yapıcı değişikliği ve `JwtConfig` kuralı.

**Umut (LFP):** **LFP V142** (katılımcı uçları, `ListingService.create` yazma koruması, `ix_lfp_listings_game`, `JwtConfig` tek-`aud` kuralı, testler) eklendi. Gözden geçirme bekleniyor.

**Kerem (Auth):** `performance-service` çiftleri kaldırıldı; `event-service` istemcisi ve 12 yönlü hedefler eklendi; testler güncellendi. `AUTH_EVENT_SERVICE_CLIENT_SECRET` yeni **boş** ENV şablonu (`.env.example`, compose, `ops/dev.mjs` üretici). Gözden geçirme bekleniyor.

**Alper (Recommendation):** yalnız bilgi; aksiyon yok. **Performance:** dokunulmadı; taşınan oyunun performans kayıtları eski kimlikte kalır (bilinen, bilinçli risk).

**Paylaşılan altyapı:** `docker-compose.yml`, `.env.example`, `ops/dev.mjs`, `ops/game26-integration.mjs`, `docs/*` güncellendi. `.env`/`.env.dev` okunmadı.
