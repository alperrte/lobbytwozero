
# LTZ — Flyway Migration Numaralandırma Planı

## ALPER
- V1–V10       → HARDWARE-SERVICE
- V191        → HARDWARE-SERVICE (2026-11-07 açık kullanıcı onayı; GPU kaynak kategorisi için kullanıldı)
- V192        → HARDWARE-SERVICE (2026-11-08 açık kullanıcı onayı; yarım yıldız değerlendirme puanı için kullanıldı)
- V193        → HARDWARE-SERVICE (2026-11-08 açık kullanıcı onayı; bilgisayar profili kasa rengi için kullanıldı)
- V194        → HARDWARE-SERVICE (2026-11-29 açık kullanıcı onayı; Kampanya forumu tabloları için kullanıldı)
- V195        → HARDWARE-SERVICE (2026-11-29 açık kullanıcı onayı; Kampanya gönderi görselleri için kullanıldı)
- V196        → HARDWARE-SERVICE (2026-11-30 açık kullanıcı onayı; Kampanya oy yönü için kullanıldı)
- V203        → HARDWARE-SERVICE (2026-12-20 açık kullanıcı onayı; `V203__hardware_moderation_delivery.sql` moderasyon teslimi, inbox ve audit kısıtları için kullanıldı; ilk tahsis V200'dü, V200–V202 `main`'de Content'e verildiği için V203 oldu). **Uyarı:** Hardware'ın sonraki migration'ı V203'ten büyük olmalıdır (Flyway `outOfOrder` kapalı); V204 ve sonrası için tahsis verilmedi
- V11–V20      → RECOMMENDATION-SERVICE
- V21–V30      → PERFORMANCE-SERVICE

## HAMZA
- V31–V40      → GAME-SERVICE (aktif başlangıç zinciri, 10 migration; tamamı kullanıldı)
- V171–V180    → GAME-SERVICE (2026-10-24 açık kullanıcı onayı; V171–V179 kullanıldı; V178 Steam başarımları, V179 yarım yıldız puan projeksiyonu; V180 boş)
- V41–V50      → LIBRARY-SERVICE (V41–V44 kullanıldı; V44 GAME-26 katılımcı kaydı, V45–V50 boş)
- V51–V60      → REVIEW-SERVICE (V51–V60 dolu)
- V197        → REVIEW-SERVICE (2026-12-11 açık kullanıcı onayı; GAME-26 katılımcı kaydı için kullanıldı). **Uyarı:** Review'un sonraki migration'ı V197'den büyük olmalıdır; V197 uygulanmış veritabanlarına daha küçük numara eklenemez (Flyway `outOfOrder` kapalı)
- V199        → REVIEW-SERVICE (2026-12-17 açık kullanıcı onayı; `V199__allow_half_star_ratings.sql` — oyun puanı 0,5 adımlı `numeric(3,1)` oldu, 0,5–10 CHECK). **Uyarı:** Review'un sonraki migration'ı V199'dan büyük olmalıdır (Flyway `outOfOrder` kapalı); V200–V202 Content'e verildi (aşağıya bakın), V203 2026-12-20'de Hardware Service'e tahsis edildi (bkz. ALPER), V204 ve sonrası için tahsis verilmedi

## KEREM
- V61–V70      → AUTH-SERVICE (V66: yaş doğrulaması, V67: yaş doğrulaması yönetici geri alma, V68: tanınan tarayıcılar `known_devices`, V69: `accounts.status_changed_at`, V70: `auth_notification_outbox`; aralık doldu, yeni Auth migration'ı için ekip kararı gerekir)
- V71–V80      → USER-SERVICE (V71–V78 kullanıldı; V78 oyuncu türü sınırı 5, V79–V80 boş)
- V81–V90      → MAIL-SERVICE

## NISA
- V91–V100     → COMMUNITY-SERVICE
- V181–V190   → COMMUNITY-SERVICE (2026-11-07 açık kullanıcı onayı; V181–V189 kullanıldı, V190 boş; V183 GAME-26 katılımcı kaydı; V184 aşağı oy, V185 moderasyon denetim kaydı; V186 forum konusu başlığı, V187 oyun başına tek forum, V188 forum takibi `forum_follows`, V189 gönderi repost sayacı `posts.repost_count`)
- V101–V110    → CONTENT-SERVICE (V101–V109 kullanıldı; V110 boş ama **kullanılamaz**: V198 ve V200 uygulandığı için daha küçük numara eklenemez (Flyway `outOfOrder` kapalı). Ertelenmiş bildirim işi (`outbox_events`) 2026-12-19'da V200 ile geldi)
- V198        → CONTENT-SERVICE (2026-12-11 açık kullanıcı onayı; GAME-26 katılımcı kaydı için kullanıldı). **Uyarı:** V198 uygulanmış veritabanına sonradan V110 eklenirse Flyway "resolved migration not applied" hatasıyla content-service açılmaz (`outOfOrder` kapalı; CI boş veritabanı kullandığı için yakalamaz). Bildirim migration'ı V198'den büyük, ekip onaylı yeni bir numara almalı ya da V198 numarası Nisa ile yeniden kararlaştırılmalıdır (2026-12-19 kapandı: bildirim outbox'ı V200 ile geldi; V110 artık kullanılmamalıdır)
- V200        → CONTENT-SERVICE (2026-12-19 açık kullanıcı onayı, Nisa: "V200 tek dosya"; `V200__add_news_votes_comments_outbox_and_genres.sql` — haber oyları, yorumlar, bildirim outbox'ı, GENRE kategorileri; 2026-12-20: haber/yorum raporları ve yorum moderasyon kaydı aynı dosyaya, hiçbir kalıcı veritabanına uygulanmadan önce eklendi). **Uyarı:** Content'in sonraki migration'ı V200'den büyük olmalıdır (Flyway `outOfOrder` kapalı); V201 Content'e verildi (aşağıya bakın)
- V201        → CONTENT-SERVICE (2026-12-20 açık kullanıcı onayı, Nisa: "V201 kullan"; `V201__make_content_source_url_optional.sql` — `content_sources.url` NOT NULL kısıtı kaldırıldı, haber kaynağı bağlantısı isteğe bağlı). **Uyarı:** Content'in sonraki migration'ı V201'den büyük olmalıdır (Flyway `outOfOrder` kapalı); V202 Content'e verildi
- V202        → CONTENT-SERVICE (2026-12-20 açık kullanıcı onayı, Nisa; `V202__move_publication_date_to_content_and_optional_source_title.sql` — haber başına tek isteğe bağlı yayın tarihi, kaynak adının isteğe bağlı olması). Yerel servis migration klasörlerinde ve `origin/main` üzerinde V202 çakışması bulunmadı. Eski `source_date` değerleri korunur; ilk dolu tarih haber alanına aktarılır. V200/V201 değiştirilmedi.

**V202 DEV uygulaması (2026-12-20):** `content_db` yedeği `%TEMP%\ltz-content-v202-before-20261220.dump` dosyasına alındı; `pg_restore -l` başarılı. Yeni Content imajı derlendi ve yalnız Content konteyneri yeniden oluşturuldu. Flyway V202 `success=true`; `contents.source_publication_date` tipi `date`, `content_sources.title` nullable. Uygulama sonrası 2 içerik ve 1 kaynak satırı mevcut; `/actuator/health` 200. Kullanıcı isteğiyle otomatik test ve Maven verify çalıştırılmadı.

**V201 DEV uygulaması (2026-12-20):** Önce `content_db` özel biçimli yedeği depo dışındaki `%TEMP%\ltz-content-v201-before-20261220.dump` dosyasına alındı ve `pg_restore -l` ile okunabildiği doğrulandı. Flyway geçmişi uygulama öncesi V200, uygulama sonrası başarılı V201; `information_schema.columns` artık `content_sources.url` için `is_nullable=YES` gösteriyor. Migration yalnız NOT NULL kısıtını kaldırdı; mevcut satırlar silinmedi. Content servisi yeni imajla açıldı, `/actuator/health` 200. Kullanıcı isteğiyle otomatik testler, Maven verify ve E2E çalıştırılmadı.
- V111–V120    → EVENT-SERVICE (V111–V120 kullanıldı; V118 GAME-26 katılımcı kaydı, V119 oylama tabloları (EVT-20), V120 outbox + hatırlatma kayıtları (NOT-EVT); **aralık DOLU**)

## UMUT
- V121–V130    → SOCIAL-SERVICE
- V131–V140    → MESSAGING-SERVICE
- V141–V150    → LFP-SERVICE (V141–V142 kullanıldı; V142 GAME-26 katılımcı kaydı, V143–V150 boş)

## ORTAK SERVİSLER
- V151–V160    → NOTIFICATION-SERVICE (V151–V157 kullanıldı: V151 bildirim, inbox ve silinmiş hesap tabloları + mesaj bildirimi (Umut), V152 arkadaşlık bildirim türleri (Umut), V153 etkinlik bildirim türleri (Nisa), V154 topluluk bildirim türleri (Nisa), V155 topluluk yorum bildirimlerinin ayrılması (Nisa), V156 haber bildirim türleri (Nisa, 2026-12-19), V157 donanım kaldırma bildirim türleri (Alper, 2026-12-20); V158–V160 boş)
- V161–V170    → ADMIN-SERVICE (V161–V166 kullanıldı; V162 teslimat deneme sınırı ve vaka sıralaması, V163 Community yorum vakası ve rapor reddi (Nisa), V164 Content haber ve haber yorumu vakaları (Nisa, 2026-12-20), V165 donanım moderasyon hedefleri (Alper, 2026-12-20; V164 kısıtlarını koruyarak genişletir), V166 donanım hedef durumları ve karar hata kodları (Alper, 2026-12-20); V167–V170 boş)

Bu iki ortak servisin migration sorumlusu,
geliştirmeye başlanmadan önce belirlenmelidir.

---

## Migration Kuralları

### Haberler → Topluluk — Content V200 ve Notification V156, 2026-12-19

- **Onay:** Content için tek dosya V200 kullanıcı (Nisa) tarafından açıkça seçildi ("V200 tek dosya"). Notification ve Auth'ta yalnız haber bildirimi entegrasyonu için değişiklik izni açıkça verildi ("Notification-service ve Auth-service üzerinde haber bildirimlerinin çalışması için gerekli değişiklikleri yapmana izin veriyorum ... Migration numaralarını güncel tahsislerle karşılaştır ve çakışma olmadığını doğrula").
- **Çakışma denetimi (2026-12-19, `origin/main` 4c910229):** depoda ve `origin/main`'de başka hiçbir serviste V200 ya da V156 yok; V200'den büyük numaralı migration yok. Content'te son kullanılan V198'di (V199 Review'a ait, Content klasöründe yok); V200 > V198 olduğundan Flyway `outOfOrder` kapalıyken uygulanır. Notification'da son kullanılan V155'ti; V156 aralık içindedir (V151–V160).
- **Content V200** (`V200__add_news_votes_comments_outbox_and_genres.sql`): yalnız ekleme/genişletme, veri silinmez. `contents` tablosuna `upvote_count`, `downvote_count`, `comment_count` (`integer NOT NULL DEFAULT 0`, ≥ 0 CHECK); yeni tablolar `content_votes` (PK `(content_id, user_id)` = kişi başına tek oy, yön `UP|DOWN` CHECK), `content_upvote_notices` (ilk yukarı oy bildirimi kaydı), `content_comments` (uuid PK, `version`, durum `VISIBLE|DELETED|REMOVED` CHECK, tek seviye `parent_id`; `author_id` REF), `outbox_events` (durum `PENDING|SENT|FAILED` CHECK); `content_categories.kind` CHECK'i `GENRE` ile genişletildi ve 17 tür kategorisi sabit kimlikle eklendi. Content içi tablolar `contents`'e FK + `ON DELETE CASCADE`; kullanıcı kimlikleri başka servise ait olduğu için FK değil REF. Eski V110 ayrılması bu dosyayla anlamını yitirdi (V110 eklenmemelidir).
- **Notification V156** (`V156__add_news_notification_types.sql`): yalnız `notifications` CHECK kısıtlarını genişletir — tür `NEWS_UPVOTED | NEWS_COMMENTED`, hedef türü `NEWS` — ve okunmamış birleştirme indeksini `ux_notifications_unread_target ... WHERE read_at IS NULL AND type NOT IN ('POST_COMMENTED', 'NEWS_COMMENTED')` olarak yeniden kurar (haber yorumu da topluluk yorumu gibi ayrı satırdır; indeks daraldığı için mevcut veriyle çakışamaz). Yeni tablo/kolon yok; mevcut türler ve satırlar aynen korunur.
- Uygulanmış hiçbir migration değiştirilmedi. Temiz PostgreSQL'de Flyway + `ddl-auto=validate` ile doğrulandı (content ve notification modül `verify`, 2026-12-19).

### Content V200 eki ve Admin V164 — haber raporlama ve moderasyonu, 2026-12-20

- **Onay:** Kullanıcı (Nisa) Content entegrasyonunun tamamlanması için Admin, Auth ve Notification'da gerekli değişikliklere ve DEV güncellemesine açıkça izin verdi ("Admin-service üzerinde değişiklik gerekiyorsa bunun için ayrıca izin istemene gerek yok. Yalnızca Content entegrasyonu için gerekli değişiklikleri yap.").
- **V200 eki:** `content_reports` (uuid PK, `version`; hedef `NEWS|NEWS_COMMENT`, gerekçe 8 değerli CHECK, durum `OPEN|RESOLVED|DISMISSED` CHECK; `UNIQUE (reporter_id, target_type, target_id)`; `content_id` FK `ON DELETE CASCADE`; `reporter_id`/`target_author_id` REF) ve `content_comment_moderation_actions` (değişmez karar kaydı; `REMOVE|RESTORE`, rol `MODERATOR|ADMIN`, gerekçe 1–500; yorum ve içerik FK `ON DELETE CASCADE`). V200 değiştirildi çünkü **hiçbir kalıcı veritabanına uygulanmamıştı** (DEV `content_db` başı V198'di; depo dışında kopyası yok) ve kullanıcı Content şemasının tek dosya V200 olmasını seçmişti. V200 uygulandıktan sonra (2026-12-20 itibarıyla DEV'de uygulandı) bu dosya artık **değiştirilmez**; Content'in sonraki değişikliği yeni tahsis ister.
- **Admin V164** (`V164__allow_content_news_cases.sql`, aralık V161–V170; son kullanılan V163; `origin/main` ve tüm uzak dallarda V164–V170 yok): `moderation_cases.source_service` CHECK'i `community-service | content-service`, `target_type` CHECK'i `POST | COMMENT | NEWS | NEWS_COMMENT`; kaynak–hedef uyum kısıtı `ck_moderation_cases_source_target`; yeni boş bırakılabilir `context_id uuid` (haber yorumu vakasında haber; REF). Mevcut satırlar ve V161–V163 aynen kalır.
- **DEV (2026-12-20):** `content_db`, `notification_db`, `admin_db` ve `auth_db` `pg_dump` ile yedeklendi; auth, content, notification ve admin `--no-deps` ile yeniden derlendi. Flyway başları: content V200, notification V156, admin V164, auth V70 (değişmedi). Mevcut veri korundu.

### Donanım moderasyon teslimi — Hardware V203, Admin V165–V166, Notification V157, 2026-12-20

- **Onay ve numaralar:** Kullanıcı (Alper) 2026-12-20'de `origin/main` birleştirmesi sırasında şu yeniden numaralandırmayı açıkça
  onayladı: Hardware V200 → V203, Admin V164 → V165, Admin V165 → V166, Notification V156 → V157. Neden: aynı numaralar
  `main`'de Content (V200–V202), Admin (V164) ve Notification (V156) tarafından kullanılmıştı. Birleştirmeden önce depoda ve
  `origin/main`'de V203, V165, V166 ve V157'nin boş olduğu doğrulandı. `main`'deki hiçbir migration değiştirilmedi.
- `V203__hardware_moderation_delivery.sql` (hardware): outbox türleri ve `UNROUTED` durumu, `hardware_review_reports` rapor
  durumu ve çözüm zamanı, `hardware_inbox_events` tablosu ve yeni audit action'ları. İçerik eski V200 ile aynıdır.
- `V165__allow_hardware_moderation_targets.sql` (admin): Nisa'nın V164 kısıtlarının üst kümesidir. `source_service`
  `community-service | content-service | hardware-service`, `target_type` `POST | COMMENT | NEWS | NEWS_COMMENT |
  HARDWARE_REVIEW | DEAL_POST`; `ck_moderation_cases_source_target` üç kaynak–hedef çiftiyle yeniden kurulur;
  `inbox_events.report_id` boş bırakılabilir olur (karar uygulandı olaylarının rapor kimliği yoktur). V164 aynen kalır.
- `V166__hardware_target_states_and_failure_codes.sql` (admin): `moderation_target_states` tablosu (donanım hedefi başına en yeni
  uygulanmış HIDE/RESTORE kararı) ve `moderation_actions.failure_code` kolonu (yalnız FAILED kararda: `ATTEMPTS_EXHAUSTED`,
  `HARDWARE_PRODUCT_INACTIVE`, `TARGET_REJECTED`). Mevcut satırlar değişmez.
- `V157__add_hardware_moderation_notification_types.sql` (notification): Nisa'nın V156'sının üst kümesidir. Türler
  `HARDWARE_REVIEW_REMOVED | DEAL_POST_REMOVED` ve hedefler `HARDWARE_PRODUCT | DEAL_LIST` eklenir; `NEWS_UPVOTED`,
  `NEWS_COMMENTED`, `NEWS` korunur. Okunmamış birleştirme indeksi `POST_COMMENTED`, `NEWS_COMMENTED`,
  `HARDWARE_REVIEW_REMOVED` ve `DEAL_POST_REMOVED` türlerini hariç tutar.
- Temiz PostgreSQL'de Flyway + `ddl-auto=validate` ile doğrulandı (2026-12-20, geçici test veritabanı): admin modülü 44/44,
  notification modülü 63/63, `HardwareSchemaMigrationTest` 4/4.
- **DEV onarımı (2026-12-20):** DEV'de bu dosyalar eski numaralarla (hardware V200, admin V164–V165, notification V156)
  uygulanmıştı; `main`'in Admin V164 ve Notification V156 içerikleri eksikti. `flyway repair`, DB sıfırlama ve volume silme
  kullanılmadı. `admin_db`, `notification_db` ve `hardware_db` önce `pg_dump -Fc` ile yedeklendi. Her DB için tek
  transaction içinde, yalnız beklenen geçmiş bulunduğunda çalışan (aksi halde iptal eden) bir betik hazırlandı: eksik
  `main` şeması (admin `context_id` ve kaynak–hedef kısıtı, notification haber türleri) uygulandı, geçmiş satırları
  yeni sürüm, dosya adı ve checksum değerlerine taşındı. Betikler önce yedekten açılan kopyalarda çalıştırıldı; şema temiz
  migrate ile karşılaştırıldı ve Flyway 12.4.0 `validate` her üç kopyada başarılı oldu (bekleyen migration yok). Ardından
  DEV'e uygulandı; mevcut moderasyon vakaları ve bildirimler korundu.


### User V78 — oyuncu türü sınırı 5, 2026-12-14

- `V78__allow_five_player_types.sql`, V71'deki `ck_user_profiles_player_types` kısıtını kaldırıp `cardinality(player_types) <= 5`
  ile yeniden ekler (önceki sınır 2). Kayıtlı profiller en çok 2 tür taşıdığı için veri değişmez. V71 dosyası korunur.
  Uygulama tarafı: `PlayerType.MAX_PER_PROFILE = 5`, frontend `MAX_PLAYER_TYPES = 5`. Kalan boş numaralar V79–V80.

### Recommendation V13 — katalogdan oyun önerileri, 2026-11-30

- `V13__allow_catalog_game_recommendations.sql`, favori türü olmayan kullanıcıların katalog önerilerinde `matched_genres` dizisinin boş olmasına izin verir. Önceki kayıtlar ve V12 dosyası korunur. Kalan boş numaralar V14–V20.

### Recommendation V12 — owner geçmişi ve geri bildirim, 2026-11-14

- TASK 2 öncesi aktif klasörde yalnız V11 vardı. İlk boş V12 seçildi:
  `V12__create_personal_recommendation_history.sql`; kalan boş numaralar V13–V20.
- Owner run, kanonik game_id REF içeren item ve tekil feedback tabloları; yerel FK/CASCADE,
  CHECK ve tarih/owner indeksleri ekler. V11 veya başka servis migration'ı değişmedi.
- Gerçek PostgreSQL testlerinde quota rollback, retention, ownership ve eşzamanlı feedback
  doğrulanır. Gerçek DEV/production history değiştirilmedi; canlı deploy/migration yapılmadı.
- [TASK 2 kanıtı](../../docs-recommendation/testings/task-02-tests.md).

### Performance V25 — oyuncu deneyimi paylaşımı, 2026-11-30

- `V25__create_performance_experiences.sql`: `performance_experiences` tablosu (onaylı, dondurulmuş donanım özeti,
  durum/FPS/çözünürlük CHECK'leri, `(user_id, client_request_id)` tekilliği, keşif indeksi) ve
  `erase_performance_account` fonksiyonuna deneyim silmesi eklenir. V26–V30 boştur.

### Recommendation V11 — motor çalışma analitiği, 2026-11-14

- TASK 1 öncesi Recommendation migration klasörü boştu; ilk boş V11 seçildi:
  `V11__create_recommendation_observations.sql`. V12–V20 boştur.
- Yalnız recommendation_db içinde kullanıcı/hedef içermeyen teknik gözlem tablosu,
  sayım/durum CHECK'leri, çalışma kimliği PK ve tarih indeksi ekler. Mevcut migration değiştirilmez.
- Temiz disposable PostgreSQL 17'de Flyway/JPA, constraint, eşzamanlı tekilleştirme ve retention
  testleri vardır. Canlı DB history okunmadı; DEV/production migration/deploy/reset yapılmadı.
- [TASK 1 kanıtı](../../docs-recommendation/testings/task-01-tests.md).

### Game Service Steam durum kolonları ve fiyat kaynağı — 2026-11-10 (yeni migration numarası harcanmadı)

- Steam durum alanları (`games.free`, `coming_soon`, `adult`, `delisted_at`; hepsi nullable, null = bilinmiyor) **V31**'in `games` tablo tanımına, `game_price_quotes.source`
  kısıtı (`('ITAD','STEAM')`) **V173**'ün tablo tanımına eklendi. Önce ayrı V176/V177, sonra tek V176 olarak yazılmıştı; **kullanıcı kararıyla ve AGENTS.md'deki
  "uygulanmış migration'a dokunma" kuralına BU SEFERLİK istisnayla** ilgili tablo tanımlarına taşındı ve V176 dosyası silindi. V176–V180 boş kaldı.
- **Bedeli (bilerek kabul edildi):** V31 ve V173 dosya içerikleri değiştiği için Flyway checksum'ları değişti. Etkisi: (a) DEV veritabanında `flyway_schema_history`
  V31 → `867753708`, V173 → `-1752023504` olarak güncellendi ve 176 satırı silindi (kolonlar ve kısıt zaten vardı; yedek alındı); (b) **eski bir dump'ı (V175 ve öncesi,
  eski checksum'lı) yüklemiş herkes, yeni kodu çekince `Migration checksum mismatch` hatası alır** — çözüm yeni dump'ı `--replace` ile yüklemektir
  (`ops/game-catalog.md`); (c) yeni dump bu checksum'larla alınır.
- **Tarihsel fixture** (`src/test/resources/db/history/game-service-v173`, SHA256SUMS ile kilitli) değişmedi; eşdeğerlik testleri tarihsel veritabanına yalnız bu dört kolonu
  test amaçlı ekler (`MigrationSchemaSupport.STEAM_STATUS_COLUMNS`). `MigrationArchitectureTest` ALTER istisnası yalnız V174'tür; dosya sayısı 15.
- Doğrulama: `GameReleaseStatusMigrationTest` (temiz zincir, kolonlar boş başlar, kaynak kısıtı yalnız ITAD ve STEAM), `GameLocalizedDescriptionMigrationTest`,
  `MigrationArchitectureTest`, `MigrationTransferTest`, `MigrationTransferApplicationTest`.
- **Gelecek için ilke:** uygulanmış migration değişikliği yeniden yapılmaz; yeni şema değişikliği yeni numarayla yazılır. Migration sayısını azaltmanın doğru yolu canlıya
  çıkmadan hemen önce tek başlangıç dosyasına indirmektir (baseline squash).

### Community → Notification ve Admin entegrasyonu — Notification V154 ve Admin V161, 2026-12-18

- Kullanıcı (Nisa) ortak servislerde (Notification, Admin) yalnız Community entegrasyonu için değişiklik yapma yetkisini açıkça verdi ve Admin yönünü onayladı ("Admin Service'e yalnızca Community ContentReported olaylarını kabul edecek entegrasyonu ekle. V161 migration numarasının uygunluğunu kontrol et.").
- **Notification V154** (`V154__add_community_notification_types.sql`, aralık V151–V160; son kullanılan V153): yalnız `notifications` CHECK kısıtlarını genişletir — tür `POST_UPVOTED | POST_DOWNVOTED | POST_COMMENTED`, hedef türü `POST`. Yeni tablo/kolon yok; `commentId`/`reply` mevcut `params` jsonb kolonunda tutulur. Mevcut türler aynen korunur.
- **Admin V161** (`V161__create_content_report_receipts.sql`, aralığın ilk numarası): klasörde migration yoktu ve DEV `admin_db` yalnız Flyway geçmiş tablosunu içeriyordu, bu yüzden V161 uygun. Yeni tablolar `content_report_receipts` (rapor alındı kaydı; durum kolonu ve kişisel veri yok) ve `inbox_events` (`eventId` tekilleştirmesi). ALTER yok.
- DEV'e uygulandı (2026-12-18; yalnız `notification_db` ve `admin_db`, yedek alındıktan sonra). Uygulanmış hiçbir migration değiştirilmedi.
- **2026-12-19 — Admin V161 (`create_content_report_receipts`) geri çekildi:** main'de aynı numarayla Hamza'nın `V161__create_community_moderation.sql` dosyası vardı. Bu dosya main'e hiç girmedi; numara değiştirilerek geçiştirilmedi, çünkü iki dosya `inbox_events` tablosunu farklı yapıyla kuruyor ve ikinci bir moderasyon modeli oluşturuyordu. Ayrıntı: "Community moderasyonu Admin altyapısına taşındı — Admin V163".

### Community moderasyonu Admin altyapısına taşındı — Admin V163, 2026-12-19

- Kullanıcı (Nisa) main birleşmesinde Hamza'nın Admin moderasyon altyapısını esas almayı, yorum moderasyonu ve rapor reddini bu altyapıya Community için eklemeyi ve V163'ü güncel tahsis doğrulandıktan sonra kullanmayı onayladı.
- **Tahsis kontrolü:** `origin/main` ve tüm uzak dallarda Admin klasöründe yalnız V161 (`create_community_moderation`) ve V162 vardı; hiçbir dalda V163 yoktu. Başka servislerde de tekrarlanan numara yok.
- **Admin V163** (`V163__allow_community_comment_cases_and_dismiss.sql`): yalnız CHECK kısıtlarını genişletir — `moderation_cases.target_type` `POST | COMMENT`, `moderation_cases.status` `OPEN | RESOLVED | DISMISSED`, `moderation_actions.action` `HIDE | RESTORE | DISMISS`. Tablo, kolon ve veri değişmez; V161/V162 aynen kalır.
- Community'deki V185 `community_moderation_actions` tablosu silinmez (uygulanmış migration); artık yalnız forum gizleme/açma kararlarının denetim kaydıdır.

### Topluluk yorum bildirimlerinin ayrılması — Notification V155, 2026-12-18

- Kullanıcı (Nisa) bu görevde Notification Service'te yalnız Community yorum/yanıt davranışını değiştirme yetkisini açıkça verdi.
- **Notification V155** (`V155__separate_community_comment_notifications.sql`, aralık V151–V160; son kullanılan V154): okunmamış bildirim birleştirme kısmi UNIQUE indeksini `ux_notifications_unread_target (user_id, type, target_id) WHERE read_at IS NULL AND type <> 'POST_COMMENTED'` olarak yeniden kurar. Böylece her yorum/yanıt ayrı satır olur; mesaj, arkadaşlık, etkinlik ve oy bildirimleri eskisi gibi birleşir. Tekrar işleme `uq_notifications_user_event (user_id, source_event_id)` ve inbox ile engellenir. Mevcut satırlar değişmez (eski birleşik yorum bildirimleri olduğu gibi kalır); indeks daraldığı için yeniden kurulum mevcut veriyle çakışamaz.

### Event → Notification bildirim entegrasyonu — Event V120 ve Notification V153, 2026-12-15 (main birleşmesiyle 2026-12-17 güncellendi)

- Kullanıcı (Nisa) Event ve Notification servislerinde bu entegrasyon için değişiklik yetkisini açıkça verdi; Notification yalnız V151–V160 aralığını kullanır.
- **Event V120** (`V120__create_outbox_and_event_reminders.sql`, Event aralığının SON numarası): yeni tablolar `outbox_events` (docs/database.md §2.4; durumlara ek olarak `DISCARDED`: teslim anında geçersizleşen hatırlatma gönderilmeden kapatılır) ve `event_reminders` (PK `(event_id, user_id, starts_at)`, FK `events` on delete cascade). ALTER yok. **Event aralığı V111–V120 artık dolu:** sonraki Event şema değişikliği için ekip kararıyla yeni aralık gerekir.
- **Notification V151 çakışması (2026-12-17):** Event dalında bağımsız yazılmış bir `V151__create_notification_tables.sql` (`inbox_events`, `notifications`, `notification_preferences`) vardı; main'de aynı numarayla Umut'un ortak bildirim şeması (mesaj bildirimleri) ve V152 (arkadaşlık türleri) birleşti. Birleşmede **main'in V151 ve V152'si aynen korundu**; Event dalındaki V151 ve tercih tablosu (`notification_preferences`) kaldırıldı. Event bildirimleri main şemasına yeni migration ile eklendi.
- **Notification V153** (`V153__add_event_notification_types.sql`): yalnız `notifications` CHECK kısıtlarını genişletir — tür `EVENT_REMINDER | EVENT_CANCELLED | EVENT_UPDATED`, hedef türü `EVENT`. Yeni tablo/kolon yok; etkinlik bilgisi mevcut `params` jsonb kolonunda tutulur.
- **DEV notu:** DEV `notification_db` Event dalının eski V151'ini (checksum farklı) uyguladı. Main şemasıyla açılmadan önce yalnız bu veritabanı için sahibin onayıyla bir düzeltme gerekir (Flyway checksum uyuşmazlığı); onay alınmadan `flyway repair` veya sıfırlama yapılmaz.
- Main'de uygulanmış hiçbir migration değiştirilmedi.

### GAME-26 kimlik koordinasyonu — Event ve LFP katılımcı migration'ları, 2026-12-11 (tam entegrasyon turu)

- Kullanıcı, GAME-26 kapsamında Event, LFP ve Auth'ta değişiklik yapma yetkisini açıkça verdi ("Event, LFP, Auth, Community, Content ve gerekli paylaşılan altyapı değişiklikleri için açık yetki veriyorum; yalnızca GAME-26 kapsamındaki değişiklikler için").
- **Event V118** (`V118__create_game_identity_operations.sql`, Event aralığı V111–V120; son kullanılan V117): yalnız yeni tablo `game_identity_operations`; mevcut `ix_events_game_id` (V114) yeniden kullanılır.
- **LFP V142** (`V142__create_game_identity_operations.sql`, LFP aralığı V141–V150; son kullanılan V141): yeni tablo `game_identity_operations` + yeni indeks `ix_lfp_listings_game (game_id)` (V141'deki `game_id` indeksi yalnız OPEN ilanlar içindir; kapalı/süresi dolmuş ilanlar da referans sayıldığından tüm satırlar için indeks gerekir).
- Her ikisi de ALTER içermez; uygulanmış hiçbir migration değiştirilmedi. Katılımcı tablolarının şeması Library V44 ile aynıdır.
- Game'in koordinatör tabloları (V177) değişmedi: `game_identity_operation_participants.participant` serbest biçimli ad olduğundan altı katılımcıya genişleme **migration gerektirmedi**; eski (dört katılımcılı) operasyonların kümesi satırlarda dondurulmuştur.
- DEV/üretim veritabanlarına uygulama YAPILMADI.

### GAME-26 kimlik koordinasyonu — katılımcı ve koordinatör migration'ları, 2026-12-11

- GAME-26 (dış kimlik REASSIGN/SPLIT koordinasyonu) beş serviste yeni, bağımsız tablolar ister. Hiçbiri mevcut tabloyu değiştirmez (yalnız yeni tablo ve yeni indeks; ALTER yok).
- **Kullanıcı onayı (2026-12-11):** Review için **V197**, Content için **V198** numaraları kullanıcı tarafından açıkça seçildi ("Review V197, Content V198").
  Review'un V51–V60 aralığı doludur (V60 sonuncu). Content'in V101–V110 aralığında V110 dosya olarak boştur ama ertelenmiş bildirim işine (`outbox_events`) ayrılmıştır; kullanıcının açık kararıyla yine de V198 kullanıldı. V198 uygulandıktan sonra V110 eklenemez (Flyway `outOfOrder` kapalı); bildirim migration'ı için ekip onaylı daha yüksek numara gerekir. V199 ve sonrası için o tarihte tahsis verilmedi (sonradan V199 Review'a, V200–V202 Content'e, V203 Hardware'a tahsis edildi; güncel liste dosyanın başındadır). Review'da da aynı kural: sonraki migration V197'den büyük olmalıdır.
- Kendi aralığındaki numaralarla yazılanlar: **Library V44** (`V44__create_game_identity_operations.sql`, Library aralığı V41–V50), **Community V183**
  (`V183__create_game_identity_operations.sql`, Community ek aralığı V181–V190), **Game V177** (`V177__create_game_identity_coordination.sql`, Game aralığı V171–V180).
- Her katılımcıda tablo `game_identity_operations` (operasyon gövdesi, durum PREPARED/REJECTED/COMMITTED/ABORTED, karar sürümü, referans sayıları); Library'de ek `ix_library_entries_game`,
  Community'de `ix_posts_game_id_all` / `ix_forums_game_id_all`, Content'te `ix_contents_game_id_all` indeksleri vardır (hepsi `if not exists`/yeni indeks, tablo değişmez).
  Game'de `game_identity_operations` ve `game_identity_operation_participants` (kalıcı karar, idempotency anahtarı, kiralama/çit, katılımcı teslim durumu).
- Uygulanmış hiçbir migration değiştirilmedi. `MigrationArchitectureTest` dosya sayısını 17'ye ve V177'yi bilir; `PriceMarketDemandMigrationTest` hedefi 176'ya, `GameReleaseStatusMigrationTest` toplamı 17'ye sabitlendi.
- DEV/üretim veritabanlarına uygulama YAPILMADI; her servis kendi imajıyla dağıtıldığında Flyway uygular (dağıtım ayrı onay ister).

### Game Service V176 kullanımı — 2026-11-12 (fiyat pazarı talebi)

- Game'in V171–V180 aralığından sıradaki boş numara kullanıldı. **V176** `V176__create_game_price_market_demand.sql`: yeni `game_price_market_demand` tablosu
  (pazar ve gün başına okuma sayacı; UUID PK, `version`, (ülke, para birimi, gün) tekil, ülke/para birimi/okuma sayısı CHECK; FK ve kişisel veri yok). Mevcut tablolara
  dokunmaz (ALTER yok). Amaç: ITAD kotası dar olduğundan 13 pazarın hepsini sürekli yenilemek yerine yalnız talep gören pazarları arka planda yenilemek (`docs/api.md` GAME fiyat bölümü).
- **Dikkat (eski silinmiş V176 ile karıştırma):** 10 Kasım 2026'da yazılıp silinen ve içeriği V31/V173 tablo tanımlarına taşınan V176 dosyası bununla ilgisizdir. DEV
  `flyway_schema_history`'de 176 satırı o gün silinmişti; yeni V176 farklı ad ve farklı içeriktir, çakışma yoktur.
- Doğrulama: `PriceMarketDemandMigrationTest` (dolu V175 → V176, kısıtlar, ikinci çalıştırma işlemsiz), `MigrationArchitectureTest` (dosya sayısı 16), `GameLocalizedDescriptionMigrationTest`
  (hedef 175'e sabitlendi), `GameReleaseStatusMigrationTest`.

### Game Service V174–V175 kullanımı — 2026-11-08

- Game'in V171–V180 aralığından sıradaki boş numaralar kullanıldı (V173'ten sonra V174, V175). V41 başka servise (Library) aittir ve DEV `game_db`
  zaten V173'te olduğundan Flyway daha düşük numarayı reddederdi; bu yüzden V41 kullanılmadı.
- **V174** `V174__add_game_parent_relation.sql`: `games.parent_game_id` (self-FK `ON DELETE SET NULL`), kendine bağlanma ve DLC dışı kayıt kısıtları,
  ana oyunun MAIN_GAME olmasını zorlayan tetikleyici, MAIN_GAME'liğini kaybeden ana oyunun DLC bağını koparan tetikleyici ve kısmi indeks.
  Kullanıcı onayıyla 2026-11-08'de DEV'e uygulandı (önce yedek alındı).
- **V175** `V175__create_game_localized_descriptions.sql`: yeni `game_localized_descriptions` tablosu (dile göre açıklama; (oyun, dil) tekil, oyun
  silinince cascade). Mevcut tablolara dokunmaz. İzole PostgreSQL testleri (dolu V174 → V175 yükseltme, kısıtlar, tekillik, cascade) geçti;
  kullanıcı onayıyla 2026-11-08'de DEV'e uygulandı (önce yedek alındı, eski imajın V175'li şemayla uyumu izole PostgreSQL'de doğrulandı).
- Her iki migration yeni bir şema yükseltmesidir; "başlangıç zincirinde ALTER yok" kuralı V31–V40 ve V171–V173 için aynen sürer
  (`MigrationArchitectureTest` yalnız V174'ü ALTER için muaf tutar). Uygulanmış migration dosyaları değiştirilmedi.

### Hardware Service V196 — Kampanya oy yönü (upvote/downvote), 2026-11-30

- Kampanya kartı ve detayında yeşil upvote / kırmızı downvote için kullanıcı V196'nın Hardware Service'e alınmasını açıkça
  onayladı ("1. yi yapmanı onaylıyorum"). Yalnız V196 tahsis edildi; V197 ve sonrası için tahsis verilmedi.
- `V196__add_hardware_deal_vote_direction.sql`: `hardware_deal_votes.direction` (`varchar(4) NOT NULL DEFAULT 'UP'`,
  CHECK `UP|DOWN`) ve `hardware_deal_posts.downvote_count` (`integer NOT NULL DEFAULT 0`, CHECK ≥ 0) kolonlarını ekler.
- Üretilmiş `popularity_score` ifadesi `(upvote_count - downvote_count) * 2 + comment_count` olur.
- Mevcut oylar `UP` kalır ve mevcut gönderilerin puanı değişmez. Kullanıcı başına gönderide tek oy kuralı aynıdır.
- V1–V10 ve V191–V195 dosyaları değiştirilmedi.
- Bu karar diğer servislerin tahsislerini değiştirmez; numaralandırma sahibi ekip bilgilendirilmelidir.

### Hardware Service V195 — Kampanya gönderi görselleri, 2026-11-29

- Kampanyalar sayfası görsel yükleme entegrasyonu için kullanıcı V195'in Hardware Service'e alınmasını açıkça onayladı
  (bayt içeriği `hardware_db` içinde `bytea`). Yalnız V195 tahsis edildi; V196 ve sonrası için tahsis verilmedi.
- `V195__create_hardware_deal_post_images.sql`: gönderi başına tek isteğe bağlı görsel tutan `hardware_deal_post_images`
  tablosunu ekler (PK = FK `post_id`, `ON DELETE CASCADE`; mime yalnız `image/jpeg|image/png`; boyut ≤ 2 MiB,
  kenar ≤ 6000 px, toplam ≤ 12 MP; `size_bytes = octet_length(content)`; `version` önbellek anahtarıdır).
- Aynı dosya `hardware_deal_audit.ck_hardware_deal_audit_action` CHECK'ini `PUT_POST_IMAGE` ve `DELETE_POST_IMAGE`
  ile genişletir (V194 dosyası değiştirilmedi; kısıt yeni migration ile yeniden tanımlandı).
- Mevcut gönderiler görselsiz kalır; geriye dönük uyumludur. V1–V10, V191–V194 değiştirilmez.
- Bu karar diğer servislerin tahsislerini değiştirmez; numaralandırma sahibi ekip bilgilendirilmelidir.

### Hardware Service V194 — Kampanya forumu (kullanıcı gönderileri), 2026-11-29

- Kampanyalar sayfası kullanıcı gönderili forum olarak çalışacağından kullanıcı açıkça V194'ün alınmasını onayladı
  ("izin veriyorum sendeyiz"). Yalnız V194 Hardware Service'e tahsis edildi; V195 ve sonrası için tahsis verilmedi.
- `V194__create_hardware_deal_forum.sql`: `hardware_deal_posts`, `hardware_deal_comments`, `hardware_deal_votes`,
  `hardware_deal_reports` ve append-only `hardware_deal_audit` tablolarını ekler. Mevcut tablolar ve V1–V10, V191–V193
  değiştirilmez. Eski `hardware_campaigns` (admin kataloğu) olduğu gibi kalır.
- Bu karar diğer servislerin tahsislerini değiştirmez; numaralandırma sahibi ekip bilgilendirilmelidir.

### Hardware Service V193 — Bilgisayar profili kasa rengi, 2026-11-08

- LTZ Atölyesi (Bilgisayarlarım) kasa rengini profile kaydetmek için kullanıcı açıkça V193'ün alınmasını onayladı
  ("v193 ü al konteynırı yenile ve migrations.md'yi güncelle"). Yalnız V193 Hardware Service'e tahsis edildi;
  V194 ve sonrası için tahsis verilmedi.
- `V193__add_hardware_profile_case_color.sql`, `hardware_profiles` tablosuna `case_color varchar(16) NOT NULL DEFAULT 'BLACK'`
  kolonunu ve `ck_hardware_profiles_case_color` CHECK'ini (`BLACK`, `WHITE`, `GRAPHITE`, `RED`) ekler. Mevcut profiller
  `BLACK` alır; V1–V10, V191 ve V192 değiştirilmez.
- Bu karar diğer servislerin tahsislerini değiştirmez; numaralandırma sahibi ekip bilgilendirilmelidir.

### Hardware Service V192 — Yarım yıldız değerlendirme puanı, 2026-11-08

- V1–V10 dolu olduğundan kullanıcı açıkça V192'nin alınmasını onayladı ("Evet, V192'yi al").
  Yalnız V192 Hardware Service'e tahsis edildi; V193 o tarihte tahsisli değildi (aynı gün ayrıca onaylandı, yukarıya bakın).
- `V192__allow_half_star_review_ratings.sql`, `hardware_reviews.rating` kolonunu `integer`'dan `numeric(2,1)`'e çevirir ve
  CHECK'i "1–5 arası, 0,5 adımlı" olarak yeniden tanımlar. Mevcut tam sayı puanlar kayıpsız dönüşür; V1–V10 değiştirilmez.
- Bu karar diğer servislerin tahsislerini değiştirmez; numaralandırma sahibi ekip bilgilendirilmelidir.

### Hardware Service V191 — GPU kaynak kategorisi, 2026-11-07

- V1–V10 dolu olduğundan kullanıcı açıkça “191'i al migrations.md'yi güncelle” dedi.
  Yalnız V191 Hardware Service'e tahsis edildi (V192 daha sonra, 2026-11-08'de ayrıca onaylandı).
- `V191__allow_gpu_catalog_sources.sql`, kaynak tablosunun kategori CHECK'ine GPU ekler.
  V1–V10 değiştirilmez; mevcut ürün UUID'leri ve tüm referanslar korunur.
- Bu karar Game V171–V180 ve Community V181–V190 tahsislerini değiştirmez.
- [GPU aktarım kanıtı](../../docs-hardware/reports/pc-part-gpu-import.md).

### Hardware Service V10 — PC Part Dataset, 2026-11-07

- Gerçek aktif klasör ve yerel hardware_db history V1–V9 olarak doğrulandı.
  Son boş V10, `V10__add_pc_part_dataset_import.sql` için kullanıldı.
- V1–V9 değişmedi. V10 kaynak provider CHECK'ini genişletir, kaynak commit'ini
  ve teknik import sonuç tablosunu ekler. Ürün/yorum/profil verisi silinmez.
- V1–V10 artık doludur. Sonraki şema değişikliği için ekipçe ek aralık gerekir;
  başka servisin numarası kullanılmaz. Eski V10 forum rezervasyonu bu açık
  kullanıcı veri aktarımı talimatıyla geçersizdir.
- [Karar ve komutlar](../../docs-hardware/decisions/pc-part-dataset-import.md).

### Community Service ek tahsisi — 2026-11-07

- Community Service'in V91–V100 aralığındaki 10 numaranın tamamı kullanılmıştır.
  Kullanıcının açık onayıyla **V181–V190 Community Service'e tahsis edildi**.
  İlk boş numara `V181__add_game_content_types.sql` için kullanıldı. `V182__create_user_block_markers.sql`
  (COM-21, social engelleme olaylarının sırasını koruyan yerel işaret tablosu) ikinci numaradır; V183–V190 boştur.
- V181, GAME-11 kapsamında `posts` tablosuna `content_type` ve `title` ekler.
  Eski gönderilere geriye dönük tür atanmaz; uygulanmış V91–V100 dosyaları değiştirilmez.
- Bu tahsis Game Service'in V171–V180 ek aralığını veya V1–V170 içindeki diğer
  servis tahsislerini değiştirmez. Aşağıdaki 2026-10-24 ve 2026-10-21 tarihli
  “V181–V190 tahsis edilmemiştir” ifadeleri kendi tarihlerindeki durumu anlatır;
  **güncel tahsis bu bölümdür**.
- 2026-12-18: `V184__add_post_downvotes.sql` (`post_likes.vote` UP/DOWN, varsayılan UP — mevcut beğeniler yukarı oy olur; `posts.downvote_count`) ve
  `V185__create_moderation_actions.sql` (`community_moderation_actions` denetim tablosu) eklendi. İkisi de yalnız ekleme yapar;
  uygulanmış dosyalara dokunulmadı. DEV `community_db`'ye uygulanmadı (DEV konteyneri eski derleme). Kalan boş numaralar V186–V190.
- 2026-12-18: `V186__add_forum_topic_titles.sql` — `ck_posts_title` kısıtı yeniden tanımlandı: başlık türlü içerikte **ya da forum konusunda**
  (`forum_id` dolu) bulunabilir; başlıksız eski konular geçerli kalır (geriye dönük uyumlu, veri değişmez). Konu listesinin son etkinliği için
  `comments (post_id, created_at desc) where status = 'VISIBLE'` kısmi indeksi eklendi. `V187__unique_forum_per_game.sql` — aynı oyuna
  ikinci forum açılmasını `uq_forums_game_id` kısmi UNIQUE indeksiyle (`game_id is not null`) engeller; yinelenen kayıt varsa migration
  açık hata mesajıyla durur, veriye dokunmaz (önce elle çözülmesi gerekir). Kalan boş numaralar V188–V190.
- 2026-12-18: `V188__create_forum_follows.sql` — forum takibi: `forum_follows (forum_id FK forums RESTRICT, user_id REF, created_at)`,
  bileşik PK `(forum_id, user_id)` (mükerrer takip yok) ve `ix_forum_follows_user_created_at (user_id, created_at desc, forum_id desc)`.
  Yalnız yeni tablo ekler; mevcut veri değişmez. Kalan boş numaralar V189–V190.
- 2026-12-18: `V189__add_post_repost_count.sql` — "En fazla yeniden paylaşılan" sıralaması için `posts.repost_count integer not null default 0`
  (`ck_posts_repost_count >= 0`), mevcut görünür repostlardan geri doldurma, sayacı aynı işlemde güncelleyen `posts_maintain_repost_count()`
  tetikleyicisi (repost ekleme, durum değişimi ve fiziksel silme; yalnız `VISIBLE` repost sayılır) ve sıralama indeksleri
  `ix_posts_visible_like_count`, `ix_posts_visible_repost_count` (`(sayaç desc, created_at desc, id desc) where status = 'VISIBLE'`).
  Mevcut satırların başka kolonu değişmez. Kalan boş numara V190.
- V181'in izole PostgreSQL testinde V100 sonrası yükseltme ve eski gönderilerin
  korunması doğrulandı. Bu onay gerçek DEV/production veritabanına migration
  uygulama, Flyway `repair`/`baseline` veya veri sıfırlama izni değildir.

### Güncel Game Service ek tahsisi ve hesap silme hazırlığı — 2026-10-24

- **V173 kullanıldı (2026-11-05, GAME-24 / GAME-04 indirim filtresi):**
  `V173__create_game_price_cache.sql`, ITAD fiyat snapshot'larını, pazar bazlı
  yenileme durumunu ve tek worker kiralamasını ekler. Kullanıcının ITAD seçimi ve
  şablon/Compose için `ITAD_API_KEY` onayı bu oturumda alındı. Aktif klasör V31–V40,
  V171, V172 kontrol edilerek ilk boş V173 seçildi. Mevcut migration değiştirilmedi;
  gerçek DEV'e migration/deploy uygulanmadı. Kalan numaralar V174–V180'dir.
  Tarihsel fixture'daki V173 özel feedback'tir ve aktif V173 fiyat migration'ı ile
  karıştırılmamalıdır. Tarihsel eşdeğerlik testleri V40'ta, V172 puan yükseltmesi
  target=172'de kalır; fiyat tabloları yeni ITAD/PostgreSQL testlerinde doğrulanır.

- Kullanıcının açık talimatıyla **V171–V180 Game Service'e yeniden tahsis edildi**.
  Aşağıdaki 2026-10-21 tarihli ek aralık iptali kayıtları tarihseldir; güncel tahsis bu bölümdür.
  O tarihte V181–V190 tahsis edilmemişti; 2026-11-07 Community tahsisi için yukarıya bakın.
  V1–V170 içindeki diğer servis aralıkları değişmez.
- Tahsis öncesi aktif klasör kontrol edildi: yalnız V31–V40 vardı. İlk boş numara
  V171 seçildi: `V171__enable_controlled_account_erasure.sql`. Aktif zincir artık
  V31–V40 + V171'dir. Tarihsel fixture V171–V173 bu zincire dahil değildir.
  Eski 13 dosyalı DB geçmişiyle numara çakışabileceğinden bu tahsis, eski ortamda
  otomatik repair/baseline/yeniden numaralandırma izni anlamına gelmez.
- Hesap silme incelemesinde V34 `game_identity_audit_immutable` ve V35
  `game_admin_audit_immutable` trigger'larının hem UPDATE hem DELETE'i engellediği doğrulandı.
  Bu nedenle aktörleri nil UUID'ye çevirme önerisi mevcut şemada migration olmadan uygulanamaz.
- İlk aşamada politika onaysız olduğu için yalnız güvenlik ve bekleme davranışı geliştirildi.
  **Sonraki açık kullanıcı bildirimiyle Kerem'le ortak kararın alındığı teyit edildi:**
  hesaba ait içerik/medya bağlantısı/not/feedback/grant silinir; audit ve alan kilidi
  kayıtları korunur, ilgili aktörler nil UUID olur; ilgili nullable metinler NULL,
  NOT NULL evidence `[silinen hesap: metin kaldırıldı]` olur. Regex ile metin temizlenmez.
- V171 migration'ı veri silmez/anonimleştirmez; yalnız özel transaction bağlam tablosu,
  dar audit istisnası ve `erase_game_account_data(uuid)` fonksiyonunu tanımlar.
  Veri temizliği yalnız yetkili iç endpoint çağrıldığında tek transaction'da yapılır.
  Normal audit UPDATE/DELETE yasak kalır. PUBLIC'a fonksiyon veya bağlam DML yetkisi verilmez.
- Başkasının grant'ında revoked_by NULL yapılınca mevcut revoked_at CHECK'i bozulur;
  revoke edilmiş satırda nil UUID kullanılır ve revoked_at korunur. Uygun nullable
  editör/moderatör alanları NULL yapılır; başkasının içeriği silinmez.
- Game ancak temizleme ve son REF kontrolü tamamlanınca `204` döner. Geçici kilit/süre
  hatası veya eksik temizlikte `503 ACCOUNT_ERASURE_PENDING` ile Auth yeniden dener.
  Library/Review henüz kişisel veri tablosu taşımadığı için kendi güvenli uçlarında `204` döner.
- Bu çalışma gerçek DEV'e migration/deploy uygulamadı. Tarihsel şema eşdeğerliği testleri
  V40 sınırında tutulur; V171 yükseltmesi ve veri güvenliği ayrı PostgreSQL testleriyle doğrulanır.
- **V172 kullanıldı (2026-11-05, GAME-04/05/15):** `V172__create_game_rating_projection.sql` Review'ın
  imleçli dışa aktarma ucundan beslenen LTZ puan projeksiyonunu (`game_rating_projection`) ve tek satırlı
  tarama durumunu (`game_rating_sync_state`) ekler. Numara, yukarıdaki V171–V180 tahsisinin bir sonraki boş
  numarasıdır (aralık uydurulmadı; kullanıcı onayı oturumda alındı). Kalan boş numaralar V173–V180'dir.
  Devir notundaki (`docs-review/REVIEW_GAME_SERVICE_DEVIR.md`) "V31–V40 doldu, numara ekip kararı" ifadesi bu
  güncel tahsisten önceki durumu anlatır. V172 yalnız ekleme yapar (ALTER yok), veri silmez veya anonimleştirmez;
  `AccountErasureMigrationTest` V171 yükseltmesini `target=171` ile, V172'yi `RatingProjectionMigrationTest` ayrı doğrular.
- Tablo ilişkileri, kısıtlar ve karar bekleyen öneriler:
  [Game Auth entegrasyon belgesi §13](../../docs-Game%20Service/LTZ-HAM-GAME-04-Auth-Entegrasyonu.md#13-hesap-silme-veri-envanteri-ve-karar-raporu--2026-10-24).

### Game Service başlangıç zinciri ve yeniden numaralandırma kararı — 2026-10-21

Kullanıcının açık ve öncelikli talimatıyla Game Service başlangıç kaynakları yeniden
düzenlenmiştir. Bu, aşağıdaki genel uygulanmış migration değişmezliği kuralına yalnız
bu çalışma için verilen istisnadır; diğer servisleri kapsamaz.

- Aktif temiz kurulum zinciri kesintisiz **V31–V40**, toplam **10 migration** içerir.
- Tüm nihai kolonlar/constraint'ler ilgili CREATE tanımlarındadır; ilişkili tablolar
  domain ve FK bağımlılıklarına göre gruplanır. Tüm indeks, seed ve audit davranışı korunur.
- İlk yeniden yapılandırmada boşalan tarihsel V35/V36/V37 dosyaları kaldırılmıştı.
  Kullanıcının sonraki açık kararıyla aktif kaynaklar aşağıdaki şekilde yeniden
  numaralandırıldı. Aktif V35–V40, aynı numaralı eski (tarihsel) zincir kayıtlarıyla aynı işleri temsil etmez.
- Aktif SQL zincirinde ALTER TABLE yoktur. B migration veya otomatik baseline eklenmemiştir.
- Eski 13 dosya yalnız Game Service test kaynaklarında `db/history/game-service-v173`
  altında arşivlenmiştir; uygulama migration lokasyonu ve paketlenen JAR dışındadır.
- **Eski zincirle oluşmuş bir `game_db` yeni kaynaklarla uyumlu değildir; yeni imajı
  böyle bir DB üzerinde başlatmayın.** Karar (2026-10-21): veri korumalı taşıma yerine
  `ltz-dev` Compose projesi `down -v` ile tamamen sıfırlandı ve mevcut kaynakla temiz
  kuruldu. DEV `game_db` yeni V31–V40 zinciriyle çalışır; repair/baseline/history
  müdahalesi yapılmadı. Eski DB'si olan ekip üyeleri yerel ortamlarını aynı şekilde sıfırlamalıdır.
- Game Service için V171–V190 ek aralığı (2026-10-21'de geçici olarak onaylanmıştı) artık
  kullanılmayacaktır; tahsis ve V174–V190 rezervasyonu kaldırılmıştır. Aktif zincirde boş
  numara yoktur: Game Service'in yeni migration'a ihtiyacı olursa ekipçe yeni bir numara
  aralığı belirlenmelidir; numara uydurulmaz.
- V171–V173 yalnızca eski (tarihsel) 13 dosyalı zincirde kullanılmış Game Service sürümleridir;
  aktif migration değildir. V171–V190 o tarihte hiçbir servise tahsisli değildi; yeniden tahsis ekip
  kararı gerektirir. V41–V170 diğer servislerin tahsisidir ve değişmez.
- Ayrıntılar ve onay öncesi geçiş planı:
  [Game Service yeniden yapılandırma raporu](../../docs-Game%20Service/LTZ-HAM-GAME-Migration-Yeniden-Yapilandirma.md).

#### Önceki 10 dosyalı kaynak zinciri -> nihai aktif dosyalar

- V31 -> V31__create_game_metadata.sql
- V32 -> V32__create_game_external_references.sql
- V33 -> V33__create_game_provider_sync_state.sql
- V34 -> V34__audit_verified_game_identity_changes.sql
- V38 -> V35__create_admin_game_management.sql
- V39 -> V36__create_game_developer_grants.sql
- V40 -> V37__create_game_developer_content.sql
- V171 -> V38__create_localization_and_metadata_provenance.sql
- V172 -> V39__create_game_achievement_definitions.sql
- V173 -> V40__create_game_developer_feedback.sql

Bu harita önceki yeniden yapılandırılmış 10 dosyalı kaynağı esas alır. DEV'deki
tarihsel V35 (game_type), V36 (retry/detail) ve V37 (discovery) işlemleri artık V31/V33
CREATE tanımlarının içindedir; onlar için birebir yeni migration satırı yoktur.
**Tarihsel V40 geliştirici içeriğidir; aktif V40 özel geri bildirimdir.**
Tarihsel V40 -> V173 ve V171 -> V173 testleri yalnız `db/history/game-service-v173`
fixture lokasyonunu; yeni kurulum testleri yalnız `db/migration` lokasyonunu kullanır.

#### Gelecekteki Game Service migration politikası

- Yeni tablo için aynı geliştirmede gerekli kolonlar mümkün olduğunca aynı CREATE
  tanımında tamamlanır; gereksiz küçük ALTER migration'ları üretilmez.
- Kalıcı ortama uygulanmış yeni migration keyfî biçimde yeniden yazılmaz.
- Gerçek şema yükseltmesi gerektiğinde yeni versioned migration kullanılır; bu
  başlangıç temizliği gelecekteki zorunlu şema yükseltmelerini yasaklamaz.
- Aktif aralık (V31–V40) dolmuştur ve ek aralık tahsisi kaldırılmıştır. Gelecekte yeni
  Game Service migration'ı gerektiğinde numara aralığı ekipçe yeniden belirlenir; bu karar
  alınmadan yeni migration dosyası eklenmez.
- İzole PostgreSQL veri taşıma provası yapılmıştır; ancak seçilen DEV yöntemi veri
  taşıma değil, ortamın sıfırlanmasıdır (aşağıya bakınız). Taşıma planı tarihsel alternatiftir.
  [İzole veri taşıma provası](../../docs-Game%20Service/LTZ-HAM-GAME-Izole-Veri-Tasima-Provasi.md).

#### Game Service gerçek DEV yedek/restore hazırlığı

2026-10-21 tarihli ayrı açık onayla yalnız game_db'nin transaction-tutarlı yedeği
Git dışında korundu ve ağsız geçici PostgreSQL 17'ye restore edildi. Eski 13 history
satırı, checksum'lar ve bütün uygulama verileri korundu. Bu yedekleme adımında gerçek DEV hedef DB
oluşturulmadı; ENV/imaj/konteyner ve migration geçmişi değiştirilmedi (sonraki karar: aşağıdaki DEV sıfırlaması).
Güvenli izole Sonar taraması başta dört test bakım bulgusuyla Quality Gate FAIL verdi;
bulgular test kaynaklarında giderildi ve tekrarlanan taramada Quality Gate PASS oldu
(260 test, issue/hotspot 0/0).
[Yedek/restore raporu ve tarihsel geçiş planı](../../docs-Game%20Service/LTZ-HAM-GAME-DEV-Yedek-Restore-Hazirlik.md).

#### Uygulanan DEV kararı: `ltz-dev` ortamının sıfırlanması — 2026-10-21

Eski verilerin korunmasına gerek kalmadığı için `game_db_v31v40` taşıma yaklaşımı
bırakıldı. `ltz-dev` Compose projesi `down -v` ile kapatıldı (yalnız bu projenin
postgres volume'ü ve ağı silindi), ardından mevcut kaynakla `up -d --build` yapıldı.

- Game Service `game_db`: Flyway history **10 kayıt, V31–V40, hepsi success**; V171–V173 yok;
  21 uygulama tablosu, 2 fonksiyon + 2 kullanıcı trigger'ı, STEAM sync başlangıç kaydı mevcut.
- Hibernate `ddl-auto=validate` ve Flyway validate başarılı; yeniden başlatmada
  "validated 10 migrations / No migration necessary".
- Game Service dahil 18 servisin tamamı ve postgres çalışıyor (hepsi health UP, restart=0).
  Game dışı 16 servis veritabanında henüz migration kaydı yoktur; onların tablo tasarımları
  `database.md` içinde `[ÖNERİ]`dır, uygulanmış şema değildir.
- `ltz-sonar` projesi ve Git dışı Game Service yedeği (SHA-256 değişmedi) korunmuştur.
- Kaynak kod değişmediğinden Sonar yeniden taranmadı; önceki PASS korunur.
- Yetkili (JWT'li) uçlar canlıda **NOT VERIFIED**; anonim istekler 401 verir.

Game Service'in V31–V40 aralığı, yeniden yapılandırılan aktif başlangıç zinciri (10 migration,
Faz 1–6 sonuç şemasının tamamı) tarafından tamamen kullanılmıştır; bu aralıkta boş numara kalmamıştır.
Eski (tarihsel) zincirdeki V31–V40 ve V171–V173 numaraları aktif numaralarla aynı işleri temsil etmez.
Game Service için V171–V190 ek aralığı ve V174–V190 rezervasyonu kaldırılmıştır; ilerleyen şema
ihtiyaçları için yeni aralık ekipçe belirlenir. Mevcut ve rezerve V1–V170 tahsisleri değişmez.
Bu kayıt ortak branch'e aktarılarak ekiple paylaşılmalıdır. Yukarıdaki 2026-10-21
yeniden numaralandırma kararı, yalnız Game Service başlangıç kaynaklarına verilen açık izindir.

1. Her servis yalnızca kendisine ayrılan
   migration numaralarını kullanır.

2. Migration dosya adlandırması:
   V{NUMARA}__{aciklama}.sql

3. Örnekler:
   V1__create_hardware_tables.sql
   V31__create_game_tables.sql
   V61__create_auth_tables.sql
   V121__create_social_tables.sql
   V151__create_notification_tables.sql

4. Her servisin migration dosyaları:
   backend/services/{service-name}/src/main/resources/db/migration/

5. Uygulanmış migration dosyaları değiştirilmez.
   Şema değişiklikleri yeni migration ile yapılır.

6. Migration numaraları, servisin kendi aralığı
   içerisinde artan sırayla kullanılır.

7. İlk 10 migration yeterli olmazsa yeni bir
   numara aralığı ekipçe kararlaştırılır.

8. Aynı servis üzerinde birden fazla geliştirici
   çalışıyorsa migration numaraları koordine edilir.

9. Servisler birbirlerinin veritabanlarına
   doğrudan müdahale etmez.

10. Migration dosyaları Git'e gönderilmeden önce
    mevcut migration geçmişi kontrol edilir.
