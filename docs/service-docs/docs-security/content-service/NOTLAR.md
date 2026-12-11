# content-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Nisa.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **Faz 1 (LTZ-NIS-CONT-01) uygulandı ve doğrulandı (2026-11-06):** izole PostgreSQL ile 170 test geçti; hata ve atlanan test yok. Maven `clean verify` başarılı; toplam satır coverage'ı %96,99, yeni/değişen executable satırlar %97,40; Checkstyle/PMD yeni ihlal kapısı geçti. Ayrıntı: `docs/service-docs/docs-content/LTZ-NIS-CONT-01-Rapor.md`.
- İzole CI komutunun test/coverage/kalite aşamalarından sonraki **ek Trivy bağımlılık taraması tamamlanamadı** (`Trivy execution failed; raw output withheld`). Bağımlılık taraması **NOT VERIFIED**; CI komutunun bütünü PASS değildir. Bu hata 170 başarılı servis testinden ayrıdır.
- **Faz 2 (LTZ-NIS-CONT-02) uygulandı (2026-11-06) ve teslim öncesi düzeltildi (2026-11-07):** ilk teslimde 290 test, `verify`, Checkstyle/PMD ve SonarQube (0 smell, kapsama %95,5) yeşildi; düzeltmelerden sonra **297 test geçti**, pre-push kontrolleri geçti ve SonarQube Quality Gate geçti (0 bug, 0 güvenlik açığı, 0 hotspot, 0 code smell, kapsama %95,8). Ayrıntı: `docs/service-docs/docs-content/LTZ-NIS-CONT-02-Rapor.md`.
- **Herkese açık okuma (CONT-02 ürün kararı):** yalnız `GET /contents`, `GET /contents/{id}`, `GET /contents/{id}/images/{imageId}` ve `GET /categories` anonimdir (`SecurityConfig`). Servis katmanı yalnız yayımlanmış ve silinmemiş içeriği verir; başkasının taslağı 404'tür. Geçersiz `Authorization` başlığı bu uçlarda da 401'dir. Gateway bu yolları anonim geçirir; ek Gateway ayarı gerekmedi (2026-11-29 yalıtılmış gerçek servis denemesinde akış, detay, kategori `200`).
- **İç uçlar:** yalnız `POST /internal/events` (`events:ingest`) ve `DELETE /internal/v1/accounts/{accountId}` (`account:erase`) açıktır; kalan `/internal/**` yolları `denyAll`. Gateway ikisini de yönlendirmez (2026-11-29: gerçek Gateway'de tokensız ve kullanıcı token'ıyla `404`).
- **Hesap silme (uygulandı):** yalnız `sub=svc:auth-service` ve `account_id` = yol olan servis token'ı kabul edilir; silme ve anonimleştirme tek transaction'dadır, `204` yalnız commit sonrası döner. **Gerçek Auth ile yalıtılmış ortamda doğrulandı (2026-11-29):** `content` görevi `CONFIRMED`. Dağıtılmış dev ortamında doğrulama **NOT VERIFIED**. Sınırlar: (1) `AUTH_DELETION_GRACE_PERIOD=PT0S` ile silinen hesabın süresi dolmamış access token'ı (ömrü + 30 sn sapma) silmeden sonra yeni içerik yazabilir; varsayılan 14 günlük bekleme süresinde bu pencere yoktur. (2) V107 öncesinden kalmış `source='MODERATOR_API'` satırı olan bir yerel veritabanında, o satırın karar vereni silinirken `NOT VALID` CHECK güncellemeyi reddeder; uç `500` döner, hiçbir şey silinmez ve görev `PENDING` kalır (böyle satır yazan sürüm commit edilmedi).
- **Doğrulama (2026-11-30, son kod):** izole CI (`backend.mjs --modules services/content-service`) geçti: 418 test, satır coverage'ı %97,41, değişen executable satırlar %97,30, yeni lint ihlali 0, Trivy 0 bulgu. Yalıtılmış gerçek servis denemeleri 41/41, 33/33, 32/32. `pre-push backend` (geçici veritabanı) **geçmedi**: content ve diğer 16 modül geçti, `auth-service` testleri yerel veritabanı bağlantı zaman aşımıyla düştü (Auth izole CI'da 697/697). `full dev` ve SonarQube çalıştırılmadı. Ayrıntı: `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Entegrasyon-Raporu.md`.
- **Entegrasyon kararları (2026-11-29):** yazar adı arayüzde User Service'ten birleştirilir (content yalnız `authorId` tutar ve döndürür); yasaklama yayını kaldırmaz; etkinlik duyurusu `ADMIN` tarafından elle açılır; duyuru bildirimi kitlesi Notification aşamasındadır. `docs/service-docs/docs-content/decisions/CONT-19-entegrasyon-kararlari.md`.
- **Tamamlama (2026-11-30):** her `ADMIN` resmî duyuruları yönetir; yönetici işlemleri append-only `audit_logs`'ta (V109); kampanya içeriği yalnız `ADMIN`; duyuru–etkinlik bağlantısı Event'in detay ucuyla ve yöneticinin kendi token'ıyla (token loglanmaz). JPEG EXIF yönü uygulanır, aynı anda en çok 2 görsel işlenir. **Resmî duyuru saklama ayarı `ltz.content.erasure.retain-official-announcements=false`: Auth sahibinin teyidi (auth req-03 §1B) gelmeden açılmaz.** Content migration aralığında yalnız V110 boştur. Karar: `docs/service-docs/docs-content/decisions/CONT-tamamlama-kararlari-2026-11-30.md`; tablo: `docs/service-docs/docs-content/LTZ-NIS-CONT-Tamamlama-Tablosu.md`.

## Kesinleşen kararlar (LTZ-NIS-CONT-01)

- **Resmî duyuru:** `ANNOUNCEMENT` oluşturma ve yayımlama yalnız `ADMIN`. `MODERATOR` yetkisi kapsamında içeriği **yayından kaldırabilir** (CONT-10, sonraki faz); duyuru oluşturamaz. Kayıtlı kullanıcılar kendi `NEWS` içeriklerini yayımlayabilir (CONT-09, sonraki faz).
- **MVP limitleri:** kullanıcı başına saatte 10 yeni içerik (silinenler dahil, silme kotayı sıfırlamaz), aynı anda 20 etkin taslak, içerik başına 6 görsel (2 MiB, 6000 px, 12 milyon piksel).
- **Yayın asgarisi:** başlık en az 5, gövde en az 30 karakter; baştaki/sondaki boşluklar sayılmaz; yalnız yayın sırasında uygulanır, taslak kaydetmeyi engellemez (`ContentPublishRules`). Özet için asgari yok.
- **Görsel depolama:** `content_db` içinde `bytea` (`docs/SECURITY.md` §13'e Content Service kararı olarak işlendi).
- **Silme:** tek transaction'da `contents` satırına silme işareti, `content_translations` ve görsellerin kalıcı silinmesi, parmak izinin nötrlenmesi; saklama süresi 0 gün.
- **Hesap silme politikası:** kullanıcının taslakları, yayımlanmış içerikleri ve önceden silinmiş içeriklere ait kalan kayıtlar kalıcı silinir (yayımladığı haberler de kaldırılır). Uygulama ayrı görevdir.

## Kesinleşen kararlar (LTZ-NIS-CONT-02)

- **Yayın:** ön moderasyon yok; sahibi `POST /{id}/publish` der demez yayındadır. `ANNOUNCEMENT` yalnız `ADMIN` yayımlar. Yayın kuralları tüm dillerdeki çeviriler için denetlenir ve yayımlanmış içeriğin metni değişirken yeniden uygulanır. **Yayımlanmış içerik sahibi tarafından düzenlenebilir** (varsayılan karar; metin, kategori, kaynak, oyun, çeviri, görsel).
- **Öne çıkarma yalnız `ADMIN`** (`PUT/DELETE /{id}/featured`); yalnız yayımlanmış içerik; işlemi yapan yönetici ve zaman kaydedilir.
- **Kategoriler sabit liste** (V103 ile 14 kayıt; platform + konu), yönetim ucu yok; içerik başına en çok 5 kategori (çoka-çok `content_category_assignments`).
- **Arama ILIKE benzeri "içerir"** (`lower(...) like`, `%`/`_`/`!` kaçışlı, bağlı parametre); ayrı search-service yok. İçeriğin tüm dillerinde aranır. V105 ile `pg_trgm` + GIN indeksleri (başlık, özet, gövde) eklendi; sorgu `lower(sütun) like lower(:q)` biçimindedir ve indeksi kullanabilir (gerçek PostgreSQL'de `EXPLAIN` ile doğrulandı; `set enable_seqscan=off` altında üç indeks de planda). 2 karakterlik aramalar trigram üretmez, sıralı taramaya düşer. `create extension pg_trgm` için servis kullanıcısında veritabanı `CREATE` yetkisi gerekir (eklenti PostgreSQL 13+ `trusted`); yetki yoksa DB sahibi eklentiyi bir kez elle açmalıdır.
- **Kaynak bağlantısı** yalnız `https://`; sunucu o adrese asla istek atmaz (SSRF yok); DB'de CHECK ile de zorlanır.
- **Oyun ilişkisi** game-service `POST /api/v1/game/games/batch` ile transaction dışında doğrulanır; game-service cevap vermezse 503 ve ilişki yazılmaz.
- **Silme** artık kategori bağlantılarını ve kaynakları da kalıcı siler, öne çıkarmayı kaldırır.
- **Görsel önbelleği:** tüm görsel yanıtları `Cache-Control: no-store` (önceki `public, max-age=300` kararı geri alındı). Her istekte içeriğin yayımlanmış ve silinmemiş olduğu yeniden denetlenir; silinen/kaldırılan içeriğin görseli aynı URL'de hemen 404 verir (Gateway üzerinden de doğrulandı).

## Kesinleşen kararlar (LTZ-NIS-CONT-03)

- **Durum (2026-11-07, moderasyon akışı düzeltmesi sonrası):** `mvn test` 365 test ile geçti; `mvn verify`, Checkstyle/PMD ve SonarQube bu düzeltmeden sonra yeniden çalıştırılmadı (sahibi çalıştıracak). Önceki sürümün sonuçları (364 test, Sonar) bu sürümün doğrulaması değildir. V107 henüz dev veritabanına uygulanmadı. Ayrıntı: `docs/service-docs/docs-content/LTZ-NIS-CONT-03-Rapor.md`.

- **Moderasyon (düzeltildi):** doğrudan moderatör yazma ucu kaldırıldı; kaldırma/geri alma yalnız admin-service'in `ModerationActionTaken` olayıyla (`POST /internal/events`) uygulanır. Olay yükü kararı veren kullanıcının admin-service'ce doğrulanmış rolünü (`moderatorRole`) taşır. Her karar `content_moderation_actions`'a (gerekçe, karar veren, rolü, zaman, olay) yazılır; geçerli durum `contents.removed_*` kolonlarındadır. Geçmiş okuma (`GET`) salt okunurdur ve yalnız `MODERATOR`/`ADMIN`'e açıktır.
- **Resmî duyuru:** oluşturma/yayın/değiştirme/silme yalnız `ADMIN`; rolü sonradan alınan yazar da değiştiremez. Moderasyon olayında da content-service içerik türünü kendi DB'sinden okuyup zorlar: `ANNOUNCEMENT` için `REMOVE` ve `RESTORE` yalnız `moderatorRole=ADMIN` ile uygulanır; `MODERATOR` kararı 403 ile reddedilir (içerik, geçmiş ve inbox değişmez).
- **İçerik Üreticisi:** yalnız yüksek kotalar (30/saat, 50 taslak); yetki genişlemez.
- **Servis token'ı:** `/internal/events` için `svc+jwt`, `aud=content-service`, `scope=events:ingest`, `sub=svc:admin-service` (community deseni). Auth'ta bu çift **tanımlı değildir** (2026-11-29: gerçek Auth `403 SERVICE_AUDIENCE_FORBIDDEN`); admin-service göndericisi yoktur. Alıcı, çift simüle edilerek gerçek Auth token'ıyla doğrulandı; admin-service ile entegrasyon **NOT VERIFIED**.
- **Olay çıkışı yok:** outbox, `ContentPublished`/`ContentRemoved`/`ContentReported` broker kararına bırakıldı; kaldırılan içeriğin sahibi bildirim almaz.

## Açık noktalar

- **Oran ve gövde sınırı (2026-11-30):** kullanıcı başına yazma sınırı (görsel 30/saat, bağlama 20/dk, yönetici 120/dk, diğer 60/dk; `infrastructure/security/WriteRateLimitInterceptor`, bellekte, tek örnek) ve yeni içerik kotası (veritabanında, eşzamanlı isteklerde aşılamaz); multipart dışı gövde en çok 256 KiB. IP bazlı sınır Gateway'e aittir (Alper); content'in anonim okumaları için Gateway sınırı **yoktur**.
- **Metin düz metindir** (HTML/Markdown yorumlanmaz); zengin metin kararı verilirse allowlist sanitizer gerekir (`docs/SECURITY.md` §5).
- **Parmak izi Türkçe `I`/`ı` farkını eşitlemez** (`Locale.ROOT` küçük harf): "AYNI" ile "Aynı" mükerrer sayılmaz. Kabul edilebilir sınır; gerekirse Türkçe katlama eklenir.
- **Görsel alternatif metni (2026-11-30, V108):** isteğe bağlı `altTr`/`altEn`, yalnız yükleme sırasında; sonradan düzenlenemez.
- **Arama harf katlaması** yalnız veritabanının `lower()` fonksiyonuyla yapılır (sütun ve desen). Gözlem (postgres:17-alpine, `en_US.utf8`, libc): `İ`→`i`, `I`→`i`, `ı` değişmez. `istanbul`/`İstanbul`/`ISTANBUL` eşleşir; **noktasız `ı` ile `I` eşleşmez** (`ışık` ≠ `Işık`/`IŞIK`). Önceki sürümde Java `toLowerCase` ile ikinci bir katlama vardı ve `İ` aramaları kaçırıyordu (`İ` → `i` + birleştirici nokta); kaldırıldı. Farklı collation/ICU kullanan bir sunucuda davranış değişebilir.
- **Kullanım hakkı (CONT-16):** kaynak adı/bağlantısı/tarihi tutulur ve gösterilir; içerik kullanım hakkı denetimi bir politika/moderasyon konusudur, serviste otomatik denetim yoktur.
- **Olay/outbox yok:** yayın, öne çıkarma ve silme olayları üretilmez (broker kararı bekliyor); notification-service entegrasyonu yok.
- **Kendi içeriklerim (2026-11-30):** `GET /api/v1/content/me/contents`; yönetici için `scope=OFFICIAL`.

## 11 Aralık 2026 — GAME-26 katılımcı uçları (Hamza tarafından eklendi; Nisa gözden geçirecek)

- Content, Game'in kimlik koordinasyonuna katılımcıdır (prepare/finalize/durum, migration **V198**, kullanıcı onaylı numara; Content'in V110'u boştu, ancak kullanıcı V198'i seçti). Kullanıcının açık talimatıyla Hamza ekledi; servis sahibi Nisa'dır. Sayılan ilişki `contents.game_id` (tüm durumlar).
- Yazma engeli `ContentMetadataService.linkGame` içindedir. Mevcut testler (`ContentMetadataServiceTest`, `AccountErasureIntegrationTest`, `ContentModerationIntegrationTest`, `ContentPublicationLifecycleIntegrationTest`) yeni bağımlılığa uyarlandı.
- **Yeni ENV önerisi (onay bekliyor):** `AUTH_CONTENT_SERVICE_CLIENT_SECRET`. Content'in Auth'tan servis token almasını sağlar (`AuthServiceTokenClient`). Tanımsızsa çözücü pasif kalır ve engel kendiliğinden kalkmaz (fail-closed); engel yalnız Game'in finalize çağrısıyla kalkar. Gerçek değer repoya yazılmaz.
- Doğrulama: izole PostgreSQL ile `-Pci verify` PASS (443 test). Gerçek Auth + Game + katılımcılar ortak kabulü, Sonar ve DEV dağıtımı NOT VERIFIED.
