# hardware-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Alper.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- 2026-12-17 (son kalite turu): Senkron parmak izi artık kanonik biçimde (sıralı anahtarlar, metin UUID, ISO zaman,
  sekiz donanım özelliğinin tamamı) hesaplanır; Jackson alan sırasından etkilenmez. Geçiş: dağıtımdan önce
  saklanan makbuzlar (24 sa TTL) eski biçimde özet taşır; `HardwareSyncMapper.sameRequest` bu süre boyunca eski
  özeti de kabul eder, böylece aynı içerikle gelen tekrar önceki yanıtı alır, farklı içerik 409 kalır. Yeni
  makbuzlar yalnız kanonik özetle yazılır. Dağıtımdan 24 saat sonra `LegacyFingerprint` ve `sameRequest` içindeki eski
  dal silinebilir. Senkron izin ver/geri al kendi `sync-consent` (kullanıcı, 20/dk) ve `sync-consent-peer`
  (bağlantı ucu, 120/dk) kovalarını kullanır; önizleme kovaları tükense de engellenmez. Görsel yükleme sınırı tek kaynaktan gelir: dosya `spring.servlet.multipart.max-file-size`,
  istek `max-request-size`; chunked (Content-Length'siz) yükleme de multipart sınırına takılır ve
  `HardwareChunkedUploadIntegrationTest` gerçek Tomcat ile kapsar. Gateway'de (WebMVC) ayrı gövde sınırı yoktur;
  gateway değişikliği ayrı karar ister. `conflicts()` GTIN sorgusu JSON dizisi parametresiyle çalışır (virgül/tırnak
  içeren GTIN güvenli), gerçek PostgreSQL testiyle kapsanır. Icecat aktarımı 2026-11-07 kararıyla iptal edildi
  (`docs-hardware/decisions/pc-part-dataset-import.md`); kod uyumluluk için korunur, zamanlayıcıya bağlanmaz.
- 2026-12-17: Süresi dolmuş erişim çerezi ile gelen güvenli olmayan istekler (POST/PUT/DELETE; gateway
  `Authorization` başlığını iletmez) CSRF filtresine takılıp 403 `ACCESS_DENIED` dönüyordu; istemci yalnız 401'de
  yenilediği için "işleme izin verilmedi" görünüyordu. `Authorization` başlığı olmayan `CsrfException` artık her uçta
  401 `AUTHENTICATION_REQUIRED` döner (CSRF reddi sürer); bearer ile izin eksikliği 403 `ACCESS_DENIED` kalır.
  `HardwareAuthIntegrationTest` kapsar. Hata kodu/gövde sözleşmesi `docs/api.md` HARDWARE bölümünde ayrıca tutulmadığı için değişmedi.
- 2026-12-17: BE-02/03/04 temizliği: ProblemDetail kod/mesajları `HardwareProblems` sabitlerinde toplandı;
  `DealLinkPreviewStatus`, `HardwareInvalidImageReason`, `PcPartImportOutcome` kendi dosyalarına çıkarıldı (sabit adlar
  ve JSON değerleri aynı); `Unavailable*Policy` sınıfları yalnız test kaynaklarında kullanıldığından test dizinine taşındı.
  Dış karar catch blokları (gizlilik, yorum kitlesi, cihaz, 500 işleyicisi) fail-closed kalır ve istisna sınıf adını loglar
  (mesaj/kimlik bilgisi loglanmaz). Icecat boru hattı (`OpenIcecatClient` vb.) bean olarak vardır ancak üretim kodunda
  çağıran/zamanlayıcı yoktur; yalnız okuma tarafı (`HardwareCatalogSourceRepository.load`) bağlıdır.
- 2026-12-17 (BE-07): Kampanya yorumları ve ürün yorumları yanıtlarına `authorId` eklendi; silinmiş yorumda null,
  moderasyon yanıtlarındaki gömülü yorumda her zaman null'dır. Kimlik yalnız zaten dönen kayıtlarda açılır
  (görünürlük/engel filtresi değişmedi); ad/avatar istemcide User batch ucundan çözülür. Ürün yorum listesinde
  çağıranın kendi yorumu SQL sıralamasıyla (`CASE`) ilk sırada gelir; `reviews/mine` ürün özetini tek toplu sorguyla yükler.
  Migration yok. `backend.mjs --modules services/hardware-service` EXIT 0, 744 test.
- 2026-11-12: Performance → Hardware owner profil doğrulaması gerçek servislerle kabul edildi;
  Hardware'ın `summary:read` üretim tüketicisi ve owner `performance-summary` ucu eklendi.
  Dört servisli runtime **28/28 PASS**, Hardware **609 test / %93,77** ve servis pre-push PASS.
  [Profil/özet kabulü ve sınırlar](../../docs-hardware/integration/performance-profile-summary.md).

- 2026-11-06, PR #67 sonrası: `UserServiceReviewAudiencePolicy`, REVIEW_AUTHOR ile
  profil HARDWARE gizliliğinden bağımsız hesap/engel kararı alır. Adaylar sayfa
  öncesinde aynı snapshot'ta çıkarılır; eksik/hatalı tek batch bütün dış izni kapatır.
  503 Hardware testi, %98,98 coverage ve gerçek User dahil 25 HTTP kontrolü PASS.
  Gerçek User projection=false kalır; güvenilir Social başlangıç aktarımı ayrı kabul.
  [Güncel kanıt ve sınırlar](../../docs-hardware/integration/user-review-integration.md).

- 2026-11-06: Üretim policy'leri artık `UserServiceHardwareVisibilityPolicy` ve
  `PerformanceServiceHardwareSyncDevicePolicy` istemcileridir. Her dış karar için
  yeni Auth servis token'ı alınır; bilinmeyen/erişilemeyen karar reddedilir.
  Credential DTO'su maskelidir; HTTP client/converter INFO pin'leri ve TRACE log
  regresyonu vardır. 474 Hardware testi ve 19 gerçek dört servisli HTTP kontrolü PASS.
  User güvenilir Social yansıması ve yorum UGC sözleşmesi açık kalır.
  [Güncel kanıt](../../docs-hardware/integration/hardware-user-performance.md).

- 2026-10-29: Kullanıcı JWT ömrü Hardware'da en çok 60 sn, saat toleransı 30 sn'dir.
  Auth TTL'i yükseltilirse Hardware daha uzun token'ı reddeder. Ayrı `dev+jwt` doğrulaması
  yalnız snapshot POST'unda çalışır; `svc:` kuralı değişmez.
- 2026-10-29 tarihçesi: Performance aktif cihaz/sahiplik sözleşmesi kullanıcı kararıyla ayrı iş olarak bırakıldı.
  `UnavailableHardwareSyncDevicePolicy` üretimde deny eder; cihaz Auth doğrulaması apply başarısı değildir.
- Windows Türkçe depo yolunda Mockito self-attach agent JAR'ını açamayabilir.
  Bu koşuda yalnız test JVM'leri için mevcut Mockito agent'ı ASCII geçici dizinden
  `JAVA_TOOL_OPTIONS=-javaagent:<geçici-yol>` ile başlatıldı. JaCoCo ve testler kapatılmadı.
  Gerçek ENV dosyası okunmadı/değiştirilmedi. [Kanıt ve sınırlar](../../docs-hardware/integration/auth/auth-integration-06.md).
- 2026-12-20: Outbox aktarıcısı artık olayları admin-service ve notification-service'e teslim eder.
  `AUTH_HARDWARE_SERVICE_CLIENT_SECRET` (hardware) ve `AUTH_ADMIN_SERVICE_CLIENT_SECRET` (admin kararlarının
  geri teslimi) gerekir; hardware anahtarı boşsa olaylar `PENDING` kalır. auth-service `application.properties`
  dosyasına 3 hedef satırı eklendi (Kerem bilgilendirildi). Bu, yukarıdaki eski teslim sınırlamalarının
  moderasyon olaylarına ait kısmının yerine geçer. Canlı Playwright E2E (5 senaryo) 2026-12-20'de PASS.
- 2026-12-20 PR öncesi revizyon: Pasif ürünün yorumuna admin `RESTORE` kararı artık 409 değil kalıcı 422
  `HARDWARE_PRODUCT_INACTIVE` döner; admin kararı yeniden denemez (sonsuz 409 döngüsü kapandı). 409 eşzamanlılık
  hatası geçici kalır. Outbox kotası yalnız `PENDING` kayıtları sayar; deneme hakkı biten `FAILED` kayıtlar
  silinmez, yeniden denenmez ve aktif kuyruğu tüketmez. Moderasyon detayındaki rapor öğesine `reviewId`,
  `outboxStatus` ve `deliveryStatus` eski anlamlarıyla geri eklendi (`SENT`/`FAILED` → `NOT_VERIFIED`).
