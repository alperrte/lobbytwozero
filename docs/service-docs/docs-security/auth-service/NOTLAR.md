# auth-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Kerem.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- Testler paylaşılan (CI) test veritabanında ikinci koşuda veri kalıntısı yüzünden kırılabilir; GitHub CI'da her koşu sıfır veritabanı açar. Yerelde `node pre-push/ci/backend.mjs` her seferinde yeni geçici veritabanı kullanır.
- 2026-11-06, Windows/JDK25: tam test koşusunda Mockito self-attach başarısız olup 18 test `Could not initialize plugin: MockMaker` ile başlayamadı. Mevcut `mockito-core` JAR'ının yalnız test koşusu için `-javaagent` olarak JVM başlangıcında yüklenmesi sorunu giderdi; JaCoCo ve testler kapatılmadı. Komut ve son tam koşu sonucu: [REQ-04-A kalite kaydı](../../docs-performance/integration/auth/auth-integration-06.md). Ortak POM veya gerçek ENV değişikliği yapılmadı.
- 2026-12-12, Windows 11/JDK 25.0.5/Docker Desktop 29: `MailpitEndToEndTest` 5/5 `ConditionTimeout` veriyor (`Verification code delivery failed`); değişiklik yapılmamış `63bdc242` kopyasında da aynı. Kök neden araştırılmadı. Diğer 699 test geçti.
- V70 uygulanmış `auth_db`, bu dosyayı içermeyen bir koddan başlatılırsa Flyway doğrulaması başarısız olabilir.

## 11 Aralık 2026 — GAME-26 servis kimlikleri (altı katılımcı)

- `game-service` → `library|review|community|content|event|lfp-service` hedefleri `game-identity:prepare|finalize|read` kapsamlarını; her katılımcı → `game-service` hedefi `game-identity:decision:read` kapsamını alır (12 yönlü iletişim). Yeni istemci: `event-service` (`AUTH_EVENT_SERVICE_CLIENT_SECRET`; boşsa kapalı).
- Performance iptal edildi: `performance-service` istemcisi ve `game-service → performance-service` hedefi kaldırıldı (`AUTH_PERFORMANCE_SERVICE_CLIENT_SECRET` artık kullanılmaz).
- Bu değişiklikler Kerem'in servisinde, kullanıcının açık GAME-26 yetkisiyle Hamza tarafından yapıldı; Kerem'in insan incelemesi BEKLİYOR.
- Doğrulama: `-Pci verify` (698 test) PASS; yeni `gameAltiKatilimciyaKimlikKapsamlariylaTokenAlirKatilimcilarYalnizKararOkur` altı yönlü iki doğrultuyu ve olumsuz eşleşmeleri sınar; gerçek Auth çok servisli koşuda 12 yön doğrulandı.

## 19 Aralık 2026 — content-service → notification-service (Nisa, kullanıcının açık izniyle)

- Yalnız tek satır eklendi: `ltz.auth.service-clients.clients.content-service.targets.notification-service=events:ingest` (haber oy/yorum bildirimleri). Hesaba bağlı değil; yeni istemci ya da yeni ENV yok (mevcut `AUTH_CONTENT_SERVICE_CLIENT_SECRET`). Diğer istemcilerin hedef/kapsamları değişmedi.
- Testler: `ServiceAudienceTokenTest#contentNotificationIcinYalnizOlayGirisiTokeniAlir` (token yalnız `aud=notification-service`, `scope=events:ingest`, rol/hesap claim'i yok; community/admin/auth hedefleri 403; yanlış anahtar 401) ve `ServiceClientPropertiesFileTest` (content'in yalnız game ve notification hedefi var). Eski "content → notification yasak" olumsuz örneği "lfp → notification yasak" ile değiştirildi (olumsuz denetim korunur).
- Doğrulama: modül `verify` PASS (716 test, kapsam politikası PASS; 2026-12-19). DEV auth-service yeniden derlenmedi. Kerem'in insan incelemesi BEKLİYOR.

## 20 Aralık 2026 — content-service ↔ admin-service (Nisa, kullanıcının açık izniyle)

- `application.properties`: `admin-service.targets.content-service=events:ingest` (haber moderasyon kararı) ve `content-service.targets.admin-service=events:ingest` (haber raporu). Başka kapsam yok, hesaba bağlı değil.
- `ServiceClientPropertiesFileTest` ve `ServiceAudienceTokenTest` beklentileri güncellendi (önceden `content → admin` 403 bekleniyordu); çalıştırılmadı. DEV'de Auth yeniden derlendi; content → admin token'ı gerçek teslimde kullanıldı.
