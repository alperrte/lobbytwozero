# admin-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- GAME-11 öncesinde Gateway rotası ve Community olay alıcısı hazırdı. Admin, Community raporuna ait giriş veya karar ucu sunmuyordu.
- V161, Community gönderi dosyalarını, olay tekilleştirmeyi, karar teslim durumunu ve yalnız eklemeli audit kaydını ekler. Admin, Community PostgreSQL'e bağlanmaz. Rapor Community'den `ContentReported` olarak gelir. Admin `HIDE` ve `RESTORE` kararlarını Auth tarafından verilmiş, Community hedefli servis token'ıyla teslim eder. Aynı karar kimliği tekrar kullanılır. Başarısız teslim beklemede kalır.
- Kullanıcı uçları `ADMIN` ve `MODERATOR` JWT rolleriyle korunur. Gerekçe zorunludur ve karar aktörü token'dan alınır. Yerel paket, V161 tabloları ve anonim 401 doğrulandı. Beş izole Admin testi, Checkstyle, PMD ve moderasyon frontend üretim derlemesi geçti. İzole teslim testinde HTTP 500 sonrasında aynı olay kimliğiyle tekrar gönderildi ve Community'nin `DUPLICATE` yanıtı kararın uygulanmış sayılmasını sağladı.
- Kalıcı yerel kabulde MODERATOR karar formu mevcut Community CSRF yardımcı işleviyle HIDE ve RESTORE gönderdi. Gateway iki kararı kabul etti ve eksik veya geçersiz CSRF başlıklarını reddetti. PostgreSQL ve audit kayıtları kararları doğruladı. Game ve Community görünürlüğü yenileme sonrasında da tutarlıydı.

## 17 Aralık 2026 — PR #232 inceleme düzeltmeleri

- Teslimat sırrı (`AUTH_ADMIN_SERVICE_CLIENT_SECRET`) boşken karar sessizce bekliyordu. Artık açılışta WARN yazılır, bekleyen karar varsa en çok 10 dakikada bir tekrarlanır ve `prod`/`production` profilinde servis açılmaz. DEV compose varsayılanı boştur; moderasyonun çalışması için DEV ENV'ine anahtar verilmelidir (ENV değişikliği kullanıcı onayı ister, burada yapılmadı).
- Yeniden deneme sınırsızdı. V162 ile `FAILED` durumu eklendi: deneme sayısı `ltz.admin.moderation.max-attempts` (varsayılan 20) değerini aşarsa karar `FAILED` olur, ERROR günlüğü yazılır ve `ux_moderation_pending_case` dizininden çıktığı için aynı vakaya yeni karar verilebilir. Vaka listesi `failedAction` alanıyla bunu gösterir.
- Vaka listesi `created_at` yerine `last_reported_at` (V162) ile sıralanır; yeni rapor alan eski vaka öne çıkar.
- Moderatör ve yönetici, yazarı kendisi olan gönderi için HIDE/RESTORE kararı veremez (403). Bu bilinçli bir çıkar çatışması kuralıdır; ekran bu vakada karar formunu göstermez.
- Açık mimari not: admin-service ilk gerçek kodunu bu PR'la aldı ve `application/service` katmanında `JdbcTemplate` ile ham SQL kullanır; controller servis kayıtlarını DTO olmadan döndürür. `docs/folder-structure.md` ile uyumu ekip onayına bırakılmıştır.

## 19 Aralık 2026 — Community yorum vakası ve rapor reddi (Nisa, kullanıcı onayıyla)

- main birleşmesinde bu dalın ayrı Admin alıcısı (`ContentReportIngestService`, `SecurityConfig`/`JwtConfig`, `V161__create_content_report_receipts.sql`) kaldırıldı; tek moderasyon yolu Hamza'nın GAME-11 altyapısıdır. İkinci güvenlik zinciri ve ikinci `/internal/events` ucu kalmadı.
- Yalnız Community için genişletildi: `/internal/events` artık `COMMENT` raporunu da vakaya çevirir (önceden `IGNORED`); karar türlerine `DISMISS` eklendi. Gönderi ve yorum aynı kimliği taşısa da ayrı vakadır. Durum geçişleri: `OPEN` → `HIDE` (RESOLVED) veya `DISMISS` (DISMISSED); `RESOLVED` → `RESTORE` (OPEN). Reddedilmiş vakaya yeni rapor gelirse vaka yeniden `OPEN` olur. Kendi içeriğine karar kuralı yorumlar için de geçerlidir.
- API: vaka listesine `targetType` ve `targetId` eklendi; `postId` geriye uyumluluk için yalnız gönderi vakasında dolu kalır. Teslim yükü `{targetType, targetId, action}` ve `aggregateId=targetId` olur. Community bu olayı değişiklik gerekmeden uygular.
- V163 yalnız CHECK kısıtlarını genişletir (veri ve tablo değişmez). V163 tahsisi `origin/main` ve tüm uzak dallarda kontrol edildi.
- Testler: `ModerationPersistenceTest` (yorum vakası, aynı kimlikli gönderi/yorum, DISMISS ve yeniden açılma, yanlış durumda 409), `ModerationControllerTest` (yorum raporu, DISMISS kararı, bilinmeyen hedef `IGNORED`), `CommunityModerationDeliveryTest` (yorum reddinin yükü).
- Ortak yönetim konsolundaki Community → Raporlar bölümü bu kuyruğu (`ModerationQueue`) gösterir; ekran yorum önizlemesini Community `GET /api/v1/community/admin/targets/COMMENT/{id}` ucundan okur.

## 20 Aralık 2026 — Donanım moderasyon hedefleri (Alper)

- hardware-service outbox aktarıcısı raporları ve yerinde verilen kararları admin-service'e, admin-service kararları da hardware-service'e teslim eder (V165, V166). Nisa'nın Content teslimi (`ltz.admin.content.url`) korunur; teslim hedefi `source_service` değerine göre community, content ya da hardware olur.
- `AUTH_HARDWARE_SERVICE_CLIENT_SECRET` ve `AUTH_ADMIN_SERVICE_CLIENT_SECRET` gerekir. auth-service `application.properties` dosyasına 3 hedef satırı eklendi (Kerem bilgilendirildi).
- V165, Nisa'nın V164 kısıtlarının üst kümesidir (üç kaynak–hedef çifti). DEV'de bu migrationlar eski numaralarla uygulanmıştı; `origin/main` birleştirmesinde yeniden numaralandırıldı. DEV geçmişi `flyway repair` ya da DB sıfırlama olmadan, yedek alınarak ve yalnız beklenen geçmişte çalışan tek transaction'lık betikle hizalandı (ayrıntı: `docs/decisions/migrations.md`, "Donanım moderasyon teslimi"). Başlangıç aktarımı 6 bekleyen kampanya raporunu kuyruğa teslim etti. Canlı Playwright E2E (5 senaryo) 2026-12-20'de PASS.

## 20 Aralık 2026 — PR öncesi revizyon (Alper, V166)

- `moderation_target_states` (V166): donanım hedefi başına en yeni uygulanmış HIDE/RESTORE kararı. Vakadan önce gelen `ModerationDecisionApplied` artık `IGNORED` değil `PROCESSED` olur ve saklanır; sırası karışan ya da gecikmiş eski karar etkisizdir. Hedef kilidi her zaman vaka satırından önce alınır.
- Community davranışı HEAD ile aynı tutuldu: reddedilmiş Community vakası her yeni raporda yeniden açılır ve teslimde her hata geçicidir. `reportedAt` karar zamanı kuralı ve 422 kalıcı ret yalnız donanım hedeflerine uygulanır.
- `moderation_actions.failure_code`: `FAILED` kararın nedeni (`ATTEMPTS_EXHAUSTED`, `HARDWARE_PRODUCT_INACTIVE`, `TARGET_REJECTED`); vaka listesinde `failureReason` olarak döner. FAILED kayıtlar silinmez.
- Testler: geçici PostgreSQL ile `ModerationPersistenceTest`, `ModerationControllerTest`, `CommunityModerationDeliveryTest` 34/34 PASS. `origin/main` birleştirmesinden sonra admin modülünün tamamı (Content testleri dahil) geçici PostgreSQL ile 44/44 PASS.

## 20 Aralık 2026 — Content haber ve haber yorumu vakaları (Nisa, kullanıcının açık izniyle)

- **V164:** `source_service` `community-service | content-service`, `target_type` + `NEWS | NEWS_COMMENT`, kaynak–hedef uyum CHECK'i, `context_id` kolonu. Community davranışı değişmedi; eski imzalar (`report(...)` 6 argüman, `Pending` 7 argüman, `CommunityModerationDelivery` 6 argüman) korundu.
- **Alım:** `/internal/events` artık `svc:content-service` + `producer=content-service` kabul eder (yalnız NEWS/NEWS_COMMENT; `NEWS_COMMENT` için `contentId` zorunlu). Token `sub` ile `producer` eşleşmezse 403.
- **Teslim:** Content vakası `ltz.admin.content.url` (varsayılan `CONTENT_SERVICE_URL`) adresine aud `content-service` token'ıyla gider; yük `{targetType: CONTENT|NEWS_COMMENT, targetId, action: REMOVE|RESTORE|DISMISS, moderatorId, moderatorRole (audit_logs), reason}`. Content 4xx (401/429 hariç) `reject` ile hemen FAILED olur (resmî duyuruda MODERATOR kararı gibi).
- **Testler:** yeni yol için otomatik test YAZILMADI; mevcut testler derleniyor, çalıştırılmadı (kullanıcı kararı). DEV: V164 uygulandı, Content raporları vaka olarak düştü; karar teslimi NOT VERIFIED (yönetici oturumu kullanılamadı).
