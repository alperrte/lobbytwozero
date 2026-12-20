# LTZ (LobbyTwoZero) — Veritabanı Tasarımı

**Content V202 (2026-12-20):** `contents.source_publication_date date NULL` haber başına tek isteğe bağlı kaynak yayım tarihidir. Önceki `content_sources.source_date` değerleri korunur; sıralamada ilk dolu tarih yeni alana kopyalanır. `content_sources.title` artık NULL olabilir; `title` veya HTTPS `url` alanlarından en az biri dolu olmalıdır. `published_at` sunucunun yayın anı olarak kalır.

> İlgili belgeler: [er-diagram.md](er-diagram.md) (diyagramlar), [architecture.md](architecture.md) (event'ler, Saga), [SECURITY.md](SECURITY.md) §9.

## 1. Mevcut altyapı `[MEVCUT]`

- Tek PostgreSQL 17 instance (`postgres:17-alpine`), DEV host portu `127.0.0.1:5542`.
- `postgres/init/01-create-databases.sql` 17 veritabanı oluşturur; her birinde `public` şeması kullanılır.
- Her servis `jdbc:postgresql://${POSTGRES_HOST}:${POSTGRES_PORT}/${DB_<SVC>_NAME}` ile **yalnız kendi** veritabanına bağlanır.
- Hikari: `DB_POOL_MAX_SIZE=3`, `DB_POOL_MIN_IDLE=1` (17 servis × havuz < PostgreSQL `max_connections`).
- JPA: `ddl-auto=validate`, `open-in-view=false`. Flyway: `enabled=true`, `locations=classpath:db/migration`.
- API Gateway veritabanı kullanmaz.

| Veritabanı | Servis | Sahip |
| --- | --- | --- |
| auth_db | auth-service | Kerem |
| user_db | user-service | Kerem |
| mail_db | mail-service | Kerem |
| game_db | game-service | Hamza |
| library_db | library-service | Hamza |
| review_db | review-service | Hamza |
| social_db | social-service | Umut |
| messaging_db | messaging-service | Umut |
| lfp_db | lfp-service | Umut |
| community_db | community-service | Nisa |
| content_db | content-service | Nisa |
| event_db | event-service | Nisa |
| hardware_db | hardware-service | Alper |
| recommendation_db | recommendation-service | Alper |
| performance_db | performance-service | Alper |
| admin_db | admin-service | Ortak |
| notification_db | notification-service | Ortak |

## 2. Ortak kurallar

### 2.1 Sahiplik ve referanslar

- **Database-per-service.** Bir servis başka DB'ye SQL/JPA ile erişmez, cross-database join yapmaz.
- Servisler arası ilişki **REF** (mantıksal referans) olarak tutulur: yalnız `uuid` sütunu, **FK constraint yok**. Varlık doğrulaması API veya event ile yapılır.
- Servis içi ilişkiler **FK** constraint ile korunur; silme davranışı (`ON DELETE CASCADE/RESTRICT`) bilinçli seçilir.
- Başka servisten gelen görüntüleme verisi (ör. kullanıcı adı, oyun adı) gerekirse **snapshot/önbellek sütunu** olarak tutulur ve event ile güncellenir; doğruluk kaynağı sahibi servistir.

### 2.2 Adlandırma ve tipler

| Konu | Kural |
| --- | --- |
| Tablo / sütun | `snake_case`, tablo adı çoğul (`hardware_profiles`) |
| Birincil anahtar | `id uuid` (uygulamada üretilir, UUIDv7 tercih) |
| Referans sütunu | `<varlik>_id` (`user_id`, `game_id`) |
| Zaman | `timestamptz`, **UTC** (`TZ=UTC`); `created_at`, `updated_at`, gerekirse `deleted_at` |
| Optimistic lock | `version bigint not null default 0` (`@Version`) — eşzamanlı güncellenen tablolarda |
| Durum/enum | `varchar(32)` + `CHECK (status IN (...))`; PostgreSQL native enum kullanılmaz (migration kolaylığı) |
| Para | `numeric(12,2)` + `currency char(3)` |
| Metin | Sınırlı alanlar `varchar(n)`; uzun içerik `text` + uygulama/CHECK uzunluk sınırı |
| Esnek veri | `jsonb` yalnız şeması gerçekten değişken veride (ör. sağlayıcı ham metadata, event payload) |
| Boolean | `not null default false` |
| Kısıt adları | `pk_<tablo>`, `fk_<tablo>_<ref>`, `uq_<tablo>_<sütunlar>`, `ck_<tablo>_<kural>`, `ix_<tablo>_<sütunlar>` |

### 2.3 Silme ve saklama

- Kullanıcı içeriğinde (inceleme, gönderi, mesaj, ilan) **soft delete** (`deleted_at`) + moderasyon için `HIDDEN` durumu; kişisel veri silme talebinde (AccountDeleted) kalıcı silme veya anonimleştirme.
- Ölçüm, log ve teknik tablolarda saklama süresi tanımlanır ve zamanlanmış görevle temizlenir (bkz. §5).

### 2.4 Teknik tablolar (event/idempotency kullanan her serviste)

```sql
-- Outbox: iş verisiyle aynı transaction'da yazılır
create table outbox_events (
  id             uuid primary key,
  aggregate_type varchar(64)  not null,
  aggregate_id   uuid         not null,
  event_type     varchar(128) not null,
  event_version  int          not null default 1,
  payload        jsonb        not null,
  occurred_at    timestamptz  not null,
  status         varchar(16)  not null default 'PENDING'
                 check (status in ('PENDING','SENT','FAILED')),
  attempts       int          not null default 0,
  next_attempt_at timestamptz,
  sent_at        timestamptz
);
create index ix_outbox_events_status_next on outbox_events (status, next_attempt_at);

-- Inbox: tüketilen event'lerin tekilleştirilmesi
create table inbox_events (
  event_id     uuid primary key,
  event_type   varchar(128) not null,
  producer     varchar(64)  not null,
  processed_at timestamptz  not null
);

-- Idempotency: Idempotency-Key ile gelen mutasyonlar
create table idempotency_records (
  id              uuid primary key,
  user_id         uuid         not null,
  idempotency_key varchar(128) not null,
  request_hash    varchar(64)  not null,
  response_status int,
  response_body   jsonb,
  created_at      timestamptz  not null,
  expires_at      timestamptz  not null,
  constraint uq_idempotency_records_user_key unique (user_id, idempotency_key)
);
```

- Aynı anahtar farklı `request_hash` ile gelirse `409/422` döner.
- `audit_logs` (admin-service ve auth-service'te zorunlu; diğerlerinde moderasyon işlemi varsa): `id, actor_id, actor_role, action, target_type, target_id, reason, metadata jsonb, request_id, created_at` — **append-only**, güncelleme/silme yok.

## 3. Servis bazlı tablolar `[ÖNERİ]`

Gösterim: **PK** birincil anahtar, **FK** servis içi yabancı anahtar, **REF** servisler arası mantıksal referans, **UQ** tekillik.

### 3.1 auth_db — auth-service (Kerem)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `accounts` | id, email, email_normalized, username, username_normalized, password_hash (nullable: yalnız OAuth), status, email_verified_at, two_factor_enabled, failed_login_count, locked_until, version | UQ email_normalized, UQ username_normalized; status ∈ PENDING_VERIFICATION, ACTIVE, SUSPENDED, BANNED, DISABLED, DELETION_REQUESTED, DELETED |
| `roles` | id, code (PLAYER, CONTENT_CREATOR, GAME_DEVELOPER, MODERATOR, ADMIN) | UQ code |
| `account_roles` | account_id FK, role_id FK, granted_by REF, granted_at | PK (account_id, role_id) |
| `external_identities` | id, account_id FK, provider (STEAM, GOOGLE), provider_subject, linked_at | UQ (provider, provider_subject) — giriş amaçlı |
| `email_verification_codes` | id, account_id FK, code_hash, expires_at, attempts, consumed_at | Kod düz saklanmaz |
| `password_reset_tokens` | id, account_id FK, token_hash, expires_at, consumed_at | Tek kullanımlık |
| `two_factor_secrets` | account_id PK/FK, secret_encrypted, recovery_codes_hash jsonb, enabled_at | Şifreli |
| `refresh_tokens` | id, account_id FK, family_id, token_hash, issued_at, expires_at, revoked_at, replaced_by, user_agent_hash, ip_hash | Rotation + replay tespiti (family iptali) |
| `account_status_history` | id, account_id FK, from_status, to_status, reason, actor_id REF, until, created_at | Askı süresi `until` |
| `security_events` | id, account_id FK nullable, type, ip_hash, created_at | AUTH-15; parola/token yok |
| `auth_notification_outbox` | id, account_id FK (CASCADE), idempotency_key, notification_type, recipient_ciphertext, recipient_nonce, key_version, request_locale, attempts, next_attempt_at, last_error, occurred_at, created_at | B12; alıcı AES-256-GCM (AAD = account_id); teslim edilince ya da 7 gün dolunca silinir |
| `audit_logs`, `outbox_events`, `idempotency_records` | §2.4 | |

### 3.2 user_db — user-service (Kerem)

**Uygulanan (2026-10-30, LTZ-KER-USER-01 faz 1a): `V71__create_user_profile_tables.sql`** — `user_profiles`, `user_media`, `inbox_events`. Aşağıdaki tablo hedef taslaktır (`[ÖNERİ]`); `privacy_settings`, `user_preferences` ve `linked_accounts` sonraki fazlarda V72–V74 ile gelir.

- `user_profiles`: `user_id` PK (Auth REF), `username_snapshot`/`username_normalized` (Auth'tan `UserRegistered` ile; ikisi birlikte dolu ya da boş, normalize için kısmi tekil indeks), `display_name` ≤32, `bio` ≤500, `player_types` (en çok 2), `favorite_genres` ve `favorite_platforms` (en çok 10) **`text[]`** (düz string listeleri için `jsonb` yerine; Hibernate'in JSON eşlemesine bağımlılık yok, CHECK ile kardinalite sınırlı), `country` ISO alpha-2, `account_status` (Auth'taki durumun kopyası, `varchar` + CHECK), `status_changed_at` (eski `AccountStatusChanged` olayı yeni durumu ezmesin), `onboarding_completed_at`, `created_at`, `updated_at`, `version`. Taslaktaki `avatar_key`/`cover_key` sütunları yerine görseller `user_media` tablosundadır.
- `user_media` (faz 1b ile kullanımda): `kind` (`AVATAR|COVER`), `storage_key` (rastgele 128 bit, tekil), `content_type`, `byte_size` (iki sürümün toplamı), `width`, `height` (büyük sürüm), `frame_count`, `status` (`CURRENT|PENDING_DELETE`). `user_id` FK **`ON DELETE CASCADE`**; kullanıcı başına her tür için tek `CURRENT` satır (kısmi tekil indeks). Dosyalar diskte (`user_media` volume'ü): `<anahtar>.<uzantı>` ve `<anahtar>-s.<uzantı>`. `PENDING_DELETE` satırları yükleme sayacı penceresi (1 saat) dolana kadar tutulur çünkü saatlik yükleme sınırı bu satırlardan hesaplanır.
- `inbox_events`: `event_id` PK, `event_type`, `producer`, `processed_at`. Olay yükü ve hesap kimliği saklanmaz.
- `outbox_events` bu serviste henüz yoktur: giden olay üreten bir tüketici talebi çıkınca eklenir.
- `inbox_events` satırları §5'teki 30 günlük süre dolunca zamanlanmış işle silinir (`ltz.user.inbox.retention`, en az 1 gün).

**Uygulanan (2026-12-12): `V77__create_erased_accounts.sql`** — `erased_accounts`: `user_id` PK (Auth REF, FK yok), `erased_at`. Verisi silinen hesabın profilinin, kalan token ömründeki istekler ya da gecikmiş olaylarla yeniden oluşmasını engeller. Kişisel veri tutmaz.

**Uygulanan (2026-10-30, LTZ-KER-USER-04): `V73__create_user_preferences.sql`** — `user_preferences`: `user_id` PK/FK (`ON DELETE CASCADE`), `locale` (`tr|en`), `theme` (`LIGHT|DARK|SYSTEM`), `reduced_motion`, `compact_layout` (sınırlı arayüz tercihleri; taslaktaki `favorite_genres`/`platforms` profilde durur), `updated_at`, `version`. Satır yoksa varsayılanlar geçerlidir. Onboarding durumu ayrı tablo değil, `user_profiles.onboarding_completed_at` sütunudur.

**Uygulanan (2026-10-30, LTZ-KER-USER-03): `V74__create_linked_accounts.sql`** — `linked_accounts`: `id` PK, `user_id` FK (`ON DELETE CASCADE`), `provider` (CHECK `STEAM`), `external_id` (Steam için `^[0-9]{17}$`, kaldırılınca `NULL`), `active`, `show_on_profile` (varsayılan `false`; yalnız `active` iken `true` olabilir), `consent_at`, `linked_at`, `changed_at` (durumu belirleyen son olayın `occurredAt` değeri), `version`. `UQ(user_id, provider)`, `UQ(provider, external_id)`. Satır Auth olaylarıyla yazılır; kaldırılan bağlantı `active=false` olarak kalır ki gecikmiş eski bir "bağlandı" olayı onu geri getiremesin. Token ya da başka kimlik verisi saklanmaz.

**Uygulanan (2026-11-09, LIB-14): `V76__create_user_consents.sql`** — `user_consents`: `user_id` PK/FK (`ON DELETE CASCADE`), `recommendation_granted` (kişiselleştirilmiş öneri için favori/bitirilen oyun verisinin işlenmesine açık rıza), `recommendation_changed_at` (son kararın zamanı), `updated_at`, `version`. Satır yoksa rıza yoktur (varsayılan izin yok). Geri çekilen rıza silinmez, `false` olur. Görünürlükten (`privacy_settings`) bilinçli olarak ayrıdır: işleme amacı ayrı rızaya bağlıdır.

**Uygulanan (2026-10-30, LTZ-KER-USER-02): `V72__create_privacy_and_social_projection.sql`**

- `user_profiles.display_name_normalized` (varchar 64): arama anahtarı; Java'da `UserProfile.normalize` ile üretilir (yerelden bağımsız küçük harf + Türkçe `ı`/`i̇` → `i`). Kısmi `text_pattern_ops` indeksleri: `username_normalized` ve `display_name_normalized`, yalnız `account_status='ACTIVE'`.
- `privacy_settings`: `user_id` PK/FK (`ON DELETE CASCADE`), dört alan görünürlüğü (`PUBLIC|FRIENDS|PRIVATE`), `guest_profile_access` (`BASIC|DETAILED`), `updated_at`, `version`. Satır yoksa varsayılanlar geçerlidir (taslaktaki `activity_visibility` yerine kütüphane/oyun geçmişi tek alandır).
- `social_friendships` (`user_low_id`, `user_high_id`, `active`, `changed_at`) ve `social_blocks` (`blocker_id`, `blocked_id`, `active`, `changed_at`): social-service olaylarının yansıması (REF, FK yok). Kaldırılan ilişki `active=false` olarak kalır; daha eski `changed_at` ile gelen olay yeni durumu ezmez.
- `profile_counters`: Library/Review'dan gelen **mutlak** sayılar ve kaynak başına `*_changed_at`; `NULL` = kaynaktan henüz veri yok. Profil olmadan da gelebilir (FK yok), hesap silmede ayrıca silinir.

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `user_profiles` | user_id PK (REF auth.accounts), display_name, username_snapshot, bio, avatar_key, cover_key, country, onboarding_completed_at, version | Profil tamamen gizlenemez |
| `privacy_settings` | user_id PK/FK, library_visibility, hardware_visibility, friends_visibility, performance_visibility, activity_visibility | Değerler: PUBLIC, FRIENDS, PRIVATE |
| `user_preferences` | user_id PK/FK, locale, theme, favorite_genres jsonb, platforms jsonb | Tema dilden bağımsız |
| `linked_accounts` | id, user_id FK, provider (STEAM, DISCORD), external_id, display_name, access_token_encrypted, refresh_token_encrypted, scopes, consent_at, linked_at | UQ (provider, external_id); UQ (user_id, provider) |
| `inbox_events`, `outbox_events` | §2.4 | |

### 3.3 mail_db — mail-service (Kerem)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `mail_messages` | id, idempotency_key, request_hash, type, recipient_user_id REF, recipient_email (terminalde NULL), recipient_masked, locale (NULL = TR+EN), payload_encrypted bytea, payload_key_version, status, attempts, next_attempt_at, lease_until, expires_at, last_error_code, created_at, updated_at, sent_at, version | UQ idempotency_key; status ∈ PENDING, PROCESSING, SENT, FAILED; type CHECK |
| `mail_delivery_attempts` | id, message_id FK (ON DELETE CASCADE), attempt_no, attempted_at, result, smtp_code, error_code, duration_ms | Hata metni ve adres saklanmaz |

> Şablonlar veritabanında değil kaynak dosyalarındadır (`V86` `mail_templates` tablosunu kaldırdı).

**Uygulanan (2026-12-12): `V89__create_erased_accounts.sql`** — `erased_accounts`: `user_id` PK (Auth REF, FK yok), `erased_at`. Verisi silinen hesap için sonradan gelen bilgilendirme isteklerinin kuyruğa yazılmasını engeller. Kişisel veri tutmaz.

> Gerçek şema `V81__create_mail_tables.sql` ve sonrasıdır. Mail olay tüketmediği için `inbox_events` bu serviste **yoktur**; ayrı `idempotency_records` da yoktur (tekillik `uq_mail_messages_idempotency_key`).

> Doğrulama kodu/sıfırlama linki gibi hassas değişkenler `payload_encrypted` içinde AES-256-GCM ile şifreli tutulur; terminal durumda payload silinir, tam adres NULL olur ve yalnız maskeli kopya kalır.

### 3.4 game_db — game-service (Hamza)

**10 Kasım 2026 kaynak güncellemesi — Steam durum bilgileri ve Steam fiyatı (V31 ve V173 tablo tanımlarında):**
- `games` tablosu (V31) dört boş başlayan kolon taşır: `free boolean` (Steam ücretsiz), `coming_soon boolean` (henüz çıkmamış), `adult boolean` (Steam içerik
  tanımlayıcısı 3 veya 4: +18) ve `delisted_at timestamptz` (Steam art arda tanımadığı, mağazadan kaldırılmış oyun; kayıt silinmez). **null = bilinmiyor**; Steam oyunu
  tanımadıysa false varsayılmaz. Yalnız Steam tarafından (arka plan taraması) yazılır; yönetici düzenlemesi yoktur.
- `game_price_quotes.source` CHECK'i (V173) `('ITAD','STEAM')` kabul eder ("Steam" mağaza satırı Steam'in kendi fiyatından gelebilir; ITAD'in Steam satırının yerine geçer).
- Bu alanlar önce V176 olarak yazıldı; kullanıcı kararıyla ve tek seferlik kural istisnasıyla ilgili tablo tanımlarına taşındı (bkz. `docs/decisions/migrations.md`); yeni
  migration numarası harcanmadı. Aktif kaynak zinciri V31–V40 + V171–V175. Eski dump'ı yüklemiş olanlar yeni dump'ı `--replace` ile yüklemelidir (checksum değişti).
- **Provenance işaretleri** (`game_metadata_provenance.field`, tablo değişikliği yok): `STEAM_TYPE` (Steam mağaza türü incelendi; UNKNOWN 7 gün bekler),
  `IGDB_TYPE_CHECK` (Steam türüyle sınıflı kaydın IGDB'ye yeniden sorulması), `STEAM_UNRECOGNISED` (Steam'in oyunu ilk tanımadığı an; delist onayı ≥20 saat
  sonra ikinci gözlemle), `RELEASE_STATUS`, `DLC_PARENT`. **Tür kanıt sırası:** yönetici kilidi > IGDB > Steam mağaza türü (`type=0` ana oyun, `type=4` DLC;
  yedek). Steam kaynaklı `GAME_TYPE` kaydının kaynağı `STEAM`'dir ve IGDB kanıt verince `IGDB`'ye döner.
- **Dump:** fiyat tablolarının (`game_price_quotes`, `game_price_refresh_state`) VERİSİ dump'a konmaz (şema kalır); fiyatlar ömürleri dolunca gizlenir ve
  dağıtım anında bayattır. Manifestte bu tabloların sayısı 0'dır (`excludedDataTables`).

**5 Kasım 2026 kaynak güncellemesi — GAME-24:** V173, `game_price_quotes`
(game_id FK, ülke, para birimi, mağaza, regular/current numeric(19,4), indirim,
ITAD URL'si, sağlayıcı zamanı, çekim ve sona erme zamanı), `game_price_refresh_state`
(oyun/pazar tekilliği, AVAILABLE/NO_OFFER/FAILED, checked_at, next_attempt_at,
güvenli hata kodu) ve `game_price_sync_lock` (tek worker kiralaması) ekler.
UUID PK, timestamptz, version bigint ve para/durum CHECK kuralları kullanılır.
Fiyatlar kişisel veri değildir; başka DB'ye erişim yoktur. **12 Kasım 2026 — V176:** `game_price_market_demand` (UUID PK, ülke, para birimi, `demand_date`, `read_count`, `version`; (ülke, para birimi, gün) tekil) hangi fiyat pazarlarının okunduğunu günlük sayaçla tutar; arka plan yenilemesi yalnız sabit ve talep gören pazarlar için çalışır. Kişisel veri ve FK yoktur; 45 günden eski satırlar silinir. Süresi dolmuş fiyat
indirim filtresine katılmaz; başarısız yenileme eski snapshot'ı silmez. Gerçek
DEV'e bu çalışma kapsamında uygulanmadı. Aktif kaynak zinciri V31–V40 + V171–V173;
aşağıdaki başlangıç şema/DEV bilgileri tarihsel kayıttır.

**2026-10-24 ek yükseltme:** V171–V180 Game'e açıkça tahsis edildi; aktif kaynak
zinciri V31–V40 + `V171__enable_controlled_account_erasure.sql` oldu. V171 yalnız
hesap silme fonksiyonu/koruması ekler; migration çalışırken mevcut veri değişmez.
`game_account_erasure_context`: UUID PK, unique transaction_id bigint, account_id REF,
created_at timestamptz, version bigint. Yalnız silme transaction'ında oluşup aynı
transaction'da kaldırılır; kalıcı silinmiş hesap listesi değildir. Normal audit
UPDATE/DELETE yasağı korunur; özel fonksiyon ilgili aktörleri nil UUID'ye çevirip
metinleri NULL/sabit evidence yapabilir. Kendi grant/içerik/medya/not/feedback satırları
silinir; revoke CHECK korunur. API ve politika: Game Auth belgesi §14.
DEV'e bu çalışma kapsamında uygulanmadı. Aşağıdaki V31–V40/21 tablo bilgileri
2026-10-21 başlangıç kurulumu ve tarihsel eşdeğerlik kaydıdır.

**Başlangıç migration kaynakları yeniden düzenlendi (2026-10-21, açık kullanıcı talimatı).**
Son açık numaralandırma kararıyla aktif zincir kesintisiz **V31–V40**: 10 dosya,
0 ALTER TABLE. Nihai oyun alanları/genel dil listesi/keşif indeksleri V31;
harici kimlikler V32; provider sync/retry V33; identity audit V34; admin yönetimi V35;
grant V36; geliştirici içerikleri V37; dil desteği/provenance V38; başarımlar V39;
özel feedback V40. Aynı numaralı eski DEV migration'larıyla anlamlar karıştırılmamalıdır.
Aşağıdaki tarihsel faz/sürüm atıfları bu ayrımı açıkça belirtir.
Fiziksel nihai şema değişmemiştir. **Güncel DEV (2026-10-21):** `ltz-dev` Compose ortamı
`down -v` ile sıfırlanıp mevcut kaynakla yeniden kuruldu; `game_db` yeni V31–V40 zinciriyle
(10 başarılı Flyway kaydı, V171–V173 yok) çalışıyor. Eski 13 migration geçmişi geri yüklenmedi.
Eski zincirle oluşmuş yerel bir `game_db` yeni kaynaklarla uyumsuzdur ve sıfırlanmalıdır.
Yetkili (JWT'li) canlı uçlar **NOT VERIFIED**'dır.
[Dosya haritası, testler ve tarihsel veri korumalı geçiş planı](../docs-Game%20Service/LTZ-HAM-GAME-Migration-Yeniden-Yapilandirma.md).

Tarihsel Faz 6 DEV dağıtımı (eski zincirde V172/V173, 2026-10-21; yeni aktif kaynaklarda V39/V40). Bu eski DEV geçmişi aynı gün ortam sıfırlanarak ortadan kalkmıştır:

- Tarihsel V172 / aktif V39 `game_achievement_definitions`: UUID PK, game_id FK CASCADE, code/title/
  nullable description, visible, version, UTC created_at/updated_at; UNIQUE(game_id,code)
  ve (game_id,visible,code,id) public sayfalama indeksi. Başarım tanımıdır, oyuncu ilerlemesi değildir.
- Tarihsel V173 / aktif V40 `game_developer_feedback`: UUID PK, game_id FK RESTRICT, author_id kullanıcı REF,
  type GENERAL/BUG_REPORT/EARLY_ACCESS ve status OPEN/IN_PROGRESS/RESOLVED CHECK,
  title/body, version ve UTC zamanlar. Yazar/tarih/id ve oyun/tür/durum/tarih/id indeksleri.
  Özel kayıt; kullanıcı/rol tablosu veya Review verisi kopyalanmaz. Durum olayları
  mevcut append-only game_admin_audits içinde içerik metni olmadan tutulur.
- Faz 6 dağıtımında V31–V40 ve V171 değiştirilmemişti. V172/V173 yalnız eklemelidir; eski kayıtlara içerik
  eklenmez. Dolu V171 -> V173 geçişi izole testte doğrulanır. (Bu eski zincirdeki "sonraki numara" tahsisi sonradan kaldırılmıştır; bkz. migrations.md.)

Game Service GAME-23 şeması (oyun alanları V31; ilişkili tablolar aktif V38, tarihsel V171): `games.metadata_language` (nullable) ve
`language_data_state` (UNKNOWN/EMPTY/INVALID/AVAILABLE), `game_language_supports`
(game_id+language_code PK, üç bağımsız UNKNOWN/SUPPORTED/UNSUPPORTED alanı),
`game_metadata_provenance` (game_id+field PK, kaynak, veri durumu, kayıt zamanı,
nullable doğrulama zamanı). İki tablo oyun FK'siyle CASCADE bağlıdır; satırların
eşzamanlı yönetimi mevcut games.version + oyun kilidiyle korunur. Eski
game_languages tablosu değiştirilmez. Eski verilere kaynak/doğrulama backfill'i
yapılmaz. LOCALIZATION mevcut manuel kilit allowlist'ine eklenir. Fiyat tablosu
oluşturulmadı; GAME-24 sağlayıcı izni/erişimi bekler.


Game Service GAME-04/05/15 LTZ puan projeksiyonu (aktif V172, 2026-11-05; V171–V180 tahsisi içinde): `game_rating_projection` (game_id PK ve FK `games` CASCADE, nullable `average_rating numeric(4,2)` 1–10, `rating_count bigint`, `last_seen_scan`, UTC `synced_at`, `version`; CHECK: ortalama ile sayı birlikte boş/0 veya birlikte dolu/≥1) ve tek satırlı `game_rating_sync_state` (sabit UUID PK, `scan_generation`, `lease_owner`/`lease_until` tek tarayıcı kiralaması, `last_attempt_at`, `last_completed_scan`, `last_completed_at`, `last_error_code`, `version`). Review'ın imleçli dışa aktarma ucundan beslenir; Review DB'sine erişilmez ve kişisel veri tutulmaz. Satır yoksa oyun puansızdır; `last_completed_at` boşken projeksiyon "hazır değil" sayılır (boş tablo "kimsenin puanı yok" demek değildir). Hatasız biten tarama görülmeyen satırları puansız yapar, yarıda kesilen taramada hiçbir satır sıfırlanmaz. Ek indeks eklenmedi (PK dışında); sorgu planı ölçülmedi. Hesap silme fonksiyonu bu tabloları etkilemez. Sözleşme: api.md → GAME → "Giden sözleşme: Review puan projeksiyonu".

**Tarihsel gelişim (eski numaralandırma — aktif zincir değildir):** GAME-08 V31, GAME-10 V32, GAME-16 V33, GAME-18 V34, GAME-21 V35, Faz 2 güncellik/retry V36, Faz 3 keşif V37, Faz 4 yönetim/geliştirici V38–V40, GAME-23 V171 ve Faz 6 V172–V173 eski 13 dosyalı zincirin numaralarıdır. "Tarihsel Vxx" bu eski zinciri; başlangıç "aktif Vxx" V31–V40 zincirini gösterir (özellikle tarihsel V40 geliştirici içeriği, aktif V40 özel feedback). Eski ek aralık 2026-10-21'de iptal edilmişti; 2026-10-24 açık talimatıyla **V171–V180 yeniden Game'e tahsis edildi**. Güncel aktif V171 hesap silmedir; tarihsel V171 dil/provenance ile karıştırılmamalıdır. V172–V180 güncel kaynakta boştur, V181–V190 tahsis edilmemiştir. Gerçek detay sağlayıcısı henüz entegre edilmedi.

- `games`: UUID `id`, `title`, `normalized_title`, UTC `created_at`/`updated_at`, optimistic `version`.
- `catalog_terms`: UUID `id`, `kind` (GENRE/CATEGORY/TAG/PLATFORM), `code`, nullable TR/EN adlar, `version`; UNIQUE `(kind, code)`.
- `game_terms`: oyun ve terim FK'leri, bileşik PK. Tek sözlük tablosunda kavramlar `kind` ile ayrılır; API dört ayrı dizi döner.
- `game_developers`, `game_publishers`: oyun FK + şirket adı bileşik PK; birden fazla geliştirici/yayıncı desteklenir.
- `game_media`: UUID, oyun FK, tip, HTTPS URL, kaynak, sıralama ve version.
- `game_system_requirements`: UUID, oyun FK, platform, minimum/önerilen seviye, opsiyonel teknik alanlar/ham metin, version; UNIQUE `(game_id, platform, level)`.
- Aktif V31/V32: `games.origin`, `metadata_completeness`, `status` V31'de; `game_external_refs` UUID, oyun FK, provider/external_id, last_synced_at, version ve UNIQUE `(provider, external_id)` V32'de. Köken yerelde saklamayla değişmez.
- Aktif V31/V33: `normalized_title` 1024 karakter ve önek araması B-tree pattern indeksi V31'de; `game_provider_sync_state` V33'te sağlayıcı başına tek cursor, tur modu, durum, watermark, sayım ve version. Sayfa ve checkpoint tek transaction; provider state satırı pessimistic lock ile korunur.
- Aktif V32/V34: Steam AppID başında sıfır olmayan pozitif uint32 metni olmak zorundadır; CHECK ve alias tekilliği V32'de korunur. V34 `game_identity_audits` operatör REF, kaynak/hedef oyun FK, referans FK, kanıt ve UTC zaman içerir; trigger UPDATE/DELETE işlemlerini reddeder.
- Aktif V31 (tarihsel V35): `games.game_type` varchar + CHECK, varsayılan UNKNOWN; aktif katalog için tür/başlık indeksi. MAIN_GAME varsayılan arama kapsamıdır; kesin türü olmayan kayıtlar oyun diye varsayılmaz.
- Tarihsel V36 (artık oyun alanları V31, sync alanları V33): `game_provider_sync_state.failure_count` ve `next_attempt_at` kalıcı retry/backoff durumudur. `games.description` (16000), `release_date`, `details_fetched_at`, `details_expires_at`, `details_next_attempt_at`, `details_failure_count`, `details_last_error_code` detay ve güncellik altyapısıdır. Zamanlar timestamptz/UTC, sayaçlar negatif olamaz. Güncellik, son başarılı kısmi detay yanıtına aittir; alan bazlı değildir.
- Aktif V31 (tarihsel V37): nullable `early_access`; `game_languages` (oyun FK + dil kodu bileşik PK) ve dil arama indeksi. `editor_rank` (1–100, deferred UNIQUE), `popularity_updated_at`, `editor_actor_id` REF ve `editor_evidence` en son editör seçimini tutar; değişiklik geçmişi/audit akışı değildir. Başlık/tarih için ACTIVE MAIN_GAME kısmi indeksleri ve kapak seçimi indeksi vardır.
- Aktif V35 (tarihsel V38): `game_field_overrides` (UNIQUE `(game_id, field)`; LOCALIZATION dahil alan allowlist CHECK) EXTERNAL oyunlarda manuel düzeltilmiş sağlayıcı alanlarını kilitler; senkronizasyon bu alanları yazmaz. `game_admin_audits` yönetim eylemlerinin (oyun, yetki, editör, moderasyon) append-only kaydıdır: aktör REF, rol, eylem allowlist CHECK, gerekçe (varsa en az 8 karakter), değişen alan adları (içerik metni değil); trigger UPDATE/DELETE'i reddeder, `game_id` FK `RESTRICT`'tir.
- Aktif V36 (tarihsel V39): `game_developer_grants` oyun bazlı geliştirici yetkisi. `developer_user_id`/`granted_by`/`revoked_by` başka servise ait REF'tir (FK yok). Aynı geliştirici/oyun için tek aktif kayıt kısmi UNIQUE indeksle (`revoked_at is null`) korunur; geri alma kaydı silmez, `revoked_*` alanlarını doldurur (CHECK ile ikisi birlikte dolu/boş).
- Aktif V37 (tarihsel V40): `game_developer_contents` (oyun başına tek açıklama), `game_developer_media` (IMAGE/VIDEO/DEMO, yalnız HTTPS bağlantı CHECK) ve `game_update_notes`. Katalog tabloları (`games.description`, `game_media`) değiştirilmez; sağlayıcı verisi ve geliştirici içeriği birbirini ezmez. Ortak alanlar: `author_id` REF, `status` (VISIBLE/HIDDEN/DELETED; açıklamada yalnız VISIBLE/HIDDEN), moderasyon alanları, version. Yazma yetkisi uygulama katmanında rol + oyun yetkisiyle denetlenir.
- Keşif sayfası/count/ilişkileri aynı REPEATABLE_READ görünümünde toplu SQL ile okunur; puan projeksiyonu veya review_db erişimi yoktur.
- Yalnız servis içi FK kullanılır; fiyat bilgisi sonraki fazdadır.

### 3.5 library_db — library-service (Hamza)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `library_entries` | id, user_id REF, game_id REF, in_collection, favorite, completed, completed_at, play_status, added_at, updated_at, version | **UQ (user_id, game_id)**; favori/bitirildi → in_collection=true (LIB-15) |
| `game_snapshots` | game_id PK, title, cover_url, status, refreshed_at | Katalog değişikliklerine dayanıklılık (LIB-17) |
| `library_summary_outbox` | user_id PK (REF), change_seq, attempts, next_attempt_at | LIB-10 (V43): kullanıcı başına tek "özet değişti" işareti; `LibrarySummaryChanged` mutlak sayıları gönderim anında okunur. Standart `outbox_events` yerine bu tablo seçildi çünkü olay yükü yazma anında değil gönderimde hesaplanır (sıra bozulsa da son olay güncel toplamı taşır). V43 var olan sahipleri bir kez işaretler |
| `idempotency_records`, `outbox_events`, `inbox_events` | §2.4 | Henüz kullanılmıyor |

İndeks: `ix_library_entries_user_favorite`, `ix_library_entries_user_completed`, `ix_library_summary_outbox_next`.

### 3.6 review_db — review-service (Hamza)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `reviews` | id, user_id REF, game_id REF, rating smallint, recommended boolean, body, status (VISIBLE, HIDDEN, DELETED), created_at, updated_at, version | Kullanıcı başına oyun başına **tek aktif inceleme**: partial UQ (user_id, game_id) WHERE status <> 'DELETED'; CHECK rating aralığı |
| `review_likes` | review_id FK, user_id REF, created_at | **PK (review_id, user_id)** |
| `review_reports` | id, review_id FK, reporter_id REF, reason, status, created_at | UQ (review_id, reporter_id) |
| `game_rating_summaries` | game_id PK, review_count, rating_sum, avg_rating, positive_count, negative_count, updated_at | Batch özet (REV-12) |
| `outbox_events`, `inbox_events` | §2.4 | |

### 3.7 social_db — social-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `friend_requests` | id, sender_id REF, receiver_id REF, status (PENDING, ACCEPTED, REJECTED, CANCELLED), created_at, responded_at, version | CHECK sender_id <> receiver_id; CHECK (status='PENDING') = (responded_at IS NULL); yönden bağımsız partial UQ (LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id)) WHERE status='PENDING' (`uq_friend_requests_pending_pair`) — **V121 ile uygulandı** |
| `friendships` | user_low_id REF, user_high_id REF, created_at | PK (user_low_id, user_high_id); CHECK low < high (tek satır/çift); sıralama uygulamada PostgreSQL uuid sırasıyla (işaretsiz, baytsal) yapılır — `java.util.UUID.compareTo` kullanılmaz — **V121 ile uygulandı** |
| `user_blocks` | blocker_id REF, blocked_id REF, created_at | PK (blocker_id, blocked_id); CHECK blocker_id <> blocked_id; engel yönlüdür (iki yön ayrı kayıt), kısıtlama iki yönde uygulanır; ix (blocked_id), ix (blocker_id, created_at desc, blocked_id desc) — **V124 ile uygulandı** |
| `friend_invite_codes` | id, user_id REF, code (10 karakter Crockford base32), created_at, expires_at, max_uses, used_count, revoked_at, version | UQ code; CHECK code biçimi, expires_at > created_at, 0 ≤ used_count ≤ max_uses; kullanıcı başına tek etkin kod: partial UQ (user_id) WHERE revoked_at IS NULL (`uq_friend_invite_codes_active_user`) — **V123 ile uygulandı** |
| ~~`social_privacy_settings`~~ | — | **Oluşturulmadı (SOC-12 kararı):** arkadaş listesi görünürlüğü user-service'te (`privacy_settings.friends_visibility`) yönetilir; Social bu tercihi saklamaz, `FriendsVisibilityPort` ile okur ve okuyamazsa fail-closed (PRIVATE) davranır. `who_can_send_requests` gereksinimlerde yoktur; ihtiyaç doğarsa ayrı karar ve migration gerekir |
| `outbox_events` | §2.4 — **V122 ile uygulandı** (olaylar: `FriendRequestSent`, `FriendRequestAccepted`, `FriendshipChanged`; bkz. `docs/api.md` → SOCIAL → Giden olay sözleşmeleri) | `inbox_events` Social bir olay tüketmediği için henüz yok |

### 3.8 messaging_db — messaging-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `conversations` | id, type (DIRECT, GROUP), title, direct_key, created_by REF, created_at, last_message_seq, last_activity_at, version | UQ direct_key (birebir sohbet tekilliği: PostgreSQL uuid sırasıyla `küçük:büyük` iki userId); CHECK (type='DIRECT') = (direct_key dolu); CHECK title yalnız GROUP'ta ve 1–100 karakter — **V131 ile uygulandı**; `last_message_seq` (sohbet içi mesaj sırası, satır kilidi altında artar, CHECK ≥ 0) ve `last_activity_at` (liste sırası) **V132 ile eklendi** |
| `conversation_members` | conversation_id FK (ON DELETE CASCADE), user_id REF, role (OWNER, ADMIN, MEMBER), joined_at, left_at, removed_by REF, visible_from_seq, last_read_seq | PK (conversation_id, user_id); ayrılan/çıkarılan üyenin satırı kalır (`left_at`, çıkarıldıysa `removed_by`), yeniden eklenince aynı satır `MEMBER` olarak döner; CHECK left_at ≥ joined_at, removed_by yalnız left_at doluyken; aktif tek sahip: partial UQ (conversation_id) WHERE role='OWNER' AND left_at IS NULL (`uq_conversation_members_active_owner`); ix (user_id, conversation_id) WHERE left_at IS NULL — **V131 ile uygulandı**. `visible_from_seq` (üyenin görebildiği ilk mesaj; katılmadan öncekiler görünmez, CHECK ≥ 1) ve `last_read_seq` (okuma işaretçisi, MSG-13; öneri tablosundaki `last_read_message_id` yerine sıra kullanıldı, CHECK ≥ 0) **V132 ile eklendi** |
| `messages` | id, conversation_id FK (ON DELETE CASCADE), seq, sender_id REF, client_message_id, type, body, created_at | **UQ (sender_id, client_message_id)** (idempotent gönderim); UQ (conversation_id, seq) (sohbet içi sıra + sayfalama indeksi); ix (sender_id, created_at) (oran sınırı); CHECK seq ≥ 1, type IN ('TEXT'), char_length(body) 1–4000 — **V132 ile uygulandı**. **V134 (MSG-17/22):** type IN ('TEXT', 'IMAGE', 'GIF'); body NULL olabilir (görsel/GIF açıklaması), CHECK TEXT'te body zorunlu ve doluysa 1–4000; GIF platformu kaydı mesajın üzerinde: gif_provider ('GIPHY'), gif_id, gif_url, gif_preview_url (`https://`), gif_width/gif_height 1–4096 — CHECK hepsi yalnız GIF'te dolu, diğer türlerde hepsi NULL (dosya saklanmaz; adres istemciden değil platformdan). Emoji (MSG-18) için şema değişmedi. **V135 (MSG-19/20/26):** `reply_to_message_id` (aynı tablo FK, ON DELETE SET NULL; partial ix WHERE dolu), `forward_count` (CHECK ≥ 0; öneri tablosundaki `forwarded_from_id` yerine: orijinal gönderene iz bırakmaz, silinen kaynağa referans kalmaz), `deleted_at`, `deleted_by` REF (herkesten sil; CHECK ikisi birlikte dolu/boş; CHECK silinmişse body NULL; GIF alanları yalnız silinmemiş GIF'te dolu; TEXT gövde kuralı silinmiş mesajda gevşer). Genel soft delete kuralı uygulanır ama içerik alanları gerçekten temizlenir; satır sıra ve okundu bilgisi için kalır. **V136 (MSG-21):** type IN ('TEXT', 'IMAGE', 'GIF', 'VOICE'); CHECK `ck_messages_voice_body`: VOICE'ta body NULL (sesli mesaj açıklama taşımaz); ses `message_attachments`'a bağlanır. edited_at (kapsam dışı) eklenmedi |
| `message_attachments` | id, conversation_id FK (ON DELETE CASCADE), uploader_id REF, message_id FK (ON DELETE CASCADE, NULL = henüz gönderilmedi), blob_id FK, forwarded, mime_type, size_bytes, width, height, frame_count, created_at | Sohbetteki görsel **bağlantısı**. Öneri tablosundaki `storage_key` yerine içerik `attachment_blobs`'ta **`bytea`** (ayrı medya servisi/dosya sistemi yok; SECURITY.md §13 kararı). UQ message_id (mesaj başına tek görsel); CHECK mime_type IN ('image/png', 'image/jpeg', 'image/gif'); CHECK size_bytes 1–1048576; CHECK width/height 1–4096; CHECK frame_count 1–500; partial ix (created_at) WHERE message_id IS NULL (süresi dolan yükleme temizliği) — **V134 ile uygulandı**. **V135 (MSG-20):** `content` sütunu `attachment_blobs`'a taşındı; `blob_id` FK (ON DELETE RESTRICT) + ix (blob_id); `forwarded` (iletmeyle açılan bağlantı; yükleme oranına sayılmaz): ix (uploader_id, created_at) artık partial WHERE forwarded = false. **V136 (MSG-21 sesli mesaj):** görselle aynı tablo ve akış (yükleme, bağlama, iletme, silme, temizlik); `width`, `height`, `frame_count` NULL olabilir; yeni `duration_ms` (paketlerden hesaplanan süre) ve `waveform` (bytea, istemcinin 64 değerlik dalga formu, isteğe bağlı); CHECK mime_type'a 'audio/webm' (sunucu her sesi WebM'e yeniden paketler); ölçü/frame CHECK'leri yerine `ck_message_attachments_kind`: görselde ölçüler mevcut aralıklarda ve `duration_ms`/`waveform` NULL, seste ölçüler NULL, `duration_ms` 500–121000, `waveform` NULL ya da 64 bayt |
| `attachment_blobs` | id, size_bytes, content (bytea), created_at | **V135 ile uygulandı** (MSG-20). Görselin doğrulanmış içeriği; birden çok bağlantı (iletilen kopyalar) aynı içeriği paylaşır, iletme baytları kopyalamaz. CHECK size_bytes 1–1048576 ve octet_length(content) = size_bytes. Bağlı son bağlantı kalkınca silinir (herkesten silmede aynı transaction'da; bekleyen yükleme/sohbet silinmesinde temizlik işi, `pending-ttl` kadar eski sahipsiz içerik). V134 içeriği `id = message_attachments.id` ile taşındı |
| `message_reactions` | message_id FK (ON DELETE CASCADE), user_id REF, emoji, reacted_at | **V135 ile uygulandı** (MSG-23). Öneri tablosundaki PK (message_id, user_id, emoji) yerine **PK (message_id, user_id)**: kişi başına mesaj başına tek tepki (upsert). CHECK char_length(emoji) 1–32; ix (user_id) (hesap silme). Sayfa özeti PK ile tek sorgu; herkesten silmede satırlar silinir |
| `message_read_ranges` | id, conversation_id FK (ON DELETE CASCADE), user_id REF, from_seq, to_seq, read_at | Öneri tablosundaki mesaj başına `message_reads` yerine **okuma aralığı** kullanıldı (MSG-11/12): üyenin işaretçisi her gerçek ilerlediğinde bir kapalı aralık `[eski last_read_seq + 1, yeni last_read_seq]` ve okuma saati yazılır; satır sayısı mesaj sayısıyla değil ilerleme sayısıyla büyür (gönderim de bir ilerlemedir). CHECK from_seq ≥ 1, from_seq ≤ to_seq; ix (conversation_id, user_id, to_seq) (mesajı kapsayan aralığı bulma). `join`/`rejoin` aralık yazmaz; ayrılan/çıkarılan üyenin satırları silinmez (listede kullanılmaz). Migration öncesi okumalar için satır yoktur, `readAt` `null` döner (geçmişe dönük doldurma yok) — **V133 ile uygulandı** |
| `message_hidden_for_users` | user_id REF, message_id FK (ON DELETE CASCADE), hidden_at | **V135 ile uygulandı** (MSG-25 benden sil). PK (user_id, message_id) (geçmiş, son mesaj ve okunmamış sorgularındaki `not exists`); ix (message_id) (olay alıcıları, cascade). Satır yalnız kullanıcının eylemiyle oluşur; idempotent `on conflict do nothing` |
| `rate_limit_windows` | user_id REF, bucket, window_start, hits | **V137 ile uygulandı** (LTZ-UMT-MSG-07). Kullanıcı başına dakikalık oran sayacı (GIF arama `gif-search`, tepki `reaction`); PK (user_id, bucket, window_start), CHECK hits ≥ 1, ix (bucket, window_start) temizlik için. Tek atomik `insert … on conflict do update … where hits < sınır returning`; tüm örnekler ortak sınır. Eski pencereler dakikada bir silinir; hesap silmede kullanıcının satırları silinir |
| `stream_relay_events` | id (bigserial), created_at, payload (text) | **V137 ile uygulandı** (LTZ-UMT-MSG-07, ADR 0001). Canlı akış olaylarının örnekler arası aktarımı: alıcı başına JSON yükleri tek satırda, kimlik `pg_notify('ltz_messaging_stream', id)` ile duyurulur. ix (created_at); 5 dakikadan eski kayıtlar dakikada bir silinir. Akış kapatma bildirimi satır yazmaz |
| `outbox_events` | §2.4 — **V132 ile uygulandı** (olay: `MessageSent`; bkz. `docs/api.md` → MESSAGING → Giden olay sözleşmeleri). **V138 (LTZ-UMT-MSG-08):** ix (occurred_at) — saklama temizliği. Relay `FOR UPDATE SKIP LOCKED` ile alır, `attempts`/`next_attempt_at`/`sent_at` kullanılır (`SENT`, 10. denemede `FAILED`); teslim hedefi notification-service (adaptör `notification`, varsayılan). 7 günden eski olaylar durumdan bağımsız silinir | `inbox_events` Messaging bir olay tüketmediği için yok (Social olayları yerine engel `blocks/check` ile senkron sorulur) |

### 3.9 lfp_db — lfp-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `lfp_listings` | id, owner_id REF, game_id REF, game_title_snapshot, platform, skill_level (nullable), players_needed, play_time_start, play_time_end, mic_required, description, status (OPEN, CLOSED, EXPIRED), expires_at, created_at, updated_at, closed_at, version | **V141 ile uygulandı** (LTZ-UMT-LFP-01). CHECK platform IN ('PC', 'PLAYSTATION', 'XBOX', 'NINTENDO_SWITCH', 'MOBILE', 'OTHER'); CHECK status IN ('OPEN', 'CLOSED', 'EXPIRED') — öneri tablosundaki `FULL` yok (katılım/kontenjan takibi kapsam dışı, LFP-14 aktif/kapalı/süresi dolmuş der); CHECK players_needed 1–50; CHECK game_title_snapshot 1–500, skill_level NULL ya da 1–50, description 1–1000 (btrim sonrası); CHECK play_time_end yalnız play_time_start ile ve ondan sonra; CHECK expires_at created_at + 1 saat ile + 7 gün arası; CHECK closed_at yalnız CLOSED'da dolu. Partial ix (created_at desc, id desc) WHERE OPEN (liste), partial ix (game_id, platform) WHERE OPEN (arama), partial ix (expires_at) WHERE OPEN (süre dolumu), ix (owner_id, created_at desc) (sahibin ilanları, sınırlar, hesap silme) |
| `lfp_listing_roles` | listing_id FK (ON DELETE CASCADE), position, role | **V141 ile uygulandı**. Öneri tablosundaki `roles jsonb` yerine: sıralı (`position` 0–4, PK (listing_id, position)) ve rol süzgeci için ix (lower(role)). CHECK role 1–30 (btrim sonrası). Aynı ilanda büyük/küçük harf farkıyla tekrar uygulamada engellenir (liste güncellenirken satırlar yerinde değiştiğinden ertelenemeyen tekil indeks konmadı) |
| `lfp_reports` | id, listing_id FK, reporter_id REF, reason, status, created_at | UQ (listing_id, reporter_id) — **henüz yok** (LFP-01..18 kapsamında ilan raporlama görevi yok) |
| `outbox_events`, `inbox_events` | §2.4 | |

> İlan sahibiyle iletişim messaging-service üzerinden yapılır; lfp_db mesaj saklamaz.

### 3.10 community_db — community-service (Nisa)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `forums` | id, game_id REF nullable, slug, title, description, status (VISIBLE, HIDDEN), created_by REF, created_at, updated_at, version | **V96 ile uygulandı** (COM-19). UQ `slug`, CHECK slug `^[a-z0-9]+(-[a-z0-9]+)*$` (3–80), başlık 1–120, status ∈ VISIBLE, HIDDEN; `slug` ve `game_id` sonradan değişmez (entity `updatable=false`). Oluşturma/gizleme moderatör/admin rolü ister. Gizli forumun konuları tüm listelerden ve etkileşimden çıkar. İndeksler: `ix_forums_visible_created_at`, `ix_forums_visible_game_id` (kısmi, `status='VISIBLE'`) |
| `posts` | id, author_id REF, forum_id FK nullable, game_id REF nullable, body, status (VISIBLE, HIDDEN, DELETED), repost_of_id FK nullable, like_count, comment_count, created_at, updated_at, version | Repost orijinale bağlı (COM-20); **V91 ile uygulanan kolonlar:** id, author_id, game_id (REF game-service, FK yok; COM-14'te API'ye açıldı), body, status, created_at, updated_at, deleted_at, version (CHECK: status, body uzunluğu 1–5000, `deleted_at` yalnız `DELETED` durumunda dolu). **V96 (Faz 3):** `forum_id` (uuid, FK → forums `ON DELETE RESTRICT`; forum konusu, oluşturulduktan sonra değişmez), `ix_posts_visible_forum_created_at`. **V97 (Faz 3):** `repost_of_id` (uuid, FK → posts `ON DELETE RESTRICT`; her zaman ORİJİNAL repost olmayan gönderiyi gösterir, zincir yok), `body` artık NULL olabilir (repost'ta isteğe bağlı not) ve `ck_posts_body_length` yeniden tanımlandı: repost olmayan gönderide 1–5000 zorunlu, repost'ta null ya da 1–5000; `ck_posts_repost_not_self`, `ck_posts_repost_plain` (repost'ta `forum_id` ve `game_id` null); UNIQUE kısmi indeks `ux_posts_one_repost_per_user (author_id, repost_of_id)` (`repost_of_id` dolu ve `status <> 'DELETED'`), `ix_posts_repost_of_id`. **V93 (Faz 2):** `category` (varchar(32), CHECK ∈ GENERAL, GUIDE, QUESTION, SCREENSHOT, varsayılan GENERAL), `like_count`/`comment_count` (integer, ≥ 0, varsayılan 0; beğeni/yorum uçlarıyla atomik `update ... set x = x ± 1` ile güncellenir, entity'de `updatable=false` olduğundan gönderi düzenlemesi sayacı ezmez); `popularity_score` (integer, `generated always as (like_count + comment_count) stored`; popülerlik sıralaması); indeksler: `ix_posts_visible_popularity`, `ix_posts_visible_created_at`, `ix_posts_visible_category_created_at`, `ix_posts_visible_game_id_created_at` (kısmi, `status='VISIBLE'`), `ix_posts_body_trgm` (gin, `lower(body) gin_trgm_ops`, `pg_trgm` eklentisi gerekir — süper kullanıcı/DB sahibi izniyle açılır). **V189 (2026-12-18):** `repost_count` (integer, ≥ 0, varsayılan 0; orijinalin görünür repost sayısı, "En fazla yeniden paylaşılan" sıralaması). `posts_maintain_repost_count()` tetikleyicisi repost ekleme, durum değişimi (gizle/geri aç/sil) ve fiziksel silmede (hesap silme) aynı transaction'da günceller; entity'de salt okunurdur. İndeksler `ix_posts_visible_like_count`, `ix_posts_visible_repost_count` (`(sayaç desc, created_at desc, id desc)`, kısmi `status='VISIBLE'`) |
| `post_images` | id, post_id FK, content bytea, mime_type, size_bytes, width, height, sort_order, created_at | **V92 ile uygulandı** (depolama kararı: community_db/bytea; `storage_key` yok, `id` kullanılır). UQ (post_id, sort_order); CHECK sort_order 0–3 (en çok 4 görsel), mime ∈ image/jpeg, image/png, size ≤ 2 MiB; FK `ON DELETE RESTRICT` |
| `post_likes` | post_id FK, user_id REF, created_at | **V94 ile uygulandı** (COM-06). PK (post_id, user_id) mükerrer beğeniyi engeller; FK `ON DELETE RESTRICT`; `ix_post_likes_user_id`. Ekleme `insert ... on conflict do nothing` ile idempotent; `posts.like_count` aynı transaction'da güncellenir |
| `comments` | id, post_id FK, author_id REF, parent_comment_id FK nullable, body, status (VISIBLE, HIDDEN, DELETED), created_at, updated_at, deleted_at, version | **V95 ile uygulandı** (COM-07/08/09). CHECK: status, body 1–2000, `deleted_at` yalnız `DELETED`, `parent_comment_id <> id`; FK'ler `ON DELETE RESTRICT`. Sınırsız iç içe yanıt: yanıtlar üst yorum başına keyset okunur (özyinelemeli sorgu yok). Soft delete; yanıtı olan silinmiş yorum satır olarak kalır. İndeksler: `ix_comments_post_top_level`, `ix_comments_parent` (kısmi), `ix_comments_author_id`. `posts.comment_count` = VISIBLE yorum sayısı |
| `community_reports` | id, target_type (POST, COMMENT), target_id, target_author_id REF, reporter_id REF, reason, detail, status (OPEN, RESOLVED, DISMISSED), created_at, updated_at, version | **V99 ile uygulandı** (COM-16). UQ (target_type, target_id, reporter_id); `target_id` polimorfik mantıksal referanstır (FK yok); CHECK: target_type, reason ∈ SPAM, HARASSMENT, HATE_SPEECH, SEXUAL_CONTENT, VIOLENCE, ILLEGAL_CONTENT, MISINFORMATION, OTHER, status, `reporter_id <> target_author_id`; indeksler: `ix_community_reports_reporter_created` (saatlik sınır), `ix_community_reports_target`, `ix_community_reports_open` (kısmi, `status='OPEN'`). Durum yalnız admin-service kararıyla (`ModerationActionTaken`) OPEN'dan çıkar |
| `user_blocks` | blocker_id REF, blocked_id REF, created_at | **V100 ile uygulandı** (COM-21). PK (blocker_id, blocked_id); CHECK blocker ≠ blocked; `ix_user_blocks_blocked_id`. Veri sahibi social-service'tir; bu tablo `UserBlocked` / `UserUnblocked` olaylarının yerel okuma yansımasıdır (iki yönlü gizleme ve etkileşim engeli) |
| `user_block_markers` | blocker_id REF, blocked_id REF, last_event_at | **V182 ile uygulandı** (COM-21). PK (blocker_id, blocked_id); CHECK blocker ≠ blocked; `ix_user_block_markers_blocked_id`. Çift için uygulanmış en yeni engelleme olayının `occurredAt` değeri (tombstone: engel kalkınca da kalır); geç gelen eski `UserBlocked` / `UserUnblocked` yeni durumu ezmesin diye kullanılır. Yalnız yerel projeksiyondur, hesap silmede silinir |
| `outbox_events`, `inbox_events` | §2.4 | **V98 ile uygulandı** (§2.4 şeması + `ck_outbox_events_status/attempts`). Outbox: `ContentReported` (→ admin), `CommentCreated`, `PostLiked`, `PostReposted` (→ notification); olay iş verisiyle aynı transaction'da yazılır, relay kapalıyken `PENDING` bekler; `SENT` kayıtlar 14 gün sonra temizlenir. Inbox: `ModerationActionTaken`, `UserBlocked`, `UserUnblocked` için `event_id` tekilleştirmesi |

### 3.11 content_db — content-service (Nisa)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `content_categories` | id, code, kind (PLATFORM, TOPIC), name_tr, name_en, sort_order | **V103 ile uygulandı** (CONT-03). **Sabit liste:** migration 14 kayıt tohumlar (platform: PC, PLAYSTATION, XBOX, NINTENDO_SWITCH, MOBILE, VR; konu: INDUSTRY, RELEASE, UPDATE, ESPORTS, GUIDE, HARDWARE, COMMUNITY, EVENT); sabit UUID'ler kullanılır, yönetim ucu yoktur (yeni kategori yeni migration ister). UQ code; CHECK kind, code `^[A-Z][A-Z0-9_]{1,31}$` **V108:** `CAMPAIGN` (TOPIC) eklendi; liste 15 kayıttır. `CAMPAIGN` yalnız kampanya ucuyla atanır. **V200 (2026-12-19):** kind CHECK'i `PLATFORM, TOPIC, GENRE` oldu; 17 oyun türü kategorisi sabit UUID'lerle eklendi (ACTION, ADVENTURE, RPG, STRATEGY, SIMULATION, SHOOTER, SPORTS, RACING, FIGHTING, SURVIVAL, HORROR, PUZZLE, PLATFORMER, MMO, MOBA, BATTLE_ROYALE, INDIE); liste 32 kayıttır. |
| `content_category_assignments` | content_id FK (ON DELETE CASCADE), category_id FK (ON DELETE RESTRICT) | **V103 ile uygulandı.** İçerik başına birden çok kategori (en çok 5, uygulama kuralı; önceki taslaktaki tekil `contents.category_id` yerine çoka-çok bağlantı seçildi: bir haber hem platform hem konu taşır). PK (content_id, category_id); IX (category_id, content_id) kategori filtresi için. İçerik silinince bağlantılar kalıcı silinir |
| `contents` | id, author_id REF, type (NEWS, ANNOUNCEMENT, USER_CONTENT), status (DRAFT, PUBLISHED, REMOVED, ARCHIVED), default_locale, content_hash, created_at, updated_at, deleted_at, version | **V101 ile uygulandı** (CONT-05/06/07/08/18). CHECK: type, status, default_locale (`tr`/`en`), `char_length(content_hash)=64`. ANNOUNCEMENT yalnız admin (uygulama kuralı). **Silme (LTZ-NIS-CONT-01 kararı):** `deleted_at` silme işareti konur (ayrı DELETED durumu yok; durum makinesi değişmedi), **aynı transaction'da** `content_translations` ve `content_images` satırları kalıcı olarak silinir ve `content_hash` nötr değerle (64 sıfır) değiştirilir; silinen metin için saklama süresi 0 gün. Silinmiş satırlar saatlik oluşturma kotasına sayılmaya devam eder (silme kotayı sıfırlamaz). **Hesap silmede** kullanıcının tüm `contents` satırları (taslak, yayımlanmış, önceden silinmiş) kalıcı silinir (cascade ile çeviri/görseller de): ayrı görev. `content_hash` (SHA-256, büyük/küçük harf ve boşluk farkı yok sayılır): kısmi UQ `(author_id, type, content_hash) WHERE deleted_at IS NULL` mükerrer içeriği yarışta bile engeller; silinen içerik aynı metni engellemez. IX `(author_id, created_at desc)` (saatlik oluşturma sınırı, silinenler dahil). **V104 ile eklenen kolonlar (CONT-02):** `game_id` uuid null (REF, game-service oyun kataloğu; FK yok, oyun yazarken game-service'te doğrulanır), `published_at` timestamptz null (yayın anı), `featured` boolean not null default false, `featured_at`, `featured_by` (öne çıkaran ADMIN, REF). CHECK `ck_contents_published_at`: `(status = 'DRAFT') = (published_at IS NULL)`; CHECK `ck_contents_featured`: öne çıkarma yalnız `PUBLISHED` durumunda ve `featured_at`/`featured_by` doluyken. Kısmi indeksler (yalnız `status='PUBLISHED' AND deleted_at IS NULL` satırlarında): IX `(published_at desc, id desc)` akış ve keyset sayfalama için, IX featured için, IX `(game_id, published_at desc)` oyun filtresi için. Silmede `featured` temizlenir. **V106 ile eklenen kolonlar (CONT-10):** `removed_at`, `removed_by` (REF, moderatör/yönetici), `removed_reason` varchar(500) null; CHECK `ck_contents_removal`: `REMOVED` durumu ile üç kolon birlikte dolu/boştur, gerekçe btrim sonrası 1-500 karakter. Bu kolonlar yalnız **geçerli** kaldırmayı gösterir; geri alınınca temizlenir, geçmiş `content_moderation_actions` tablosundadır. **Henüz eklenmeyen:** slug (UQ) **V108:** `event_id` REF event-service (nullable; CHECK yalnız `ANNOUNCEMENT`), `campaign_starts_at`, `campaign_ends_at` (bitiş doluysa kampanya içeriği; başlangıç doluysa bitiş zorunlu ve sonra; durum saklanmaz). Kısmi indeksler: `event_id`, `campaign_ends_at`; yönetim listesi `(type, created_at, id)`. Mükerrer tekil indeksi nil UUID yazarı dışlar (anonimleştirilmiş duyuru; saklama ayarı kapalıyken böyle satır oluşmaz). **V200 (2026-12-19):** `upvote_count`, `downvote_count`, `comment_count` integer NOT NULL DEFAULT 0 (CHECK ≥ 0); oy/yorumla aynı transaction'da satır kilidiyle güncellenir (akış kartı sayım sorgusu yapmaz). Düzenleme `published_at`'i değiştirmez. |
| `content_translations` | content_id FK (ON DELETE CASCADE), locale, title, summary, body | **V101 ile uygulandı.** PK (content_id, locale). CHECK: locale, title 1–150, summary null ya da 1–500, body null ya da 1–20000 (btrim sonrası). Taslakta özet/gövde null olabilir. Her içerikte `contents.default_locale` dilindeki çeviri bulunur (silinemez); CONT-15 ile diğer dil (`tr`/`en`) uygulama uçlarıyla eklenir ve silinir (ek migration gerekmedi). Akış istenen dildeki çeviriyi, yoksa ilk dili gösterir; arama içeriğin tüm dillerinde yapılır. **V105 ile `pg_trgm` eklentisi ve GIN indeksleri:** `ix_content_translations_title_trgm`, `_summary_trgm`, `_body_trgm` (ifadeler `lower(title)`, `lower(summary)`, `lower(body)`, `gin_trgm_ops`); arama sorgusunun `lower(sütun) like lower(:q) escape '!'` ifadeleriyle birebir aynıdır (§4 metin arama kuralı) |
| `content_images` | id, content_id FK (ON DELETE CASCADE), content bytea, mime_type, size_bytes, width, height, sort_order, created_at | **V102 ile uygulandı** (depolama kararı: content_db/bytea, community-service ile aynı; `storage_key`/`alt_tr`/`alt_en` yok — alt metin CONT-15 fazına bırakıldı). CHECK: mime_type `image/jpeg`/`image/png`, size 1–2 MiB, boyutlar > 0, sort_order 0–5; UQ (content_id, sort_order). İçerik silinince baytlar uygulamada fiziksel silinir **V108:** `alt_tr`, `alt_en` varchar(300) nullable (doluysa btrim sonrası 1–300). |
| `content_sources` | id, content_id FK (ON DELETE CASCADE), title, url, source_date, sort_order | **V103 ile uygulandı** (CONT-16). CHECK: title 1–150 (btrim), url `^https://[^[:space:]]+# LTZ (LobbyTwoZero) — Veritabanı Tasarımı

> İlgili belgeler: [er-diagram.md](er-diagram.md) (diyagramlar), [architecture.md](architecture.md) (event'ler, Saga), [SECURITY.md](SECURITY.md) §9.

## 1. Mevcut altyapı `[MEVCUT]`

- Tek PostgreSQL 17 instance (`postgres:17-alpine`), DEV host portu `127.0.0.1:5542`.
- `postgres/init/01-create-databases.sql` 17 veritabanı oluşturur; her birinde `public` şeması kullanılır.
- Her servis `jdbc:postgresql://${POSTGRES_HOST}:${POSTGRES_PORT}/${DB_<SVC>_NAME}` ile **yalnız kendi** veritabanına bağlanır.
- Hikari: `DB_POOL_MAX_SIZE=3`, `DB_POOL_MIN_IDLE=1` (17 servis × havuz < PostgreSQL `max_connections`).
- JPA: `ddl-auto=validate`, `open-in-view=false`. Flyway: `enabled=true`, `locations=classpath:db/migration`.
- API Gateway veritabanı kullanmaz.

| Veritabanı | Servis | Sahip |
| --- | --- | --- |
| auth_db | auth-service | Kerem |
| user_db | user-service | Kerem |
| mail_db | mail-service | Kerem |
| game_db | game-service | Hamza |
| library_db | library-service | Hamza |
| review_db | review-service | Hamza |
| social_db | social-service | Umut |
| messaging_db | messaging-service | Umut |
| lfp_db | lfp-service | Umut |
| community_db | community-service | Nisa |
| content_db | content-service | Nisa |
| event_db | event-service | Nisa |
| hardware_db | hardware-service | Alper |
| recommendation_db | recommendation-service | Alper |
| performance_db | performance-service | Alper |
| admin_db | admin-service | Ortak |
| notification_db | notification-service | Ortak |

## 2. Ortak kurallar

### 2.1 Sahiplik ve referanslar

- **Database-per-service.** Bir servis başka DB'ye SQL/JPA ile erişmez, cross-database join yapmaz.
- Servisler arası ilişki **REF** (mantıksal referans) olarak tutulur: yalnız `uuid` sütunu, **FK constraint yok**. Varlık doğrulaması API veya event ile yapılır.
- Servis içi ilişkiler **FK** constraint ile korunur; silme davranışı (`ON DELETE CASCADE/RESTRICT`) bilinçli seçilir.
- Başka servisten gelen görüntüleme verisi (ör. kullanıcı adı, oyun adı) gerekirse **snapshot/önbellek sütunu** olarak tutulur ve event ile güncellenir; doğruluk kaynağı sahibi servistir.

### 2.2 Adlandırma ve tipler

| Konu | Kural |
| --- | --- |
| Tablo / sütun | `snake_case`, tablo adı çoğul (`hardware_profiles`) |
| Birincil anahtar | `id uuid` (uygulamada üretilir, UUIDv7 tercih) |
| Referans sütunu | `<varlik>_id` (`user_id`, `game_id`) |
| Zaman | `timestamptz`, **UTC** (`TZ=UTC`); `created_at`, `updated_at`, gerekirse `deleted_at` |
| Optimistic lock | `version bigint not null default 0` (`@Version`) — eşzamanlı güncellenen tablolarda |
| Durum/enum | `varchar(32)` + `CHECK (status IN (...))`; PostgreSQL native enum kullanılmaz (migration kolaylığı) |
| Para | `numeric(12,2)` + `currency char(3)` |
| Metin | Sınırlı alanlar `varchar(n)`; uzun içerik `text` + uygulama/CHECK uzunluk sınırı |
| Esnek veri | `jsonb` yalnız şeması gerçekten değişken veride (ör. sağlayıcı ham metadata, event payload) |
| Boolean | `not null default false` |
| Kısıt adları | `pk_<tablo>`, `fk_<tablo>_<ref>`, `uq_<tablo>_<sütunlar>`, `ck_<tablo>_<kural>`, `ix_<tablo>_<sütunlar>` |

### 2.3 Silme ve saklama

- Kullanıcı içeriğinde (inceleme, gönderi, mesaj, ilan) **soft delete** (`deleted_at`) + moderasyon için `HIDDEN` durumu; kişisel veri silme talebinde (AccountDeleted) kalıcı silme veya anonimleştirme.
- Ölçüm, log ve teknik tablolarda saklama süresi tanımlanır ve zamanlanmış görevle temizlenir (bkz. §5).

### 2.4 Teknik tablolar (event/idempotency kullanan her serviste)

```sql
-- Outbox: iş verisiyle aynı transaction'da yazılır
create table outbox_events (
  id             uuid primary key,
  aggregate_type varchar(64)  not null,
  aggregate_id   uuid         not null,
  event_type     varchar(128) not null,
  event_version  int          not null default 1,
  payload        jsonb        not null,
  occurred_at    timestamptz  not null,
  status         varchar(16)  not null default 'PENDING'
                 check (status in ('PENDING','SENT','FAILED')),
  attempts       int          not null default 0,
  next_attempt_at timestamptz,
  sent_at        timestamptz
);
create index ix_outbox_events_status_next on outbox_events (status, next_attempt_at);

-- Inbox: tüketilen event'lerin tekilleştirilmesi
create table inbox_events (
  event_id     uuid primary key,
  event_type   varchar(128) not null,
  producer     varchar(64)  not null,
  processed_at timestamptz  not null
);

-- Idempotency: Idempotency-Key ile gelen mutasyonlar
create table idempotency_records (
  id              uuid primary key,
  user_id         uuid         not null,
  idempotency_key varchar(128) not null,
  request_hash    varchar(64)  not null,
  response_status int,
  response_body   jsonb,
  created_at      timestamptz  not null,
  expires_at      timestamptz  not null,
  constraint uq_idempotency_records_user_key unique (user_id, idempotency_key)
);
```

- Aynı anahtar farklı `request_hash` ile gelirse `409/422` döner.
- `audit_logs` (admin-service ve auth-service'te zorunlu; diğerlerinde moderasyon işlemi varsa): `id, actor_id, actor_role, action, target_type, target_id, reason, metadata jsonb, request_id, created_at` — **append-only**, güncelleme/silme yok.

## 3. Servis bazlı tablolar `[ÖNERİ]`

Gösterim: **PK** birincil anahtar, **FK** servis içi yabancı anahtar, **REF** servisler arası mantıksal referans, **UQ** tekillik.

### 3.1 auth_db — auth-service (Kerem)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `accounts` | id, email, email_normalized, username, username_normalized, password_hash (nullable: yalnız OAuth), status, email_verified_at, two_factor_enabled, failed_login_count, locked_until, version | UQ email_normalized, UQ username_normalized; status ∈ PENDING_VERIFICATION, ACTIVE, SUSPENDED, BANNED, DISABLED, DELETION_REQUESTED, DELETED |
| `roles` | id, code (PLAYER, CONTENT_CREATOR, GAME_DEVELOPER, MODERATOR, ADMIN) | UQ code |
| `account_roles` | account_id FK, role_id FK, granted_by REF, granted_at | PK (account_id, role_id) |
| `external_identities` | id, account_id FK, provider (STEAM, GOOGLE), provider_subject, linked_at | UQ (provider, provider_subject) — giriş amaçlı |
| `email_verification_codes` | id, account_id FK, code_hash, expires_at, attempts, consumed_at | Kod düz saklanmaz |
| `password_reset_tokens` | id, account_id FK, token_hash, expires_at, consumed_at | Tek kullanımlık |
| `two_factor_secrets` | account_id PK/FK, secret_encrypted, recovery_codes_hash jsonb, enabled_at | Şifreli |
| `refresh_tokens` | id, account_id FK, family_id, token_hash, issued_at, expires_at, revoked_at, replaced_by, user_agent_hash, ip_hash | Rotation + replay tespiti (family iptali) |
| `account_status_history` | id, account_id FK, from_status, to_status, reason, actor_id REF, until, created_at | Askı süresi `until` |
| `security_events` | id, account_id FK nullable, type, ip_hash, created_at | AUTH-15; parola/token yok |
| `auth_notification_outbox` | id, account_id FK (CASCADE), idempotency_key, notification_type, recipient_ciphertext, recipient_nonce, key_version, request_locale, attempts, next_attempt_at, last_error, occurred_at, created_at | B12; alıcı AES-256-GCM (AAD = account_id); teslim edilince ya da 7 gün dolunca silinir |
| `audit_logs`, `outbox_events`, `idempotency_records` | §2.4 | |

### 3.2 user_db — user-service (Kerem)

**Uygulanan (2026-10-30, LTZ-KER-USER-01 faz 1a): `V71__create_user_profile_tables.sql`** — `user_profiles`, `user_media`, `inbox_events`. Aşağıdaki tablo hedef taslaktır (`[ÖNERİ]`); `privacy_settings`, `user_preferences` ve `linked_accounts` sonraki fazlarda V72–V74 ile gelir.

- `user_profiles`: `user_id` PK (Auth REF), `username_snapshot`/`username_normalized` (Auth'tan `UserRegistered` ile; ikisi birlikte dolu ya da boş, normalize için kısmi tekil indeks), `display_name` ≤32, `bio` ≤500, `player_types` (en çok 2), `favorite_genres` ve `favorite_platforms` (en çok 10) **`text[]`** (düz string listeleri için `jsonb` yerine; Hibernate'in JSON eşlemesine bağımlılık yok, CHECK ile kardinalite sınırlı), `country` ISO alpha-2, `account_status` (Auth'taki durumun kopyası, `varchar` + CHECK), `status_changed_at` (eski `AccountStatusChanged` olayı yeni durumu ezmesin), `onboarding_completed_at`, `created_at`, `updated_at`, `version`. Taslaktaki `avatar_key`/`cover_key` sütunları yerine görseller `user_media` tablosundadır.
- `user_media` (faz 1b ile kullanımda): `kind` (`AVATAR|COVER`), `storage_key` (rastgele 128 bit, tekil), `content_type`, `byte_size` (iki sürümün toplamı), `width`, `height` (büyük sürüm), `frame_count`, `status` (`CURRENT|PENDING_DELETE`). `user_id` FK **`ON DELETE CASCADE`**; kullanıcı başına her tür için tek `CURRENT` satır (kısmi tekil indeks). Dosyalar diskte (`user_media` volume'ü): `<anahtar>.<uzantı>` ve `<anahtar>-s.<uzantı>`. `PENDING_DELETE` satırları yükleme sayacı penceresi (1 saat) dolana kadar tutulur çünkü saatlik yükleme sınırı bu satırlardan hesaplanır.
- `inbox_events`: `event_id` PK, `event_type`, `producer`, `processed_at`. Olay yükü ve hesap kimliği saklanmaz.
- `outbox_events` bu serviste henüz yoktur: giden olay üreten bir tüketici talebi çıkınca eklenir.
- `inbox_events` satırları §5'teki 30 günlük süre dolunca zamanlanmış işle silinir (`ltz.user.inbox.retention`, en az 1 gün).

**Uygulanan (2026-12-12): `V77__create_erased_accounts.sql`** — `erased_accounts`: `user_id` PK (Auth REF, FK yok), `erased_at`. Verisi silinen hesabın profilinin, kalan token ömründeki istekler ya da gecikmiş olaylarla yeniden oluşmasını engeller. Kişisel veri tutmaz.

**Uygulanan (2026-10-30, LTZ-KER-USER-04): `V73__create_user_preferences.sql`** — `user_preferences`: `user_id` PK/FK (`ON DELETE CASCADE`), `locale` (`tr|en`), `theme` (`LIGHT|DARK|SYSTEM`), `reduced_motion`, `compact_layout` (sınırlı arayüz tercihleri; taslaktaki `favorite_genres`/`platforms` profilde durur), `updated_at`, `version`. Satır yoksa varsayılanlar geçerlidir. Onboarding durumu ayrı tablo değil, `user_profiles.onboarding_completed_at` sütunudur.

**Uygulanan (2026-10-30, LTZ-KER-USER-03): `V74__create_linked_accounts.sql`** — `linked_accounts`: `id` PK, `user_id` FK (`ON DELETE CASCADE`), `provider` (CHECK `STEAM`), `external_id` (Steam için `^[0-9]{17}$`, kaldırılınca `NULL`), `active`, `show_on_profile` (varsayılan `false`; yalnız `active` iken `true` olabilir), `consent_at`, `linked_at`, `changed_at` (durumu belirleyen son olayın `occurredAt` değeri), `version`. `UQ(user_id, provider)`, `UQ(provider, external_id)`. Satır Auth olaylarıyla yazılır; kaldırılan bağlantı `active=false` olarak kalır ki gecikmiş eski bir "bağlandı" olayı onu geri getiremesin. Token ya da başka kimlik verisi saklanmaz.

**Uygulanan (2026-11-09, LIB-14): `V76__create_user_consents.sql`** — `user_consents`: `user_id` PK/FK (`ON DELETE CASCADE`), `recommendation_granted` (kişiselleştirilmiş öneri için favori/bitirilen oyun verisinin işlenmesine açık rıza), `recommendation_changed_at` (son kararın zamanı), `updated_at`, `version`. Satır yoksa rıza yoktur (varsayılan izin yok). Geri çekilen rıza silinmez, `false` olur. Görünürlükten (`privacy_settings`) bilinçli olarak ayrıdır: işleme amacı ayrı rızaya bağlıdır.

**Uygulanan (2026-10-30, LTZ-KER-USER-02): `V72__create_privacy_and_social_projection.sql`**

- `user_profiles.display_name_normalized` (varchar 64): arama anahtarı; Java'da `UserProfile.normalize` ile üretilir (yerelden bağımsız küçük harf + Türkçe `ı`/`i̇` → `i`). Kısmi `text_pattern_ops` indeksleri: `username_normalized` ve `display_name_normalized`, yalnız `account_status='ACTIVE'`.
- `privacy_settings`: `user_id` PK/FK (`ON DELETE CASCADE`), dört alan görünürlüğü (`PUBLIC|FRIENDS|PRIVATE`), `guest_profile_access` (`BASIC|DETAILED`), `updated_at`, `version`. Satır yoksa varsayılanlar geçerlidir (taslaktaki `activity_visibility` yerine kütüphane/oyun geçmişi tek alandır).
- `social_friendships` (`user_low_id`, `user_high_id`, `active`, `changed_at`) ve `social_blocks` (`blocker_id`, `blocked_id`, `active`, `changed_at`): social-service olaylarının yansıması (REF, FK yok). Kaldırılan ilişki `active=false` olarak kalır; daha eski `changed_at` ile gelen olay yeni durumu ezmez.
- `profile_counters`: Library/Review'dan gelen **mutlak** sayılar ve kaynak başına `*_changed_at`; `NULL` = kaynaktan henüz veri yok. Profil olmadan da gelebilir (FK yok), hesap silmede ayrıca silinir.

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `user_profiles` | user_id PK (REF auth.accounts), display_name, username_snapshot, bio, avatar_key, cover_key, country, onboarding_completed_at, version | Profil tamamen gizlenemez |
| `privacy_settings` | user_id PK/FK, library_visibility, hardware_visibility, friends_visibility, performance_visibility, activity_visibility | Değerler: PUBLIC, FRIENDS, PRIVATE |
| `user_preferences` | user_id PK/FK, locale, theme, favorite_genres jsonb, platforms jsonb | Tema dilden bağımsız |
| `linked_accounts` | id, user_id FK, provider (STEAM, DISCORD), external_id, display_name, access_token_encrypted, refresh_token_encrypted, scopes, consent_at, linked_at | UQ (provider, external_id); UQ (user_id, provider) |
| `inbox_events`, `outbox_events` | §2.4 | |

### 3.3 mail_db — mail-service (Kerem)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `mail_messages` | id, idempotency_key, request_hash, type, recipient_user_id REF, recipient_email (terminalde NULL), recipient_masked, locale (NULL = TR+EN), payload_encrypted bytea, payload_key_version, status, attempts, next_attempt_at, lease_until, expires_at, last_error_code, created_at, updated_at, sent_at, version | UQ idempotency_key; status ∈ PENDING, PROCESSING, SENT, FAILED; type CHECK |
| `mail_delivery_attempts` | id, message_id FK (ON DELETE CASCADE), attempt_no, attempted_at, result, smtp_code, error_code, duration_ms | Hata metni ve adres saklanmaz |

> Şablonlar veritabanında değil kaynak dosyalarındadır (`V86` `mail_templates` tablosunu kaldırdı).

**Uygulanan (2026-12-12): `V89__create_erased_accounts.sql`** — `erased_accounts`: `user_id` PK (Auth REF, FK yok), `erased_at`. Verisi silinen hesap için sonradan gelen bilgilendirme isteklerinin kuyruğa yazılmasını engeller. Kişisel veri tutmaz.

> Gerçek şema `V81__create_mail_tables.sql` ve sonrasıdır. Mail olay tüketmediği için `inbox_events` bu serviste **yoktur**; ayrı `idempotency_records` da yoktur (tekillik `uq_mail_messages_idempotency_key`).

> Doğrulama kodu/sıfırlama linki gibi hassas değişkenler `payload_encrypted` içinde AES-256-GCM ile şifreli tutulur; terminal durumda payload silinir, tam adres NULL olur ve yalnız maskeli kopya kalır.

### 3.4 game_db — game-service (Hamza)

**10 Kasım 2026 kaynak güncellemesi — Steam durum bilgileri ve Steam fiyatı (V31 ve V173 tablo tanımlarında):**
- `games` tablosu (V31) dört boş başlayan kolon taşır: `free boolean` (Steam ücretsiz), `coming_soon boolean` (henüz çıkmamış), `adult boolean` (Steam içerik
  tanımlayıcısı 3 veya 4: +18) ve `delisted_at timestamptz` (Steam art arda tanımadığı, mağazadan kaldırılmış oyun; kayıt silinmez). **null = bilinmiyor**; Steam oyunu
  tanımadıysa false varsayılmaz. Yalnız Steam tarafından (arka plan taraması) yazılır; yönetici düzenlemesi yoktur.
- `game_price_quotes.source` CHECK'i (V173) `('ITAD','STEAM')` kabul eder ("Steam" mağaza satırı Steam'in kendi fiyatından gelebilir; ITAD'in Steam satırının yerine geçer).
- Bu alanlar önce V176 olarak yazıldı; kullanıcı kararıyla ve tek seferlik kural istisnasıyla ilgili tablo tanımlarına taşındı (bkz. `docs/decisions/migrations.md`); yeni
  migration numarası harcanmadı. Aktif kaynak zinciri V31–V40 + V171–V175. Eski dump'ı yüklemiş olanlar yeni dump'ı `--replace` ile yüklemelidir (checksum değişti).
- **Provenance işaretleri** (`game_metadata_provenance.field`, tablo değişikliği yok): `STEAM_TYPE` (Steam mağaza türü incelendi; UNKNOWN 7 gün bekler),
  `IGDB_TYPE_CHECK` (Steam türüyle sınıflı kaydın IGDB'ye yeniden sorulması), `STEAM_UNRECOGNISED` (Steam'in oyunu ilk tanımadığı an; delist onayı ≥20 saat
  sonra ikinci gözlemle), `RELEASE_STATUS`, `DLC_PARENT`. **Tür kanıt sırası:** yönetici kilidi > IGDB > Steam mağaza türü (`type=0` ana oyun, `type=4` DLC;
  yedek). Steam kaynaklı `GAME_TYPE` kaydının kaynağı `STEAM`'dir ve IGDB kanıt verince `IGDB`'ye döner.
- **Dump:** fiyat tablolarının (`game_price_quotes`, `game_price_refresh_state`) VERİSİ dump'a konmaz (şema kalır); fiyatlar ömürleri dolunca gizlenir ve
  dağıtım anında bayattır. Manifestte bu tabloların sayısı 0'dır (`excludedDataTables`).

**5 Kasım 2026 kaynak güncellemesi — GAME-24:** V173, `game_price_quotes`
(game_id FK, ülke, para birimi, mağaza, regular/current numeric(19,4), indirim,
ITAD URL'si, sağlayıcı zamanı, çekim ve sona erme zamanı), `game_price_refresh_state`
(oyun/pazar tekilliği, AVAILABLE/NO_OFFER/FAILED, checked_at, next_attempt_at,
güvenli hata kodu) ve `game_price_sync_lock` (tek worker kiralaması) ekler.
UUID PK, timestamptz, version bigint ve para/durum CHECK kuralları kullanılır.
Fiyatlar kişisel veri değildir; başka DB'ye erişim yoktur. **12 Kasım 2026 — V176:** `game_price_market_demand` (UUID PK, ülke, para birimi, `demand_date`, `read_count`, `version`; (ülke, para birimi, gün) tekil) hangi fiyat pazarlarının okunduğunu günlük sayaçla tutar; arka plan yenilemesi yalnız sabit ve talep gören pazarlar için çalışır. Kişisel veri ve FK yoktur; 45 günden eski satırlar silinir. Süresi dolmuş fiyat
indirim filtresine katılmaz; başarısız yenileme eski snapshot'ı silmez. Gerçek
DEV'e bu çalışma kapsamında uygulanmadı. Aktif kaynak zinciri V31–V40 + V171–V173;
aşağıdaki başlangıç şema/DEV bilgileri tarihsel kayıttır.

**2026-10-24 ek yükseltme:** V171–V180 Game'e açıkça tahsis edildi; aktif kaynak
zinciri V31–V40 + `V171__enable_controlled_account_erasure.sql` oldu. V171 yalnız
hesap silme fonksiyonu/koruması ekler; migration çalışırken mevcut veri değişmez.
`game_account_erasure_context`: UUID PK, unique transaction_id bigint, account_id REF,
created_at timestamptz, version bigint. Yalnız silme transaction'ında oluşup aynı
transaction'da kaldırılır; kalıcı silinmiş hesap listesi değildir. Normal audit
UPDATE/DELETE yasağı korunur; özel fonksiyon ilgili aktörleri nil UUID'ye çevirip
metinleri NULL/sabit evidence yapabilir. Kendi grant/içerik/medya/not/feedback satırları
silinir; revoke CHECK korunur. API ve politika: Game Auth belgesi §14.
DEV'e bu çalışma kapsamında uygulanmadı. Aşağıdaki V31–V40/21 tablo bilgileri
2026-10-21 başlangıç kurulumu ve tarihsel eşdeğerlik kaydıdır.

**Başlangıç migration kaynakları yeniden düzenlendi (2026-10-21, açık kullanıcı talimatı).**
Son açık numaralandırma kararıyla aktif zincir kesintisiz **V31–V40**: 10 dosya,
0 ALTER TABLE. Nihai oyun alanları/genel dil listesi/keşif indeksleri V31;
harici kimlikler V32; provider sync/retry V33; identity audit V34; admin yönetimi V35;
grant V36; geliştirici içerikleri V37; dil desteği/provenance V38; başarımlar V39;
özel feedback V40. Aynı numaralı eski DEV migration'larıyla anlamlar karıştırılmamalıdır.
Aşağıdaki tarihsel faz/sürüm atıfları bu ayrımı açıkça belirtir.
Fiziksel nihai şema değişmemiştir. **Güncel DEV (2026-10-21):** `ltz-dev` Compose ortamı
`down -v` ile sıfırlanıp mevcut kaynakla yeniden kuruldu; `game_db` yeni V31–V40 zinciriyle
(10 başarılı Flyway kaydı, V171–V173 yok) çalışıyor. Eski 13 migration geçmişi geri yüklenmedi.
Eski zincirle oluşmuş yerel bir `game_db` yeni kaynaklarla uyumsuzdur ve sıfırlanmalıdır.
Yetkili (JWT'li) canlı uçlar **NOT VERIFIED**'dır.
[Dosya haritası, testler ve tarihsel veri korumalı geçiş planı](../docs-Game%20Service/LTZ-HAM-GAME-Migration-Yeniden-Yapilandirma.md).

Tarihsel Faz 6 DEV dağıtımı (eski zincirde V172/V173, 2026-10-21; yeni aktif kaynaklarda V39/V40). Bu eski DEV geçmişi aynı gün ortam sıfırlanarak ortadan kalkmıştır:

- Tarihsel V172 / aktif V39 `game_achievement_definitions`: UUID PK, game_id FK CASCADE, code/title/
  nullable description, visible, version, UTC created_at/updated_at; UNIQUE(game_id,code)
  ve (game_id,visible,code,id) public sayfalama indeksi. Başarım tanımıdır, oyuncu ilerlemesi değildir.
- Tarihsel V173 / aktif V40 `game_developer_feedback`: UUID PK, game_id FK RESTRICT, author_id kullanıcı REF,
  type GENERAL/BUG_REPORT/EARLY_ACCESS ve status OPEN/IN_PROGRESS/RESOLVED CHECK,
  title/body, version ve UTC zamanlar. Yazar/tarih/id ve oyun/tür/durum/tarih/id indeksleri.
  Özel kayıt; kullanıcı/rol tablosu veya Review verisi kopyalanmaz. Durum olayları
  mevcut append-only game_admin_audits içinde içerik metni olmadan tutulur.
- Faz 6 dağıtımında V31–V40 ve V171 değiştirilmemişti. V172/V173 yalnız eklemelidir; eski kayıtlara içerik
  eklenmez. Dolu V171 -> V173 geçişi izole testte doğrulanır. (Bu eski zincirdeki "sonraki numara" tahsisi sonradan kaldırılmıştır; bkz. migrations.md.)

Game Service GAME-23 şeması (oyun alanları V31; ilişkili tablolar aktif V38, tarihsel V171): `games.metadata_language` (nullable) ve
`language_data_state` (UNKNOWN/EMPTY/INVALID/AVAILABLE), `game_language_supports`
(game_id+language_code PK, üç bağımsız UNKNOWN/SUPPORTED/UNSUPPORTED alanı),
`game_metadata_provenance` (game_id+field PK, kaynak, veri durumu, kayıt zamanı,
nullable doğrulama zamanı). İki tablo oyun FK'siyle CASCADE bağlıdır; satırların
eşzamanlı yönetimi mevcut games.version + oyun kilidiyle korunur. Eski
game_languages tablosu değiştirilmez. Eski verilere kaynak/doğrulama backfill'i
yapılmaz. LOCALIZATION mevcut manuel kilit allowlist'ine eklenir. Fiyat tablosu
oluşturulmadı; GAME-24 sağlayıcı izni/erişimi bekler.


Game Service GAME-04/05/15 LTZ puan projeksiyonu (aktif V172, 2026-11-05; V171–V180 tahsisi içinde): `game_rating_projection` (game_id PK ve FK `games` CASCADE, nullable `average_rating numeric(4,2)` 1–10, `rating_count bigint`, `last_seen_scan`, UTC `synced_at`, `version`; CHECK: ortalama ile sayı birlikte boş/0 veya birlikte dolu/≥1) ve tek satırlı `game_rating_sync_state` (sabit UUID PK, `scan_generation`, `lease_owner`/`lease_until` tek tarayıcı kiralaması, `last_attempt_at`, `last_completed_scan`, `last_completed_at`, `last_error_code`, `version`). Review'ın imleçli dışa aktarma ucundan beslenir; Review DB'sine erişilmez ve kişisel veri tutulmaz. Satır yoksa oyun puansızdır; `last_completed_at` boşken projeksiyon "hazır değil" sayılır (boş tablo "kimsenin puanı yok" demek değildir). Hatasız biten tarama görülmeyen satırları puansız yapar, yarıda kesilen taramada hiçbir satır sıfırlanmaz. Ek indeks eklenmedi (PK dışında); sorgu planı ölçülmedi. Hesap silme fonksiyonu bu tabloları etkilemez. Sözleşme: api.md → GAME → "Giden sözleşme: Review puan projeksiyonu".

**Tarihsel gelişim (eski numaralandırma — aktif zincir değildir):** GAME-08 V31, GAME-10 V32, GAME-16 V33, GAME-18 V34, GAME-21 V35, Faz 2 güncellik/retry V36, Faz 3 keşif V37, Faz 4 yönetim/geliştirici V38–V40, GAME-23 V171 ve Faz 6 V172–V173 eski 13 dosyalı zincirin numaralarıdır. "Tarihsel Vxx" bu eski zinciri; başlangıç "aktif Vxx" V31–V40 zincirini gösterir (özellikle tarihsel V40 geliştirici içeriği, aktif V40 özel feedback). Eski ek aralık 2026-10-21'de iptal edilmişti; 2026-10-24 açık talimatıyla **V171–V180 yeniden Game'e tahsis edildi**. Güncel aktif V171 hesap silmedir; tarihsel V171 dil/provenance ile karıştırılmamalıdır. V172–V180 güncel kaynakta boştur, V181–V190 tahsis edilmemiştir. Gerçek detay sağlayıcısı henüz entegre edilmedi.

- `games`: UUID `id`, `title`, `normalized_title`, UTC `created_at`/`updated_at`, optimistic `version`.
- `catalog_terms`: UUID `id`, `kind` (GENRE/CATEGORY/TAG/PLATFORM), `code`, nullable TR/EN adlar, `version`; UNIQUE `(kind, code)`.
- `game_terms`: oyun ve terim FK'leri, bileşik PK. Tek sözlük tablosunda kavramlar `kind` ile ayrılır; API dört ayrı dizi döner.
- `game_developers`, `game_publishers`: oyun FK + şirket adı bileşik PK; birden fazla geliştirici/yayıncı desteklenir.
- `game_media`: UUID, oyun FK, tip, HTTPS URL, kaynak, sıralama ve version.
- `game_system_requirements`: UUID, oyun FK, platform, minimum/önerilen seviye, opsiyonel teknik alanlar/ham metin, version; UNIQUE `(game_id, platform, level)`.
- Aktif V31/V32: `games.origin`, `metadata_completeness`, `status` V31'de; `game_external_refs` UUID, oyun FK, provider/external_id, last_synced_at, version ve UNIQUE `(provider, external_id)` V32'de. Köken yerelde saklamayla değişmez.
- Aktif V31/V33: `normalized_title` 1024 karakter ve önek araması B-tree pattern indeksi V31'de; `game_provider_sync_state` V33'te sağlayıcı başına tek cursor, tur modu, durum, watermark, sayım ve version. Sayfa ve checkpoint tek transaction; provider state satırı pessimistic lock ile korunur.
- Aktif V32/V34: Steam AppID başında sıfır olmayan pozitif uint32 metni olmak zorundadır; CHECK ve alias tekilliği V32'de korunur. V34 `game_identity_audits` operatör REF, kaynak/hedef oyun FK, referans FK, kanıt ve UTC zaman içerir; trigger UPDATE/DELETE işlemlerini reddeder.
- Aktif V31 (tarihsel V35): `games.game_type` varchar + CHECK, varsayılan UNKNOWN; aktif katalog için tür/başlık indeksi. MAIN_GAME varsayılan arama kapsamıdır; kesin türü olmayan kayıtlar oyun diye varsayılmaz.
- Tarihsel V36 (artık oyun alanları V31, sync alanları V33): `game_provider_sync_state.failure_count` ve `next_attempt_at` kalıcı retry/backoff durumudur. `games.description` (16000), `release_date`, `details_fetched_at`, `details_expires_at`, `details_next_attempt_at`, `details_failure_count`, `details_last_error_code` detay ve güncellik altyapısıdır. Zamanlar timestamptz/UTC, sayaçlar negatif olamaz. Güncellik, son başarılı kısmi detay yanıtına aittir; alan bazlı değildir.
- Aktif V31 (tarihsel V37): nullable `early_access`; `game_languages` (oyun FK + dil kodu bileşik PK) ve dil arama indeksi. `editor_rank` (1–100, deferred UNIQUE), `popularity_updated_at`, `editor_actor_id` REF ve `editor_evidence` en son editör seçimini tutar; değişiklik geçmişi/audit akışı değildir. Başlık/tarih için ACTIVE MAIN_GAME kısmi indeksleri ve kapak seçimi indeksi vardır.
- Aktif V35 (tarihsel V38): `game_field_overrides` (UNIQUE `(game_id, field)`; LOCALIZATION dahil alan allowlist CHECK) EXTERNAL oyunlarda manuel düzeltilmiş sağlayıcı alanlarını kilitler; senkronizasyon bu alanları yazmaz. `game_admin_audits` yönetim eylemlerinin (oyun, yetki, editör, moderasyon) append-only kaydıdır: aktör REF, rol, eylem allowlist CHECK, gerekçe (varsa en az 8 karakter), değişen alan adları (içerik metni değil); trigger UPDATE/DELETE'i reddeder, `game_id` FK `RESTRICT`'tir.
- Aktif V36 (tarihsel V39): `game_developer_grants` oyun bazlı geliştirici yetkisi. `developer_user_id`/`granted_by`/`revoked_by` başka servise ait REF'tir (FK yok). Aynı geliştirici/oyun için tek aktif kayıt kısmi UNIQUE indeksle (`revoked_at is null`) korunur; geri alma kaydı silmez, `revoked_*` alanlarını doldurur (CHECK ile ikisi birlikte dolu/boş).
- Aktif V37 (tarihsel V40): `game_developer_contents` (oyun başına tek açıklama), `game_developer_media` (IMAGE/VIDEO/DEMO, yalnız HTTPS bağlantı CHECK) ve `game_update_notes`. Katalog tabloları (`games.description`, `game_media`) değiştirilmez; sağlayıcı verisi ve geliştirici içeriği birbirini ezmez. Ortak alanlar: `author_id` REF, `status` (VISIBLE/HIDDEN/DELETED; açıklamada yalnız VISIBLE/HIDDEN), moderasyon alanları, version. Yazma yetkisi uygulama katmanında rol + oyun yetkisiyle denetlenir.
- Keşif sayfası/count/ilişkileri aynı REPEATABLE_READ görünümünde toplu SQL ile okunur; puan projeksiyonu veya review_db erişimi yoktur.
- Yalnız servis içi FK kullanılır; fiyat bilgisi sonraki fazdadır.

### 3.5 library_db — library-service (Hamza)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `library_entries` | id, user_id REF, game_id REF, in_collection, favorite, completed, completed_at, play_status, added_at, updated_at, version | **UQ (user_id, game_id)**; favori/bitirildi → in_collection=true (LIB-15) |
| `game_snapshots` | game_id PK, title, cover_url, status, refreshed_at | Katalog değişikliklerine dayanıklılık (LIB-17) |
| `library_summary_outbox` | user_id PK (REF), change_seq, attempts, next_attempt_at | LIB-10 (V43): kullanıcı başına tek "özet değişti" işareti; `LibrarySummaryChanged` mutlak sayıları gönderim anında okunur. Standart `outbox_events` yerine bu tablo seçildi çünkü olay yükü yazma anında değil gönderimde hesaplanır (sıra bozulsa da son olay güncel toplamı taşır). V43 var olan sahipleri bir kez işaretler |
| `idempotency_records`, `outbox_events`, `inbox_events` | §2.4 | Henüz kullanılmıyor |

İndeks: `ix_library_entries_user_favorite`, `ix_library_entries_user_completed`, `ix_library_summary_outbox_next`.

### 3.6 review_db — review-service (Hamza)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `reviews` | id, user_id REF, game_id REF, rating smallint, recommended boolean, body, status (VISIBLE, HIDDEN, DELETED), created_at, updated_at, version | Kullanıcı başına oyun başına **tek aktif inceleme**: partial UQ (user_id, game_id) WHERE status <> 'DELETED'; CHECK rating aralığı |
| `review_likes` | review_id FK, user_id REF, created_at | **PK (review_id, user_id)** |
| `review_reports` | id, review_id FK, reporter_id REF, reason, status, created_at | UQ (review_id, reporter_id) |
| `game_rating_summaries` | game_id PK, review_count, rating_sum, avg_rating, positive_count, negative_count, updated_at | Batch özet (REV-12) |
| `outbox_events`, `inbox_events` | §2.4 | |

### 3.7 social_db — social-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `friend_requests` | id, sender_id REF, receiver_id REF, status (PENDING, ACCEPTED, REJECTED, CANCELLED), created_at, responded_at, version | CHECK sender_id <> receiver_id; CHECK (status='PENDING') = (responded_at IS NULL); yönden bağımsız partial UQ (LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id)) WHERE status='PENDING' (`uq_friend_requests_pending_pair`) — **V121 ile uygulandı** |
| `friendships` | user_low_id REF, user_high_id REF, created_at | PK (user_low_id, user_high_id); CHECK low < high (tek satır/çift); sıralama uygulamada PostgreSQL uuid sırasıyla (işaretsiz, baytsal) yapılır — `java.util.UUID.compareTo` kullanılmaz — **V121 ile uygulandı** |
| `user_blocks` | blocker_id REF, blocked_id REF, created_at | PK (blocker_id, blocked_id); CHECK blocker_id <> blocked_id; engel yönlüdür (iki yön ayrı kayıt), kısıtlama iki yönde uygulanır; ix (blocked_id), ix (blocker_id, created_at desc, blocked_id desc) — **V124 ile uygulandı** |
| `friend_invite_codes` | id, user_id REF, code (10 karakter Crockford base32), created_at, expires_at, max_uses, used_count, revoked_at, version | UQ code; CHECK code biçimi, expires_at > created_at, 0 ≤ used_count ≤ max_uses; kullanıcı başına tek etkin kod: partial UQ (user_id) WHERE revoked_at IS NULL (`uq_friend_invite_codes_active_user`) — **V123 ile uygulandı** |
| ~~`social_privacy_settings`~~ | — | **Oluşturulmadı (SOC-12 kararı):** arkadaş listesi görünürlüğü user-service'te (`privacy_settings.friends_visibility`) yönetilir; Social bu tercihi saklamaz, `FriendsVisibilityPort` ile okur ve okuyamazsa fail-closed (PRIVATE) davranır. `who_can_send_requests` gereksinimlerde yoktur; ihtiyaç doğarsa ayrı karar ve migration gerekir |
| `outbox_events` | §2.4 — **V122 ile uygulandı** (olaylar: `FriendRequestSent`, `FriendRequestAccepted`, `FriendshipChanged`; bkz. `docs/api.md` → SOCIAL → Giden olay sözleşmeleri) | `inbox_events` Social bir olay tüketmediği için henüz yok |

### 3.8 messaging_db — messaging-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `conversations` | id, type (DIRECT, GROUP), title, direct_key, created_by REF, created_at, last_message_seq, last_activity_at, version | UQ direct_key (birebir sohbet tekilliği: PostgreSQL uuid sırasıyla `küçük:büyük` iki userId); CHECK (type='DIRECT') = (direct_key dolu); CHECK title yalnız GROUP'ta ve 1–100 karakter — **V131 ile uygulandı**; `last_message_seq` (sohbet içi mesaj sırası, satır kilidi altında artar, CHECK ≥ 0) ve `last_activity_at` (liste sırası) **V132 ile eklendi** |
| `conversation_members` | conversation_id FK (ON DELETE CASCADE), user_id REF, role (OWNER, ADMIN, MEMBER), joined_at, left_at, removed_by REF, visible_from_seq, last_read_seq | PK (conversation_id, user_id); ayrılan/çıkarılan üyenin satırı kalır (`left_at`, çıkarıldıysa `removed_by`), yeniden eklenince aynı satır `MEMBER` olarak döner; CHECK left_at ≥ joined_at, removed_by yalnız left_at doluyken; aktif tek sahip: partial UQ (conversation_id) WHERE role='OWNER' AND left_at IS NULL (`uq_conversation_members_active_owner`); ix (user_id, conversation_id) WHERE left_at IS NULL — **V131 ile uygulandı**. `visible_from_seq` (üyenin görebildiği ilk mesaj; katılmadan öncekiler görünmez, CHECK ≥ 1) ve `last_read_seq` (okuma işaretçisi, MSG-13; öneri tablosundaki `last_read_message_id` yerine sıra kullanıldı, CHECK ≥ 0) **V132 ile eklendi** |
| `messages` | id, conversation_id FK (ON DELETE CASCADE), seq, sender_id REF, client_message_id, type, body, created_at | **UQ (sender_id, client_message_id)** (idempotent gönderim); UQ (conversation_id, seq) (sohbet içi sıra + sayfalama indeksi); ix (sender_id, created_at) (oran sınırı); CHECK seq ≥ 1, type IN ('TEXT'), char_length(body) 1–4000 — **V132 ile uygulandı**. **V134 (MSG-17/22):** type IN ('TEXT', 'IMAGE', 'GIF'); body NULL olabilir (görsel/GIF açıklaması), CHECK TEXT'te body zorunlu ve doluysa 1–4000; GIF platformu kaydı mesajın üzerinde: gif_provider ('GIPHY'), gif_id, gif_url, gif_preview_url (`https://`), gif_width/gif_height 1–4096 — CHECK hepsi yalnız GIF'te dolu, diğer türlerde hepsi NULL (dosya saklanmaz; adres istemciden değil platformdan). Emoji (MSG-18) için şema değişmedi. **V135 (MSG-19/20/26):** `reply_to_message_id` (aynı tablo FK, ON DELETE SET NULL; partial ix WHERE dolu), `forward_count` (CHECK ≥ 0; öneri tablosundaki `forwarded_from_id` yerine: orijinal gönderene iz bırakmaz, silinen kaynağa referans kalmaz), `deleted_at`, `deleted_by` REF (herkesten sil; CHECK ikisi birlikte dolu/boş; CHECK silinmişse body NULL; GIF alanları yalnız silinmemiş GIF'te dolu; TEXT gövde kuralı silinmiş mesajda gevşer). Genel soft delete kuralı uygulanır ama içerik alanları gerçekten temizlenir; satır sıra ve okundu bilgisi için kalır. **V136 (MSG-21):** type IN ('TEXT', 'IMAGE', 'GIF', 'VOICE'); CHECK `ck_messages_voice_body`: VOICE'ta body NULL (sesli mesaj açıklama taşımaz); ses `message_attachments`'a bağlanır. edited_at (kapsam dışı) eklenmedi |
| `message_attachments` | id, conversation_id FK (ON DELETE CASCADE), uploader_id REF, message_id FK (ON DELETE CASCADE, NULL = henüz gönderilmedi), blob_id FK, forwarded, mime_type, size_bytes, width, height, frame_count, created_at | Sohbetteki görsel **bağlantısı**. Öneri tablosundaki `storage_key` yerine içerik `attachment_blobs`'ta **`bytea`** (ayrı medya servisi/dosya sistemi yok; SECURITY.md §13 kararı). UQ message_id (mesaj başına tek görsel); CHECK mime_type IN ('image/png', 'image/jpeg', 'image/gif'); CHECK size_bytes 1–1048576; CHECK width/height 1–4096; CHECK frame_count 1–500; partial ix (created_at) WHERE message_id IS NULL (süresi dolan yükleme temizliği) — **V134 ile uygulandı**. **V135 (MSG-20):** `content` sütunu `attachment_blobs`'a taşındı; `blob_id` FK (ON DELETE RESTRICT) + ix (blob_id); `forwarded` (iletmeyle açılan bağlantı; yükleme oranına sayılmaz): ix (uploader_id, created_at) artık partial WHERE forwarded = false. **V136 (MSG-21 sesli mesaj):** görselle aynı tablo ve akış (yükleme, bağlama, iletme, silme, temizlik); `width`, `height`, `frame_count` NULL olabilir; yeni `duration_ms` (paketlerden hesaplanan süre) ve `waveform` (bytea, istemcinin 64 değerlik dalga formu, isteğe bağlı); CHECK mime_type'a 'audio/webm' (sunucu her sesi WebM'e yeniden paketler); ölçü/frame CHECK'leri yerine `ck_message_attachments_kind`: görselde ölçüler mevcut aralıklarda ve `duration_ms`/`waveform` NULL, seste ölçüler NULL, `duration_ms` 500–121000, `waveform` NULL ya da 64 bayt |
| `attachment_blobs` | id, size_bytes, content (bytea), created_at | **V135 ile uygulandı** (MSG-20). Görselin doğrulanmış içeriği; birden çok bağlantı (iletilen kopyalar) aynı içeriği paylaşır, iletme baytları kopyalamaz. CHECK size_bytes 1–1048576 ve octet_length(content) = size_bytes. Bağlı son bağlantı kalkınca silinir (herkesten silmede aynı transaction'da; bekleyen yükleme/sohbet silinmesinde temizlik işi, `pending-ttl` kadar eski sahipsiz içerik). V134 içeriği `id = message_attachments.id` ile taşındı |
| `message_reactions` | message_id FK (ON DELETE CASCADE), user_id REF, emoji, reacted_at | **V135 ile uygulandı** (MSG-23). Öneri tablosundaki PK (message_id, user_id, emoji) yerine **PK (message_id, user_id)**: kişi başına mesaj başına tek tepki (upsert). CHECK char_length(emoji) 1–32; ix (user_id) (hesap silme). Sayfa özeti PK ile tek sorgu; herkesten silmede satırlar silinir |
| `message_read_ranges` | id, conversation_id FK (ON DELETE CASCADE), user_id REF, from_seq, to_seq, read_at | Öneri tablosundaki mesaj başına `message_reads` yerine **okuma aralığı** kullanıldı (MSG-11/12): üyenin işaretçisi her gerçek ilerlediğinde bir kapalı aralık `[eski last_read_seq + 1, yeni last_read_seq]` ve okuma saati yazılır; satır sayısı mesaj sayısıyla değil ilerleme sayısıyla büyür (gönderim de bir ilerlemedir). CHECK from_seq ≥ 1, from_seq ≤ to_seq; ix (conversation_id, user_id, to_seq) (mesajı kapsayan aralığı bulma). `join`/`rejoin` aralık yazmaz; ayrılan/çıkarılan üyenin satırları silinmez (listede kullanılmaz). Migration öncesi okumalar için satır yoktur, `readAt` `null` döner (geçmişe dönük doldurma yok) — **V133 ile uygulandı** |
| `message_hidden_for_users` | user_id REF, message_id FK (ON DELETE CASCADE), hidden_at | **V135 ile uygulandı** (MSG-25 benden sil). PK (user_id, message_id) (geçmiş, son mesaj ve okunmamış sorgularındaki `not exists`); ix (message_id) (olay alıcıları, cascade). Satır yalnız kullanıcının eylemiyle oluşur; idempotent `on conflict do nothing` |
| `rate_limit_windows` | user_id REF, bucket, window_start, hits | **V137 ile uygulandı** (LTZ-UMT-MSG-07). Kullanıcı başına dakikalık oran sayacı (GIF arama `gif-search`, tepki `reaction`); PK (user_id, bucket, window_start), CHECK hits ≥ 1, ix (bucket, window_start) temizlik için. Tek atomik `insert … on conflict do update … where hits < sınır returning`; tüm örnekler ortak sınır. Eski pencereler dakikada bir silinir; hesap silmede kullanıcının satırları silinir |
| `stream_relay_events` | id (bigserial), created_at, payload (text) | **V137 ile uygulandı** (LTZ-UMT-MSG-07, ADR 0001). Canlı akış olaylarının örnekler arası aktarımı: alıcı başına JSON yükleri tek satırda, kimlik `pg_notify('ltz_messaging_stream', id)` ile duyurulur. ix (created_at); 5 dakikadan eski kayıtlar dakikada bir silinir. Akış kapatma bildirimi satır yazmaz |
| `outbox_events` | §2.4 — **V132 ile uygulandı** (olay: `MessageSent`; bkz. `docs/api.md` → MESSAGING → Giden olay sözleşmeleri). **V138 (LTZ-UMT-MSG-08):** ix (occurred_at) — saklama temizliği. Relay `FOR UPDATE SKIP LOCKED` ile alır, `attempts`/`next_attempt_at`/`sent_at` kullanılır (`SENT`, 10. denemede `FAILED`); teslim hedefi notification-service (adaptör `notification`, varsayılan). 7 günden eski olaylar durumdan bağımsız silinir | `inbox_events` Messaging bir olay tüketmediği için yok (Social olayları yerine engel `blocks/check` ile senkron sorulur) |

### 3.9 lfp_db — lfp-service (Umut)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `lfp_listings` | id, owner_id REF, game_id REF, game_title_snapshot, platform, skill_level (nullable), players_needed, play_time_start, play_time_end, mic_required, description, status (OPEN, CLOSED, EXPIRED), expires_at, created_at, updated_at, closed_at, version | **V141 ile uygulandı** (LTZ-UMT-LFP-01). CHECK platform IN ('PC', 'PLAYSTATION', 'XBOX', 'NINTENDO_SWITCH', 'MOBILE', 'OTHER'); CHECK status IN ('OPEN', 'CLOSED', 'EXPIRED') — öneri tablosundaki `FULL` yok (katılım/kontenjan takibi kapsam dışı, LFP-14 aktif/kapalı/süresi dolmuş der); CHECK players_needed 1–50; CHECK game_title_snapshot 1–500, skill_level NULL ya da 1–50, description 1–1000 (btrim sonrası); CHECK play_time_end yalnız play_time_start ile ve ondan sonra; CHECK expires_at created_at + 1 saat ile + 7 gün arası; CHECK closed_at yalnız CLOSED'da dolu. Partial ix (created_at desc, id desc) WHERE OPEN (liste), partial ix (game_id, platform) WHERE OPEN (arama), partial ix (expires_at) WHERE OPEN (süre dolumu), ix (owner_id, created_at desc) (sahibin ilanları, sınırlar, hesap silme) |
| `lfp_listing_roles` | listing_id FK (ON DELETE CASCADE), position, role | **V141 ile uygulandı**. Öneri tablosundaki `roles jsonb` yerine: sıralı (`position` 0–4, PK (listing_id, position)) ve rol süzgeci için ix (lower(role)). CHECK role 1–30 (btrim sonrası). Aynı ilanda büyük/küçük harf farkıyla tekrar uygulamada engellenir (liste güncellenirken satırlar yerinde değiştiğinden ertelenemeyen tekil indeks konmadı) |
| `lfp_reports` | id, listing_id FK, reporter_id REF, reason, status, created_at | UQ (listing_id, reporter_id) — **henüz yok** (LFP-01..18 kapsamında ilan raporlama görevi yok) |
| `outbox_events`, `inbox_events` | §2.4 | |

> İlan sahibiyle iletişim messaging-service üzerinden yapılır; lfp_db mesaj saklamaz.

### 3.10 community_db — community-service (Nisa)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `forums` | id, game_id REF nullable, slug, title, description, status (VISIBLE, HIDDEN), created_by REF, created_at, updated_at, version | **V96 ile uygulandı** (COM-19). UQ `slug`, CHECK slug `^[a-z0-9]+(-[a-z0-9]+)*$` (3–80), başlık 1–120, status ∈ VISIBLE, HIDDEN; `slug` ve `game_id` sonradan değişmez (entity `updatable=false`). Oluşturma/gizleme moderatör/admin rolü ister. Gizli forumun konuları tüm listelerden ve etkileşimden çıkar. İndeksler: `ix_forums_visible_created_at`, `ix_forums_visible_game_id` (kısmi, `status='VISIBLE'`) |
| `posts` | id, author_id REF, forum_id FK nullable, game_id REF nullable, body, status (VISIBLE, HIDDEN, DELETED), repost_of_id FK nullable, like_count, comment_count, created_at, updated_at, version | Repost orijinale bağlı (COM-20); **V91 ile uygulanan kolonlar:** id, author_id, game_id (REF game-service, FK yok; COM-14'te API'ye açıldı), body, status, created_at, updated_at, deleted_at, version (CHECK: status, body uzunluğu 1–5000, `deleted_at` yalnız `DELETED` durumunda dolu). **V96 (Faz 3):** `forum_id` (uuid, FK → forums `ON DELETE RESTRICT`; forum konusu, oluşturulduktan sonra değişmez), `ix_posts_visible_forum_created_at`. **V97 (Faz 3):** `repost_of_id` (uuid, FK → posts `ON DELETE RESTRICT`; her zaman ORİJİNAL repost olmayan gönderiyi gösterir, zincir yok), `body` artık NULL olabilir (repost'ta isteğe bağlı not) ve `ck_posts_body_length` yeniden tanımlandı: repost olmayan gönderide 1–5000 zorunlu, repost'ta null ya da 1–5000; `ck_posts_repost_not_self`, `ck_posts_repost_plain` (repost'ta `forum_id` ve `game_id` null); UNIQUE kısmi indeks `ux_posts_one_repost_per_user (author_id, repost_of_id)` (`repost_of_id` dolu ve `status <> 'DELETED'`), `ix_posts_repost_of_id`. **V93 (Faz 2):** `category` (varchar(32), CHECK ∈ GENERAL, GUIDE, QUESTION, SCREENSHOT, varsayılan GENERAL), `like_count`/`comment_count` (integer, ≥ 0, varsayılan 0; beğeni/yorum uçlarıyla atomik `update ... set x = x ± 1` ile güncellenir, entity'de `updatable=false` olduğundan gönderi düzenlemesi sayacı ezmez); `popularity_score` (integer, `generated always as (like_count + comment_count) stored`; popülerlik sıralaması); indeksler: `ix_posts_visible_popularity`, `ix_posts_visible_created_at`, `ix_posts_visible_category_created_at`, `ix_posts_visible_game_id_created_at` (kısmi, `status='VISIBLE'`), `ix_posts_body_trgm` (gin, `lower(body) gin_trgm_ops`, `pg_trgm` eklentisi gerekir — süper kullanıcı/DB sahibi izniyle açılır). **V189 (2026-12-18):** `repost_count` (integer, ≥ 0, varsayılan 0; orijinalin görünür repost sayısı, "En fazla yeniden paylaşılan" sıralaması). `posts_maintain_repost_count()` tetikleyicisi repost ekleme, durum değişimi (gizle/geri aç/sil) ve fiziksel silmede (hesap silme) aynı transaction'da günceller; entity'de salt okunurdur. İndeksler `ix_posts_visible_like_count`, `ix_posts_visible_repost_count` (`(sayaç desc, created_at desc, id desc)`, kısmi `status='VISIBLE'`) |
| `post_images` | id, post_id FK, content bytea, mime_type, size_bytes, width, height, sort_order, created_at | **V92 ile uygulandı** (depolama kararı: community_db/bytea; `storage_key` yok, `id` kullanılır). UQ (post_id, sort_order); CHECK sort_order 0–3 (en çok 4 görsel), mime ∈ image/jpeg, image/png, size ≤ 2 MiB; FK `ON DELETE RESTRICT` |
| `post_likes` | post_id FK, user_id REF, created_at | **V94 ile uygulandı** (COM-06). PK (post_id, user_id) mükerrer beğeniyi engeller; FK `ON DELETE RESTRICT`; `ix_post_likes_user_id`. Ekleme `insert ... on conflict do nothing` ile idempotent; `posts.like_count` aynı transaction'da güncellenir |
| `comments` | id, post_id FK, author_id REF, parent_comment_id FK nullable, body, status (VISIBLE, HIDDEN, DELETED), created_at, updated_at, deleted_at, version | **V95 ile uygulandı** (COM-07/08/09). CHECK: status, body 1–2000, `deleted_at` yalnız `DELETED`, `parent_comment_id <> id`; FK'ler `ON DELETE RESTRICT`. Sınırsız iç içe yanıt: yanıtlar üst yorum başına keyset okunur (özyinelemeli sorgu yok). Soft delete; yanıtı olan silinmiş yorum satır olarak kalır. İndeksler: `ix_comments_post_top_level`, `ix_comments_parent` (kısmi), `ix_comments_author_id`. `posts.comment_count` = VISIBLE yorum sayısı |
| `community_reports` | id, target_type (POST, COMMENT), target_id, target_author_id REF, reporter_id REF, reason, detail, status (OPEN, RESOLVED, DISMISSED), created_at, updated_at, version | **V99 ile uygulandı** (COM-16). UQ (target_type, target_id, reporter_id); `target_id` polimorfik mantıksal referanstır (FK yok); CHECK: target_type, reason ∈ SPAM, HARASSMENT, HATE_SPEECH, SEXUAL_CONTENT, VIOLENCE, ILLEGAL_CONTENT, MISINFORMATION, OTHER, status, `reporter_id <> target_author_id`; indeksler: `ix_community_reports_reporter_created` (saatlik sınır), `ix_community_reports_target`, `ix_community_reports_open` (kısmi, `status='OPEN'`). Durum yalnız admin-service kararıyla (`ModerationActionTaken`) OPEN'dan çıkar |
| `user_blocks` | blocker_id REF, blocked_id REF, created_at | **V100 ile uygulandı** (COM-21). PK (blocker_id, blocked_id); CHECK blocker ≠ blocked; `ix_user_blocks_blocked_id`. Veri sahibi social-service'tir; bu tablo `UserBlocked` / `UserUnblocked` olaylarının yerel okuma yansımasıdır (iki yönlü gizleme ve etkileşim engeli) |
| `user_block_markers` | blocker_id REF, blocked_id REF, last_event_at | **V182 ile uygulandı** (COM-21). PK (blocker_id, blocked_id); CHECK blocker ≠ blocked; `ix_user_block_markers_blocked_id`. Çift için uygulanmış en yeni engelleme olayının `occurredAt` değeri (tombstone: engel kalkınca da kalır); geç gelen eski `UserBlocked` / `UserUnblocked` yeni durumu ezmesin diye kullanılır. Yalnız yerel projeksiyondur, hesap silmede silinir |
| `outbox_events`, `inbox_events` | §2.4 | **V98 ile uygulandı** (§2.4 şeması + `ck_outbox_events_status/attempts`). Outbox: `ContentReported` (→ admin), `CommentCreated`, `PostLiked`, `PostReposted` (→ notification); olay iş verisiyle aynı transaction'da yazılır, relay kapalıyken `PENDING` bekler; `SENT` kayıtlar 14 gün sonra temizlenir. Inbox: `ModerationActionTaken`, `UserBlocked`, `UserUnblocked` için `event_id` tekilleştirmesi |

### 3.11 content_db — content-service (Nisa)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `content_categories` | id, code, kind (PLATFORM, TOPIC), name_tr, name_en, sort_order | **V103 ile uygulandı** (CONT-03). **Sabit liste:** migration 14 kayıt tohumlar (platform: PC, PLAYSTATION, XBOX, NINTENDO_SWITCH, MOBILE, VR; konu: INDUSTRY, RELEASE, UPDATE, ESPORTS, GUIDE, HARDWARE, COMMUNITY, EVENT); sabit UUID'ler kullanılır, yönetim ucu yoktur (yeni kategori yeni migration ister). UQ code; CHECK kind, code `^[A-Z][A-Z0-9_]{1,31}$` **V108:** `CAMPAIGN` (TOPIC) eklendi; liste 15 kayıttır. `CAMPAIGN` yalnız kampanya ucuyla atanır. **V200 (2026-12-19):** kind CHECK'i `PLATFORM, TOPIC, GENRE` oldu; 17 oyun türü kategorisi sabit UUID'lerle eklendi (ACTION, ADVENTURE, RPG, STRATEGY, SIMULATION, SHOOTER, SPORTS, RACING, FIGHTING, SURVIVAL, HORROR, PUZZLE, PLATFORMER, MMO, MOBA, BATTLE_ROYALE, INDIE); liste 32 kayıttır. |
| `content_category_assignments` | content_id FK (ON DELETE CASCADE), category_id FK (ON DELETE RESTRICT) | **V103 ile uygulandı.** İçerik başına birden çok kategori (en çok 5, uygulama kuralı; önceki taslaktaki tekil `contents.category_id` yerine çoka-çok bağlantı seçildi: bir haber hem platform hem konu taşır). PK (content_id, category_id); IX (category_id, content_id) kategori filtresi için. İçerik silinince bağlantılar kalıcı silinir |
| `contents` | id, author_id REF, type (NEWS, ANNOUNCEMENT, USER_CONTENT), status (DRAFT, PUBLISHED, REMOVED, ARCHIVED), default_locale, content_hash, created_at, updated_at, deleted_at, version | **V101 ile uygulandı** (CONT-05/06/07/08/18). CHECK: type, status, default_locale (`tr`/`en`), `char_length(content_hash)=64`. ANNOUNCEMENT yalnız admin (uygulama kuralı). **Silme (LTZ-NIS-CONT-01 kararı):** `deleted_at` silme işareti konur (ayrı DELETED durumu yok; durum makinesi değişmedi), **aynı transaction'da** `content_translations` ve `content_images` satırları kalıcı olarak silinir ve `content_hash` nötr değerle (64 sıfır) değiştirilir; silinen metin için saklama süresi 0 gün. Silinmiş satırlar saatlik oluşturma kotasına sayılmaya devam eder (silme kotayı sıfırlamaz). **Hesap silmede** kullanıcının tüm `contents` satırları (taslak, yayımlanmış, önceden silinmiş) kalıcı silinir (cascade ile çeviri/görseller de): ayrı görev. `content_hash` (SHA-256, büyük/küçük harf ve boşluk farkı yok sayılır): kısmi UQ `(author_id, type, content_hash) WHERE deleted_at IS NULL` mükerrer içeriği yarışta bile engeller; silinen içerik aynı metni engellemez. IX `(author_id, created_at desc)` (saatlik oluşturma sınırı, silinenler dahil). **V104 ile eklenen kolonlar (CONT-02):** `game_id` uuid null (REF, game-service oyun kataloğu; FK yok, oyun yazarken game-service'te doğrulanır), `published_at` timestamptz null (yayın anı), `featured` boolean not null default false, `featured_at`, `featured_by` (öne çıkaran ADMIN, REF). CHECK `ck_contents_published_at`: `(status = 'DRAFT') = (published_at IS NULL)`; CHECK `ck_contents_featured`: öne çıkarma yalnız `PUBLISHED` durumunda ve `featured_at`/`featured_by` doluyken. Kısmi indeksler (yalnız `status='PUBLISHED' AND deleted_at IS NULL` satırlarında): IX `(published_at desc, id desc)` akış ve keyset sayfalama için, IX featured için, IX `(game_id, published_at desc)` oyun filtresi için. Silmede `featured` temizlenir. **V106 ile eklenen kolonlar (CONT-10):** `removed_at`, `removed_by` (REF, moderatör/yönetici), `removed_reason` varchar(500) null; CHECK `ck_contents_removal`: `REMOVED` durumu ile üç kolon birlikte dolu/boştur, gerekçe btrim sonrası 1-500 karakter. Bu kolonlar yalnız **geçerli** kaldırmayı gösterir; geri alınınca temizlenir, geçmiş `content_moderation_actions` tablosundadır. **Henüz eklenmeyen:** slug (UQ) **V108:** `event_id` REF event-service (nullable; CHECK yalnız `ANNOUNCEMENT`), `campaign_starts_at`, `campaign_ends_at` (bitiş doluysa kampanya içeriği; başlangıç doluysa bitiş zorunlu ve sonra; durum saklanmaz). Kısmi indeksler: `event_id`, `campaign_ends_at`; yönetim listesi `(type, created_at, id)`. Mükerrer tekil indeksi nil UUID yazarı dışlar (anonimleştirilmiş duyuru; saklama ayarı kapalıyken böyle satır oluşmaz). **V200 (2026-12-19):** `upvote_count`, `downvote_count`, `comment_count` integer NOT NULL DEFAULT 0 (CHECK ≥ 0); oy/yorumla aynı transaction'da satır kilidiyle güncellenir (akış kartı sayım sorgusu yapmaz). Düzenleme `published_at`'i değiştirmez. |
| `content_translations` | content_id FK (ON DELETE CASCADE), locale, title, summary, body | **V101 ile uygulandı.** PK (content_id, locale). CHECK: locale, title 1–150, summary null ya da 1–500, body null ya da 1–20000 (btrim sonrası). Taslakta özet/gövde null olabilir. Her içerikte `contents.default_locale` dilindeki çeviri bulunur (silinemez); CONT-15 ile diğer dil (`tr`/`en`) uygulama uçlarıyla eklenir ve silinir (ek migration gerekmedi). Akış istenen dildeki çeviriyi, yoksa ilk dili gösterir; arama içeriğin tüm dillerinde yapılır. **V105 ile `pg_trgm` eklentisi ve GIN indeksleri:** `ix_content_translations_title_trgm`, `_summary_trgm`, `_body_trgm` (ifadeler `lower(title)`, `lower(summary)`, `lower(body)`, `gin_trgm_ops`); arama sorgusunun `lower(sütun) like lower(:q) escape '!'` ifadeleriyle birebir aynıdır (§4 metin arama kuralı) |
| `content_images` | id, content_id FK (ON DELETE CASCADE), content bytea, mime_type, size_bytes, width, height, sort_order, created_at | **V102 ile uygulandı** (depolama kararı: content_db/bytea, community-service ile aynı; `storage_key`/`alt_tr`/`alt_en` yok — alt metin CONT-15 fazına bırakıldı). CHECK: mime_type `image/jpeg`/`image/png`, size 1–2 MiB, boyutlar > 0, sort_order 0–5; UQ (content_id, sort_order). İçerik silinince baytlar uygulamada fiziksel silinir **V108:** `alt_tr`, `alt_en` varchar(300) nullable (doluysa btrim sonrası 1–300). |
| `content_sources` | id, content_id FK (ON DELETE CASCADE), title, url, source_date, sort_order | **V103 ile uygulandı** (CONT-16).  ve en çok 500, sort_order 0–2; **V201 (2026-12-20):** `url` NULL olabilir (bağlantı isteğe bağlı; doluysa aynı CHECK uygulanır); UQ (content_id, sort_order) → içerik başına en çok 3 kaynak. URL yalnız saklanır/gösterilir, sunucu o adrese istek atmaz (SSRF yüzeyi yok) |
| `audit_logs` | id, actor_id REF, actor_role (yalnız ADMIN), action, target_type (CONTENT), target_id (FK yok), reason null, metadata jsonb (içerik türü), request_id null, created_at | **V109 ile uygulandı** (NFR-SEC-06, FR-ADM-07, §2.4). Yöneticinin resmî duyuru ve kampanya işlemleri ile öne çıkarma. Tetikleyiciyle append-only: DELETE, TRUNCATE ve UPDATE reddedilir; tek istisna hesap silmede `actor_id`'nin nil UUID yapılmasıdır. İçerik kalıcı silinse de kayıt kalır. `reason` ve `request_id` bugün doldurulmaz |
| `content_moderation_actions` | id, content_id FK (ON DELETE CASCADE), action (REMOVE, RESTORE), actor_id REF, actor_role (MODERATOR, ADMIN; V107), source (yalnız ADMIN_SERVICE), reason varchar(500), report_id REF null, event_id null, created_at | **V106 ile uygulandı, V107 ile `actor_role` eklendi ve karar yolu yalnız `ADMIN_SERVICE` olarak kısıtlandı** (doğrudan moderatör ucu yoktur; `source` CHECK'i NOT VALID eklendi). `actor_role`: admin-service'in doğruladığı karar rolü (yeni kayıtlarda dolu). Değişmez moderasyon kaydı (yalnız eklenir). CHECK: action, source, reason btrim 1-500. IX `(content_id, created_at desc)`. İçerik kalıcı silinirse (hesap silme) geçmişi de cascade ile silinir; kalıcı denetim kaydı admin-service `audit_logs` içindedir **Hesap silme (CONT-19, migration yok):** silinen hesabın içeriğine ait kayıt cascade ile silinir; hesap başkasının içeriğinde aktörse yalnız `actor_id` ve `contents.featured_by`/`removed_by` nil UUID yapılır (karar, rol, gerekçe ve zaman korunur) |
| `inbox_events` | §2.4 (event_id PK, event_type, producer, processed_at) | **V106 ile uygulandı.** admin-service `ModerationActionTaken` olaylarının tekilleştirilmesi; kayıt, olayın etkisiyle aynı transaction'da yazılır |
| `content_votes` | content_id FK (ON DELETE CASCADE), user_id REF, direction (UP, DOWN), created_at, updated_at | **V200 ile uygulandı** (2026-12-19). PK (content_id, user_id) — kişi başına içerik başına tek oy; CHECK direction. IX user_id (hesap silme). Yalnız yayımlanmış içerik oylanır (uygulama kuralı) |
| `content_upvote_notices` | content_id FK (ON DELETE CASCADE), user_id REF, notified_at | **V200.** PK (content_id, user_id): kişinin o habere ilk yukarı oyunun bildirimi bir kez üretilir (geri alıp yeniden vermek ikinci bildirim üretmez). IX user_id |
| `content_comments` | id, content_id FK (ON DELETE CASCADE), parent_id FK (self, ON DELETE CASCADE) null, author_id REF, body varchar(2000) null, status (VISIBLE, DELETED, REMOVED), created_at, updated_at, version | **V200.** Tek seviye yanıt (parent yalnız kök yorum; uygulama kuralı). CHECK: `VISIBLE` iken body btrim 1–2000, `DELETED` iken body null (yazar sildi, metin temizlenir), `REMOVED` moderatör/yönetici kaldırdı. IX (content_id, created_at, id) keyset, IX author_id, kısmi IX parent_id. Hesap silmede yorum metni temizlenir, `author_id` nil UUID olur (yanıtlar korunur) |
| `outbox_events` | §2.4 | **V200 ile uygulandı** (2026-12-19; §2.4 şeması + `ck_outbox_events_status/attempts`, IX (status, next_attempt_at)). Olaylar: `NewsUpvoted`, `NewsCommented` (→ notification-service) ve `ContentReported` (→ admin-service, 2026-12-20); bkz. `docs/api.md` → CONTENT → Giden olay sözleşmeleri. Olay iş verisiyle aynı transaction'da yazılır; relay `FOR UPDATE SKIP LOCKED` ile kiralar, 10. denemede `FAILED`; `SENT` kayıtlar 14 gün sonra silinir. ContentPublished/ContentRemoved olayları yoktur |

| `content_reports` | id, target_type (NEWS, NEWS_COMMENT), target_id (FK yok: haber ya da yorum), content_id FK (ON DELETE CASCADE), reporter_id REF, target_author_id REF, reason (8 değer, CHECK), detail varchar(500) null, status (OPEN, RESOLVED, DISMISSED), created_at, updated_at, version | **V200 eki (2026-12-20).** UQ (reporter_id, target_type, target_id): kişi hedefi bir kez raporlar. IX (reporter_id, created_at) saatlik sınır; IX (target_type, target_id) karar sonrası güncelleme. Durum yalnız admin kararıyla değişir. Hesap silmede raporlayanın satırları silinir, `target_author_id` nil olur |
| `content_comment_moderation_actions` | id, comment_id FK (ON DELETE CASCADE), content_id FK (ON DELETE CASCADE), action (REMOVE, RESTORE), actor_id REF, actor_role (MODERATOR, ADMIN), reason varchar(500), event_id null, created_at | **V200 eki (2026-12-20).** Haber yorumu için admin-service kararının değişmez kaydı. IX (comment_id, created_at desc), IX actor_id (hesap silmede nil) |

### 3.12 event_db — event-service (Nisa)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `events` | id, organizer_id REF, type (TOURNAMENT, GAME_NIGHT, COMMUNITY, POLL, OTHER; POLL V112 ile eklendi), game_id REF nullable, title, description, starts_at, ends_at, capacity, participant_count, status (PLANNED, ACTIVE, COMPLETED, CANCELLED), cancelled_reason, version | CHECK participant_count ≤ capacity; CHECK ends_at > starts_at; V113: kısmi indeks `ix_events_open_starts_at (starts_at, id) WHERE status IN ('PLANNED','ACTIVE')` (EVT-04 liste); V114: `game_id uuid` (REF, FK yok; EVT-17) + kısmi indeks `ix_events_game_id` (EVT-05 oyun araması); oyun adı kopyalanmaz; V115: `event_platforms` (EVT-06, aşağıdaki satır) |
| `event_platforms` | event_id FK (ON DELETE CASCADE), platform (PC, PLAYSTATION, XBOX, NINTENDO_SWITCH, MOBILE, VR) | **V115 (EVT-06).** Etkinliğin KENDİ platformları (bağlı oyundan türetilmez); PK (event_id, platform); CHECK platform sözlüğü (**KD-6a onaylandı, 2026-11-11:** Content Service PLATFORM listesiyle aynı altı değer; değişiklik yeni migration ister); satırı olmayan etkinlik = platformu belirtilmemiş (eski etkinliklere platform atanmaz); ix_event_platforms_platform (platform, event_id) |
| `event_participations` | id, event_id FK, user_id REF, status (ACTIVE, CANCELLED_BY_USER, CANCELLED_BY_EVENT, ATTENDED), joined_at, cancelled_at | Partial UQ (event_id, user_id) WHERE status='ACTIVE' |
| `participation_penalties` | id, user_id REF, source_participation_id FK, status (ACTIVE, CONSUMED), created_at, consumed_at, consumed_event_id FK | Bir sonraki etkinliğe katılım engeli (EVT-10/11) |
| `event_polls`, `event_poll_options`, `event_poll_votes` | poll: id, event_id FK **UQ**, question (≤200), created_at, updated_at, version; option: id, poll_id FK, position (0–9), label (≤100); vote: poll_id, user_id REF, option_id, created_at, updated_at | **V119 (EVT-20).** PK vote (poll_id, user_id); FK (option_id, poll_id) → option; kapanış alanı yok, oylama etkinlik süresidir |
| `event_reminders` | id, event_id FK, remind_at, status | Zamanlayıcı (EVT-21) |
| `tournament_brackets` | id, event_id FK, format, data jsonb | EVT-18 (kapsam netleşince) |
| `outbox_events`, `inbox_events`, `idempotency_records` | §2.4 | |

### 3.13 hardware_db — hardware-service (Alper)

**2026-11-08 GPU eklemesi:** Kullanıcının açık V191 tahsisiyle
`V191__allow_gpu_catalog_sources.sql` kaynak kategorisi CHECK'ine GPU ekler.
Yeni tablo/kolon yoktur; V1–V10 korunur. [GPU aktarımı](../docs-hardware/reports/pc-part-gpu-import.md).

**2026-11-07 PC Part Dataset:** Aktif zincir V1–V10'dur. V9 kaynak/medya ve
`(category,normalized_model,catalog_variant)` tekilliğini ekler; V10 kaynak sağlayıcı
CHECK'ini `PC_PART_DATASET` ile genişletir, nullable `source_revision varchar(40)`
ve `hardware_dataset_import_runs(id,source_revision,files jsonb,summary jsonb,
status,started_at,finished_at,version)` ekler. Status SUCCEEDED/PARTIAL, zamanlar
UTC timestamptz; files/summary yalnız hash/sayım/teknik hata kodlarıdır.
Fiyat/ham kaynak JSON'u kaydedilmez. Manuel ürünler ve tüm profil/yorum UUID/FK'leri
korunur. Ayrıntı ve model: [PC Part Dataset kararı](../docs-hardware/decisions/pc-part-dataset-import.md).
Alttaki V9–V10 boşluk ifadeleri önceki tarihlerin envanteridir.

**Auth entegrasyonu — 2026-10-24:** V1–V7 checksum'ları korunarak
`V8__add_hardware_account_erasure.sql` eklenir; toplam 17 tablo. V9–V10 boştur.
Yeni `hardware_account_erasure_fences(account_hash varchar(64) PK, expires_at timestamptz)`
yalnız SHA-256 hesap özeti ve expiry tutar; UUID/credential içermez. Teknik fence tablosu
entity değildir; hesap bazlı transaction advisory lock + atomik upsert ile yönetilir.
17 dakika etkin, dakikalık süpürmede fiziksel silinir (normal scheduler çalışırken en çok
yaklaşık bir ek dakika; scheduler kapalıysa bir sonraki çalışmada). Anonim veri sayılmaz.
Kerem/Auth sahibiyle mutabık kullanıcı onayı kaydı:
[HW-AUTH-02](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-02.md).
V8 audit DELETE istisnasını yalnız transaction-local hesap bağlamında ilgili actor/hedef
satırlarına sınırlar; UPDATE/TRUNCATE ve ilgisiz satırların silinmesi reddedilir.
`erase_hardware_account(uuid)` yalnız Hardware verisini temizler; başka DB'ye erişmez.
Fonksiyon bounded paket işler: 20 profil/20 yorum; audit/outbox/rapor türü başına
1000 satır. Paket tamamlanır ama hesap bitmezse commit + 503; son paket commit'i 204.
Actor/reporter/outbox aggregate ve JSON owner için V8 lookup indeksleri bulunur.
Katalog/marka/kampanya ve ilgisiz kullanıcı kayıtları korunur. Kişisel outbox/rapor/audit,
profil aggregate'i ve hesap rate bucket'ları kaldırılır. Cihaz bucket anahtarı artık
`sync-device:{ownerId}:{deviceId}` biçimindedir; erasure eski bağlı cihaz bucket'ını da temizler.
Bu ileri migration bir DB reseti gerektirmez; canlı ortama ajan tarafından uygulanmadı.
Devamındaki 2026-10-21 envanteri tarihsel başlangıç temizliği kaydıdır.

**Güncel geliştirme şeması — 2026-10-21:** Kullanıcının “7 ilişkili grup” onayıyla
eski V1–V10 zinciri yeniden düzenlendi. Boş DB'ye uygulanan aktif dosyalar:

| Migration | Oluşturduğu tablolar |
|---|---|
| V1__create_hardware_profiles_and_privacy.sql | hardware_profiles, hardware_profile_field_visibility, hardware_profile_category_visibility |
| V2__create_hardware_catalog.sql | hardware_brands, hardware_products, hardware_product_brands, hardware_catalog_audit |
| V3__create_hardware_profile_components.sql | hardware_profile_components |
| V4__create_hardware_campaigns.sql | hardware_campaigns |
| V5__create_hardware_reviews.sql | hardware_reviews, hardware_review_audit, hardware_write_limits |
| V6__create_hardware_review_reports_and_outbox.sql | outbox_events, hardware_review_reports |
| V7__create_hardware_desktop_sync.sql | hardware_sync_consents, hardware_sync_receipts |

16 tablo son sütun/default/constraint'leriyle doğrudan CREATE TABLE içinde kurulur;
ALTER TABLE/INDEX veya rename/drop adımı yoktur. 93 named constraint, 51 toplam indeks,
2 immutable audit trigger/fonksiyonu eski zincirle izole PostgreSQL 17.11'de eşdeğerdir.
Bu başlangıç tesliminde V8–V10 boştu; güncel V8 yukarıda kayıtlıdır.
Eski Flyway history ile yükseltme desteklenmez; DB sıfırlamasını kullanıcı yapar.
[Karar ve kanıt](../docs-hardware/progress/hardware-migration-cleanup.md).

**Aşağıdaki eski V1–V10 numaraları, dosya adları ve test sayıları görevlerin teslim
tarihçesidir; güncel migration envanteri yukarıdaki V1–V7 tablosudur.**

**LTZ-ALP-HW-01 uygulama durumu (2026-10-21):**
`V1__create_hardware_profiles.sql` eklendi; SQL ve constraint'ler izole PostgreSQL 17
üzerinde doğrulandı. V1/V2 Flyway ve JPA validate testleri de PASS; canlı DB'ye uygulanmadı.
Gerçek ilk tablo `hardware_profiles`: `id uuid`, `user_id uuid` (dış REF),
`name varchar(100)`, `device_type varchar(32)` (DESKTOP/LAPTOP/OTHER),
`source varchar(32)` (yalnız MANUAL), `version bigint`, `created_at/updated_at timestamptz`.
Ad/tür/kaynak/sürüm CHECK'leri ve `(user_id, created_at, id)` indeksi vardır.
`V2__create_hardware_components_and_selection_catalog.sql` HW-02 için eklendi (test PASS):
`hardware_products` genel modelleri `(category, normalized_model)` ile markadan bağımsız
tekilleştirir. `hardware_brands` ve `hardware_product_brands` opsiyonel üretici ilişkisidir;
ürün tablosunda nullable marka üzerinden tekillik kurulmaz. Katalog yönetimi/arşiv ve
arama HW-10/HW-11 ile aşağıda uygulandı.
`hardware_profile_components`: profile_id (CASCADE FK), opsiyonel product_id/brand_id,
category, model_name/brand_name snapshot, quantity 1..128, source=MANUAL, version, UTC zamanları.
Ürün/kategori ve ürün/marka bileşik FK'leri vardır. Parent profil kilidi ve profileVersion
aynı profilin paralel mutasyonlarını korur. Sekiz sınırlı teknik alan (capacity_gb,
clock_mhz, core_count, power_watts, memory_type, socket, interface_type, form_factor)
embeddable olarak eşlenir; veri yoksa null. JSON serbest özellik alanı kullanılmaz.
Profil silme use-case'i yalnız owner + güncel profileVersion ile hard delete uygular;
bağlı bileşenler CASCADE ile silinir, katalog/marka ve diğer profiller korunur.
İstatistikler owner filtresiyle DB'de toplanır; kayıt ve adet ayrıdır. Yalnız kaydedilen
RAM/depolama kapasitesi adetle çarpılır, kapasitesi bilinmeyen adetler ayrıca bildirilir.
Aşağıdaki genişletilmiş eski tasarım **öneridir**. Gerçek kampanya şeması için V5,
gizlilik için V6/V7, yorum ve rapor için aşağıdaki V8/V9 uygulama tanımları
geçerlidir; sync için aşağıdaki V10 uygulama tanımı geçerlidir.
JPA validate ve open-in-view=false korunur.

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `hardware_brands` | id, name, normalized_name | UQ normalized_name |
| `hardware_products` | id, category (CPU, GPU, RAM, STORAGE, MOTHERBOARD, PSU, MONITOR, OTHER), brand_id FK nullable, model, normalized_model, specs jsonb, benchmark_score, release_year, status | UQ (category, brand_id, normalized_model); marka seçimi opsiyonel (HW-02) |
| `hardware_profiles` | id, user_id REF, name, device_type (DESKTOP, LAPTOP, OTHER), is_primary, visibility (PUBLIC, FRIENDS, PRIVATE), source (MANUAL, DESKTOP_SYNC), last_synced_at, deleted_at, version | Birden fazla bilgisayar (HW-04); ix (user_id) |
| `hardware_profile_components` | id, profile_id FK, category, product_id FK nullable, custom_name, quantity, details jsonb, source (MANUAL, DESKTOP_SYNC) | Katalogda olmayan parça `custom_name` ile |
| `hardware_sync_consents` | id, user_id REF, profile_id FK, granted_at, revoked_at | HW-07: otomatik sync kullanıcı iznine bağlı |
| `hardware_reviews` | id, product_id FK, user_id REF, rating, body, status (VISIBLE, HIDDEN, DELETED), created_at | Partial UQ (product_id, user_id) WHERE status<>'DELETED' |
| `hardware_review_reports` | id, review_id FK, reporter_id REF, reason, status | HW-13; UQ (review_id, reporter_id) |
| `hardware_campaigns` | id, product_id FK, title, url, discount_percent, starts_at, ends_at, source | HW-14 |
| `hardware_deal_posts` | id, author_id REF, category, title, body, source_name, source_url, old_price, new_price, currency, ends_at, status (VISIBLE, HIDDEN, DELETED), upvote_count, downvote_count, comment_count, popularity_score (üretilmiş: (upvote − downvote)×2 + yorum), version, deleted_at | V194 kampanya forumu; https-only URL CHECK; silinince içerik NULL. `downvote_count` ve net oylu puan V196 |
| `hardware_deal_comments` | id, post_id FK, parent_id FK (tek seviye), author_id REF, body, status, version | V194; kök yorum başına yanıt sınırı uygulama katmanında |
| `hardware_deal_votes` | id, post_id FK, user_id REF, direction (UP, DOWN) | V194; UQ (post_id, user_id) tek oy, geri alınabilir; `direction` V196 |
| `hardware_deal_reports` | id, post_id FK, comment_id FK nullable, reporter_id REF, reason, details, status (PENDING, REVIEWED, DISMISSED) | V194; kısmi UQ ile içerik başına tek rapor |
| `hardware_deal_audit` | id, actor_id REF, action, target_id, reason, created_at | V194; append-only (trigger UPDATE/DELETE reddeder) |
| `hardware_deal_post_images` | post_id PK/FK (CASCADE), mime_type (image/jpeg, image/png), width, height, size_bytes, content bytea, version, created_at, updated_at | V195; gönderi başına tek görsel, sunucuda yeniden kodlanmış (EXIF/gömülü veri yok), ≤ 2 MiB / ≤ 6000 px / ≤ 12 MP; audit eylemleri PUT_POST_IMAGE, DELETE_POST_IMAGE |
| `hardware_provider_refs` | id, product_id FK, provider, external_id, last_synced_at | HW-17; UQ (provider, external_id) |
| `outbox_events`, `inbox_events`, `idempotency_records` | §2.4 | |

**LTZ-ALP-HW-02 / HW-10 geliştirmesi:** V3 katalog tablolarına ACTIVE/ARCHIVED
durumu ve sürüm CHECK'leri, aktif ad/model/kategori sayfalama indeksleri ekler.
Mevcut satırlar ACTIVE kalır; V1/V2 değiştirilmez. Silme yerine arşivleme yapılır.
Ürün/marka bağı kullanılan profil bileşeninden kaldırılamaz (mevcut FK → 409).
Yeni seçimde arşivli ürün/marka reddedilir; mevcut profil snapshot'ları korunur.

`hardware_catalog_audit`: id UUID PK, actor_id dış UUID REF, action CHECK,
target_id UUID (hardware kaydına mantıksal referans), reason varchar(500),
created_at timestamptz. UPDATE/DELETE/TRUNCATE trigger ile engellenir;
audit ve iş mutasyonu aynı transaction'dadır. Aktör/zaman indeksi ve transaction
advisory kilidiyle aktör başına 60 başarılı yönetim mutasyonu/dakika sınırı uygulanır.
Limit aşımı tüm mutasyonu geri alır. V3 PostgreSQL 17.11/Flyway/JPA validate
90 testte PASS; canlı DB'ye uygulanmadı.
HW-11 V4 arama migration'ı ACTIVE ürünlerde kategori ile kapasite/frekans/çekirdek/güç
aralıkları için dört partial indeks ekler. Teknik alanlar typed; bilinmeyen değer
filtreyi sağlamaz. LIKE alt metin araması literal escape edilir; extension/harici
arama motoru eklenmedi. V4 ve filtreler PostgreSQL 17/Flyway/JPA ile 117 testte PASS;
indeks varlığı doğrulandı; üretim verisi üzerinde sorgu süre hedefi ölçülmedi.

HW-14 V5 geliştirmesi: `hardware_campaigns` (id UUID PK, product_id gerçek
hardware_products FK, title/source_name/source_url, original_price/sale_price
numeric(12,2), currency char(3), starts_at/ends_at/observed_at/created_at/updated_at
timestamptz, ACTIVE/ARCHIVED status, version bigint). CHECK indirimli fiyatın
pozitif ve orijinalden küçük olmasını, pencere sırasını, gözlem <= güncelleme ve
durum/sürüm aralıklarını korur. Aktif zaman ve ürün/zaman partial indeksleri vardır.
Yalnız yetkili kişinin kaynak/gözlem bilgili yerel kayıtları; harici çağrı yoktur.
Ürün/kampanya arşivlenince okuma filtresi gizler, FK/kayıtlar silinmez.
V1–V5 PostgreSQL 17.11/Flyway/JPA validate ve son modül 134 test PASS;
canlı DB'ye uygulanmadı.

**LTZ-ALP-HW-03 / HW-08:** V6 hardware_profiles.visibility varchar(16) NOT NULL
DEFAULT PRIVATE + PRIVATE/FRIENDS/PUBLIC CHECK ekler. hardware_profile_field_visibility
(profile_id,field_name) ve hardware_profile_category_visibility (profile_id,category)
bileşik PK'li collection tablolarıdır. Her ikisi profile CASCADE FK taşır;
enum değerleri CHECK ile sınırlanır. Collection'lar bağımsız aggregate değildir;
version hardware_profiles üzerindedir, parent pessimistic lock ve profileVersion
bütün rule/component/profil değişikliklerini birlikte korur. Eksik rule PRIVATE.
Component (profile_id,category,created_at,id) indeksi görünür kategori sayfalamasını destekler.
V1–V5 değişmedi; V6 izole PostgreSQL 17/Flyway/JPA validate testlerinden geçti.
V7__name_hardware_privacy_constraints.sql yalnız V6'nın otomatik constraint ve
indeks adlarını §2.2 standardına uyarlar; veri/erişim kuralı değişmez. Test edilmiş
V6 yeniden yazılmadı. İlk Sonar koşusunun 192 başarılı backend testi sırasında
V1–V7 PostgreSQL/Flyway/JPA validate PASS; Sonar kod bulguları ayrı kalite kaydındadır.
Canlı DB'ye migration uygulanmadı. HW-09 ve HW-17 yeni tablo eklemez;
batch parametrik array unnest/LATERAL sayfalaması yalnız doğrulanmış owner profil ID'leriyle çalışır.
User/Social gerçek global gizlilik/ilişki verisi bu DB'ye kopyalanmaz; güvenilir policy
portu onaylı DEFERRED_CONTRACT durumunda üretimde deny eder.

**HW-12 / V8 (2026-10-21):** hardware_reviews gerçek şeması: id/product_id (gerçek FK),
user_id (dış REF), nullable body/rating/body_hash, VISIBLE/HIDDEN/DELETED status,
version, created_at/updated_at/deleted_at. Rating 1..5 veya null. DELETED içerik/puan/hash
null ve deleted_at dolu; diğer durumlarda geçerli body/hash ve deleted_at null CHECK'i.
Silinmemiş (product_id,user_id) ve (user_id,body_hash) partial unique indeksleri;
ürün/status ve yazar/status sayfa indeksleri. DTO'da yazar kimliği/IP/hash yok.
hardware_review_audit iş mutasyonuyla atomik, UPDATE/DELETE/TRUNCATE trigger ile
append-only; body/ham IP saklamaz. hardware_write_limits fixed-minute actor/socket-peer
bucket'ları için composite PK ve TTL indeksidir; ayrı bir job iki dakikayı aşan
bucket'ları dakikada bir temizler (normalde yaklaşık 2–3 dakika tutulur).
HW-12 alt görev verify: 206 PASS, V1–V8 PostgreSQL 17/Flyway/JPA validate PASS;
V8 canlı DB'ye uygulanmadı.

**HW-13 / V9:** hardware_review_reports: id UUID, review_id gerçek FK, reporter_id
dış REF, reason CHECK, details varchar(500), outbox_event_id FK ON DELETE SET NULL,
version bigint ve UTC created_at. (review_id,reporter_id) ve outbox_event_id tekil.
Merkezi Admin case durumu kopyalanmaz. Nullable event bağlantısı, ileride teknik
outbox purge edilirken yerel raporu korur; status/teslim bilinmiyor olarak sunulur.
outbox_events ortak §2.4 alanlarını kullanır; aggregate HARDWARE_REVIEW, v1 tipleri
ContentReported/HardwareReviewModerated, jsonb object <=4 KiB, PENDING/SENT/FAILED
CHECK'leri. Yazıcı PENDING/FAILED toplamını transaction advisory lock ile 10000'de
sınırlar; kapasite aşımı 503 ve iş mutasyonu/audit/quota ile tümden rollback.
V9 immutable audit'in izinli action CHECK'ini genişletir; V8 yeniden yazılmadı.
239 testte PostgreSQL 17/Flyway V1–V9/JPA PASS; canlı DB'ye V8/V9 uygulanmadı.
Gerçek consumer sözleşmesi olmadığından relay/teslim/SENT işlemi uygulanmadı.
SENT retention ve gerçek consumer E2E sonraki mutabakatla ele alınacaktır.

**HW-07 / V10 (2026-10-21):** hardware_profile_components'a nullable
sync_component_key UUID eklendi. Source CHECK artık MANUAL + null key veya
DESKTOP_SYNC + dolu key + null product_id/brand_id ister; profil/key partial unique
indeksi aynı tarama bileşenini tekilleştirir. Manuel PUT kaynak/key'i MANUAL/null
yapar. Profil source=MANUAL oluşturulma kökenidir, sync bunu değiştirmez.

hardware_sync_consents: id UUID PK, profile_id UNIQUE gerçek CASCADE FK,
device_id dış REF, generation UUID, GRANTED/REVOKED status, granted_at/revoked_at,
last_sequence/last_captured_at/last_synced_at, version ve UTC created_at/updated_at.
Status/zaman/sequence metadata bütünlüğü CHECK'lerle korunur; device indeksi vardır.
Her yeni grant generation ve sıra metadata'sını sıfırlar; eski receipt generation'ları
yerel state'e FK değildir. Aktör owner'ı parent profilden gelir; cihaz ID'si yalnız
güvenilir policy ve ayrı typed principal ile doğrulanabilir. Dış cihaz verisi bu
DB'de hesap/credential sistemi olarak kopyalanmaz.

hardware_sync_receipts: id UUID, profile CASCADE FK, UUID idempotency_key/generation,
sequence, request_hash SHA-256, yalnız asgari metadata içeren <=4 KiB response_body
jsonb, version, created_at/expires_at. UNIQUE (profile_id,idempotency_key) ve
(profile_id,generation,sequence); hash/sequence/expiry/JSON CHECK, expiry indeksi.
Profil başına 500 canlı receipt/24 saat; parent kilidi bütçeyi ve uygulamayı seri
hale getirir. Saatlik job süresi dolan kayıtları temizler (yaklaşık 24–25 saat).
Kalıcı last_sequence receipt silinse de eski sırayı reddeder. Profil silme iki yeni
tabloyu ve bileşenleri CASCADE temizler; başka profil/cihaz kayıtları etkilenmez.

HW-06 preview donanım/consent kaydetmez. HW-07 snapshot/state/version/receipt tek
transaction'dır, yalnız DESKTOP_SYNC kümesi değiştirilir; MANUAL/gizlilik korunur.
Mevcut hardware_write_limits kısa TTL altyapısı yeni user/device/peer bucket'larını
da taşır. V1–V10 gerçek PostgreSQL/Flyway/JPA ve 269 mevcut regresyonda PASS;
yeni davranışların final test kanıtı HW-05 kalite kaydında güncellenir. V10 artık
değiştirilmez kabul edilmişti; sonraki açık geliştirme temizliği onayı bu geçmiş
zinciri yukarıdaki V1–V7 envanteriyle değiştirdi.
Canlı DB'ye V10 uygulanmadı. Gerçek Auth/PERF cihaz kontratı ve desktop E2E
onaylı DEFERRED_AUTH / DEFERRED_CONTRACT / NOT_VERIFIED; production policy deny.

### 3.14 recommendation_db — recommendation-service (Alper)

**TASK 1'de uygulanan: V11 `recommendation_observations` (2026-11-14).**
`id uuid` PK (sunucunun runId'si), `algorithm_version varchar(32)`, `occurred_at timestamptz`,
`outcome varchar(16)` (`GENERATED|EMPTY|UNAVAILABLE` CHECK), `candidate_count`, `result_count`,
`total_score integer`, `version bigint`. CHECK'ler 0–500 aday, 0–50 sonuç, sonuç≤aday ve skor
sınırını/sonuç durumunu korur. `occurred_at` indekslidir; PK tekrar teslimi tekilleştirir.
Kullanıcı/hedef REF, ham sinyal veya kişisel geçmiş yoktur. JPA validate ve Flyway temiz kurulum
gerçek disposable PostgreSQL 17'de test edilir; mevcut migration değiştirilmedi.
En çok 30 günlük özet; dakikada 1000 satırlık expired temizliği. Canlı migration/deploy yapılmadı.
[Ölçüm ve saklama sözleşmesi](../docs-recommendation/decisions/task-01-decisions.md).

**TASK 2'de uygulanan: V12 kişisel geçmiş (2026-11-14).** `recommendation_runs` user_id REF
ile owner kapsamlıdır; created_at/expires_at UTC, genre/platform filtreleri, algoritma sürümü
ve sonuç limiti saklanır. Owner+tarih+UUID ve expires_at indeksleri vardır. Item→run ve
feedback→item gerçek FK/CASCADE'dir; game_id yalnız REF'tir. Feedback item_id UNIQUE,
LIKE/NOT_INTERESTED CHECK ve elle yönetilen version≥1 taşır. Hesap advisory lock'u
mutasyonları seri hale getirir; quota hatasında run ve V11 analitiği birlikte rollback olur.
30 gün, hesap başına 500 run, run başına 50 item; expired temizliği dakikada 1000 run'dır.
D4 silme kişisel üç tabloyu cascade temizler; rıza geri çekildiği fark edilince de geçmiş silinir.
Yeni üç tablo JdbcTemplate ile, mevcut gözlem entity'si JPA ile aynı transaction'a katılır;
testler gerçek PostgreSQL constraint/FK'larını ve Hibernate validate'ı ayrı doğrular.

**Aşağıdaki tabloda V12 ile işaretlenenler MEVCUT, kalanlar ÖNERİ'dir:**

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `user_taste_profiles` | user_id PK, genre_weights jsonb, platform_weights jsonb, updated_at | Favori/puan/tamamlanan oyunlardan türetilir (REC-02..05) |
| `user_hardware_snapshots` | user_id + profile_id PK, cpu_score, gpu_score, ram_mb, vram_mb, refreshed_at | hardware event'lerinden |
| `game_requirement_snapshots` | game_id PK, min_cpu_score, min_gpu_score, min_ram_mb, rec_cpu_score, rec_gpu_score, rec_ram_mb, refreshed_at | game-service'ten |
| `recommendation_runs` | id, user_id REF, algorithm_version, genre, platform, result_limit, created_at, expires_at, version | V12 MEVCUT; owner cursor geçmişi; type/algorithm/jsonb filters henüz yok |
| `recommendation_items` | id, run_id FK, game_id REF, score integer, rank, matched_genres varchar(64)[], version | V12 MEVCUT; V13, katalog önerilerinde boş matched_genres dizisine izin verir (0–10); UQ(run_id,rank), UQ(run_id,game_id); FPS/compatibility henüz yok |
| `recommendation_feedback` | id, item_id FK UNIQUE, feedback (LIKE, NOT_INTERESTED), updated_at, version | V12 MEVCUT; ownership run üzerinden; son durum, gösterim/tıklama olayı değildir |
| `assistant_rules` | id, topic (GAME, HARDWARE, LTZ_USAGE), rule_key, conditions jsonb, response_template_key, active, version | REC-22: Python algoritmaları + tanımlı şablonlar, **LLM yok** |
| `recommendation_metrics_daily` | date, type, impressions, clicks, positive_feedback, negative_feedback | REC-23; PK (date, type) |
| `inbox_events` | §2.4 | |

### 3.15 performance_db — performance-service (Alper)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `sync_consents` | user_id PK REF, status (GRANTED, REVOKED), granted_at, revoked_at, version, created_at, updated_at | **V21** · PERF-17/22; kullanıcı başına tek açık izin kaydı; CHECK status ↔ zaman alanları |
| `device_links` | id, auth_device_id REF Auth (UQ), user_id REF, label, status (ACTIVE, DISABLED), linked_at, last_sync_at, disabled_at, version, created_at, updated_at | **V21** · PERF-01/02; cihaz kimliği/token/iptal **Auth'tadır**, burada yalnız Performance referansı; hesap başına en çok 5 aktif bağlantı (uygulama kuralı) |
| `performance_sessions` | id, user_id REF, device_link_id FK nullable (device_links.id, **ON DELETE RESTRICT**), game_id REF Game, game_title (gösterim kopyası), hardware_profile_id REF Hardware (nullable), source (Faz 2'de yalnız `MANUAL`; CHECK), status (ACTIVE, COMPLETED, ABANDONED), started_at, ended_at, **sample_count** (V23; `integer`, CHECK 0..100000; örnek satır sayısı sayacı), version, created_at, updated_at | **V22** · PERF-03/04/20; CHECK status ↔ ended_at (`ACTIVE` ⇒ NULL; diğerleri ⇒ NOT NULL ve ≥ started_at); **UQ kısmi `uq_performance_sessions_active_user` (user_id) WHERE status='ACTIVE'** (kullanıcı başına tek aktif oturum); ix (user_id, started_at DESC), ix (started_at) WHERE ACTIVE; zamanlar yalnız sunucu saatinden; game_id/hardware_profile_id/user_id için FK yok (servis sözleşmesiyle doğrulanır); hesap başına en çok 1000 oturum (uygulama kuralı) |
| `performance_samples` | id, session_id FK (performance_sessions.id, **ON DELETE CASCADE**), user_id REF, device_link_id FK (device_links.id, **ON DELETE RESTRICT**), batch_id (sync_batches.id; düz uuid, FK yok), metric (CPU_TEMP_C, GPU_TEMP_C, CPU_USAGE_PERCENT, GPU_USAGE_PERCENT, RAM_USED_MB, VRAM_USED_MB, DISK_READ_MBPS, DISK_WRITE_MBPS, FAN_RPM, FPS; CHECK), value `double precision`, captured_at, received_at, source (yalnız `DEVICE`; CHECK) | **V23** · PERF-05..12; **UQ `uq_performance_samples_point` (session_id, metric, captured_at)** (ON CONFLICT DO NOTHING ile yinelenen okuma çoğalmaz; aynı zamanda okuma indeksi); metrik başına değer CHECK'i (sıcaklık/FPS `> 0`; kullanım 0..100; bellek/disk/fan `≥ 0` ve üst sınır); `captured_at ≤ received_at + 5 dk`; ix (device_link_id); birim kolonu yoktur (her metriğin birimi sabittir, uygulamada); **append-only** (`version` yok) |
| `performance_reports` | id, session_id FK **UQ** (performance_sessions.id, **ON DELETE CASCADE**), user_id REF, resolution, graphics_preset (LOW, MEDIUM, HIGH, ULTRA, CUSTOM), avg_fps, p1_low_fps, max_cpu_temp_c, max_gpu_temp_c, avg_cpu_usage_percent, avg_gpu_usage_percent (hepsi nullable `double precision`), notes (≤ 500), source (yalnız `MANUAL`), version, created_at, updated_at | **V22** · PERF-13/20; oturum başına tek rapor; CHECK: çözünürlük `^[0-9]{3,5}x[0-9]{3,5}$`, FPS (0, 1000], `p1_low_fps ≤ avg_fps`, sıcaklık 0..150, kullanım 0..100, **en az bir ölçüm dolu** (ölçülmemiş değer uydurulmaz, otomatik doldurma yok); ix (user_id) |
| `performance_sessions` (V24 eki) | **measurement_context_id** (= id; UQ), **hardware_profile_version** (bigint ≥ 0), **measurement_resolution**, **measurement_graphics_preset** (LOW\|MEDIUM\|HIGH\|ULTRA), **measurement_rendering_mode** (`NATIVE_RASTER`) — hepsi birlikte NULL veya birlikte dolu (CHECK); dolu ise hardware_profile_id ve device_link_id zorunlu | **V24** · REC-09; `performance_samples.measurement_context_id` → performance_sessions.measurement_context_id FK (ON DELETE CASCADE); `sync_batches.schema_version` 1\|2\|3 (`ck_sync_batches_session`); indeksler `ix_performance_sessions_evidence`, `ix_performance_samples_context_fps`; eski satırlar backfill edilmez |
| `sync_batches` | id, device_link_id FK, user_id REF, idempotency_key uuid, request_hash (SHA-256 hex), schema_version (1\|2), sample_count, client_sent_at, received_at, expires_at, **session_id REF, stored_count, duplicate_count** (V23) | **V21** · PERF-17/18; **UQ (device_link_id, idempotency_key)**; ON DELETE CASCADE; v1 yalnız zarf; V23: `ck_sync_batches_session` (v1 ⇒ session_id NULL, v2 ⇒ NOT NULL), `ck_sync_batches_sample_result` (stored + duplicate ≤ sample_count) |
| `performance_write_limits` | bucket_key, window_start, hits | **V21** · PK (bucket_key, window_start); yazma hız sınırı sayaçları |
| `performance_account_erasure_fences` | account_hash PK (SHA-256 hex), expires_at | **V21** · PERF-22; Auth D4 silme sonrası yazma çiti (düz hesap kimliği tutulmaz) |
| `idempotency_records`, `outbox_events`, `inbox_events` | §2.4 | |

> **Karar (Faz 1, A + C):** Eşleştirme kodu, cihaz secret'ı, cihaz token'ı ve iptal Auth Service'tedir (`auth_db`). Planlanan `devices` ve `device_pairing_codes` tabloları **kurulmadı**; Performance yalnız `device_links` (REF) tutar. `performance_sessions.device_id` ve sonraki fazlar `device_links.id` üzerine kurulur. `erase_performance_account(uuid)` fonksiyonu (V21) Auth D4 silmesini tek geçişte yürütür. Ayrıntı: `docs-performance/decisions/phase-01-decisions.md`.

> **Karar (Faz 2):** Oturum silinince raporu da silinir (CASCADE, gizlilik: ayrı yetim veri kalmaz). `device_links` silinmez, `DISABLED` kalır; oturumu olan bağlantıyı silmek `RESTRICT` ile engellenir. `erase_performance_account(uuid)` V22'de güncellendi: önce oturumlar (rapor CASCADE), sonra `sync_batches`, sonra oturum/batch'i kalmayan `device_links`, `sync_consents` ve `session-user:` hız sınırı kovaları silinir. Eşzamanlı bitirme/silme hesap düzeyinde advisory lock ile sıralanır. Ayrıntı: `docs-performance/decisions/phase-02-decisions.md`.

> **Karar (Faz 3):** Örnekler uzun biçimde (satır = bir metrik okuması) tutulur; bir oturumda aynı `(metric, captured_at)` noktası tek kez yazılır, çakışma sessizce atlanır ve yanıtta `duplicateSamples` olarak sayılır. Kota: oturum başına 100.000, hesap başına 500.000 örnek (uygulama kuralı; sayaç `performance_sessions.sample_count`). `erase_performance_account(uuid)` V23'te yeniden tanımlandı: oturumlar (örnekler CASCADE; her çağrıda 1000 oturum, kalan varsa fonksiyon `false` döner ve tekrar çalıştırılır), tüm `sync_batches`, oturum/örneği kalmayan `device_links`, `sync_consents` ve hız sınırı kovaları silinir. Ayrıntı: `docs-performance/decisions/phase-03-decisions.md`.

> `performance_samples` hızlı büyür. Saklama süresi/temizleme **henüz yoktur** (kullanıcı oturumu/örnekleri silene kadar kalır; kota büyümeyi sınırlar). Hacim gerçek istemciyle ölçüldüğünde aylık **range partitioning** (`captured_at`) ve saklama süresi değerlendirilir (bkz. docs-performance/reports/issues.md).

### 3.16 admin_db — admin-service (Ortak)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `moderation_cases` | id, source_service, target_type, target_id REF, report_count, status (OPEN, IN_REVIEW, RESOLVED, REJECTED), assigned_to REF, created_at, resolved_at | UQ (source_service, target_type, target_id) WHERE status in ('OPEN','IN_REVIEW') |
| `moderation_actions` | id, case_id FK, actor_id REF, action (HIDE, REMOVE, RESTORE, WARN, SUSPEND, BAN), reason, apply_status (PENDING_APPLY, APPLIED, FAILED), created_at | Gerekçe zorunlu |
| `user_sanctions` | id, user_id REF, type (SUSPEND, BAN), reason, starts_at, ends_at, actor_id REF, revoked_at | auth-service'e komut olarak iletilir |
| `admin_permissions` | id, admin_user_id REF, permission | FR-ADM-08 rol ayrımı |
| `platform_stats_daily` | date PK, new_users, active_users, reviews, posts, events, reports | FR-ADM-05 |
| `audit_logs` | §2.4 | Append-only |
| `outbox_events`, `inbox_events` | §2.4 | |

**Uygulanan durum (V161–V164, Community ve Content moderasyonu):** yukarıdaki tablo hedef tasarımdır. Uygulanan şemada `moderation_cases` (`source_service` `community-service | content-service` (V164), `target_type` `POST | COMMENT` (V163) ve `NEWS | NEWS_COMMENT` (V164; kaynak–hedef uyum CHECK'i), `context_id` REF null (V164: haber yorumu vakasında haber), `status` `OPEN | RESOLVED | DISMISSED` (V163), `report_count`, `last_reported_at` (V162), UQ (source_service, target_type, target_id)), `moderation_actions` (`action` `HIDE | RESTORE | DISMISS` (V163), `apply_status` `PENDING_APPLY | APPLIED | FAILED` (V162), kısmi UQ bekleyen karar), `inbox_events` (`report_id` UQ) ve append-only `audit_logs` vardır. `user_sanctions`, `admin_permissions`, `platform_stats_daily` ve `outbox_events` henüz yoktur.

### 3.17 notification_db — notification-service (Ortak)

| Tablo | Önemli sütunlar | Kısıtlar / not |
| --- | --- | --- |
| `notifications` | id, user_id REF, type, title_key, params jsonb, target_type, target_id, source_event_id, actor_id REF, read_at, created_at, updated_at | **V151 ile uygulandı** (V152: arkadaşlık türleri ve `USER` hedefi; V153: etkinlik türleri `EVENT_REMINDER/EVENT_CANCELLED/EVENT_UPDATED` ve `EVENT` hedefi, etkinlik bilgisi `params` içinde; V156 (2026-12-19): haber türleri `NEWS_UPVOTED/NEWS_COMMENTED` ve `NEWS` hedefi, yorum kimliği/yanıt bilgisi `params` içinde, `NEWS_COMMENTED` okunmamış birleştirme indeksinin dışında). UQ (user_id, source_event_id) — tekrar bildirim yok; kısmi UQ (user_id, type, target_id) `read_at IS NULL` — hedef başına okunmamış tek satır (`params.count` artar); ix (user_id, read_at, created_at desc), (user_id, updated_at desc, id desc). `actor_id` hesap silme içindir. Saklama 30 gün |
| `notification_preferences` | user_id REF, type, channel (IN_APP, EMAIL), enabled | PK (user_id, type, channel) |
| `announcements` | id, title_tr, title_en, body_tr, body_en, audience, published_at, expires_at, created_by REF | FR-NOT duyurular |
| `announcement_reads` | announcement_id FK, user_id REF, read_at | PK (announcement_id, user_id) |
| `inbox_events` | §2.4 | V151 ile uygulandı; 30 gün sonra silinir |
| `erased_accounts` | user_id PK REF, erased_at | V151; silinen hesaba gecikmiş olayla veri yazılmaz |

## 4. İndeks ve sorgu kuralları

- Her REF sütunu sık sorgulanıyorsa indekslenir (`ix_<tablo>_user_id`).
- Liste endpoint'leri **keyset (cursor) sayfalama** tercih eder (`created_at, id`); offset sayfalama yalnız küçük listelerde.
- Metin arama: `pg_trgm` + GIN (oyun adı, kullanıcı adı, ilan, içerik başlığı). Extension migration ile açılır (`create extension if not exists pg_trgm;`) ve DB sahibinin izni gerekir.
- Sayaç sütunları (`like_count`, `participant_count`) aynı transaction'da güncellenir veya periyodik olarak yeniden hesaplanır; yarış koşulu için `version` veya atomik `update ... set x = x + 1`.
- Dinamik sıralama alanları allowlist ile kısıtlanır; SQL string birleştirme yapılmaz.

## 5. Saklama ve imha `[ÖNERİ]`

| Veri | Süre | Yöntem |
| --- | --- | --- |
| E-posta doğrulama kodu, sıfırlama token'ı, eşleştirme kodu | Süresi dolunca + 7 gün | Zamanlanmış silme |
| Revoke edilmiş refresh token | Süre bitimi + 30 gün | Zamanlanmış silme |
| `outbox_events` (SENT) | 7 gün | Zamanlanmış silme |
| `inbox_events` | 30 gün | Zamanlanmış silme |
| `idempotency_records` | 24 saat – 7 gün (`expires_at`) | Zamanlanmış silme |
| `mail_messages` (SENT) | 90 gün, değişkenler gönderimde temizlenir | Zamanlanmış silme |
| `security_events` | 1 yıl | Zamanlanmış silme |
| `audit_logs` | Hukuki karara bağlı (NFR-LEG) | Yalnız arşivleme |
| `sync_batches` (performance) | 24 saat (`expires_at`) | Saatlik zamanlanmış silme |
| `performance_samples` | Kullanıcı silene kadar veya ürün kararıyla belirlenen süre | Partition drop |
| Silinen hesap verisi | AccountDeleted saga'sı | Silme/anonimleştirme |

## 6. Flyway stratejisi

- **Bağlayıcı karar:** [decisions/migrations.md](decisions/migrations.md). Her servis yalnız kendisine ayrılan sürüm aralığını kullanır; bu bölümle çelişirse o dosya geçerlidir.

  | Sahip | Servis → aralık |
  | --- | --- |
  | Alper | hardware V1–V10, recommendation V11–V20, performance V21–V30 |
  | Hamza | game V31–V40, library V41–V50, review V51–V60 |
  | Kerem | auth V61–V70, user V71–V80, mail V81–V90 |
  | Nisa | community V91–V100, content V101–V110, event V111–V120 |
  | Umut | social V121–V130, messaging V131–V140, lfp V141–V150 |
  | Ortak | notification V151–V160, admin V161–V170 (sorumlu geliştirmeden önce belirlenir) |

- Konum: `backend/services/<servis>/src/main/resources/db/migration/`.
- Ad: `V{NUMARA}__{aciklama}.sql` (ör. `V1__create_hardware_tables.sql`, `V31__create_game_tables.sql`, `V61__create_auth_tables.sql`). Numaralar servisin aralığı içinde artan sırayla kullanılır; aralık yetmezse yeni aralık ekipçe kararlaştırılır.
- Yeni migration eklemeden önce servisin mevcut migration geçmişi kontrol edilir; aynı serviste birden fazla geliştirici varsa numara koordine edilir.
- **Uygulanmış migration değiştirilmez**; düzeltme yeni migration ile yapılır.
- Her migration tek mantıksal değişiklik içerir; büyük veri dönüşümleri ayrı migration'dır.
- Kolon silme/yeniden adlandırma iki aşamalıdır (expand → contract): önce yeni kolon + uygulama uyumu, sonraki sürümde eski kolon kaldırılır.
- Seed/referans verisi (roller, kategoriler, türler) migration ile eklenir; DEV'e özel örnek veri production migration'larına girmez.
- `clean`, `repair`, `baseline`, `out-of-order` ve veri silen migration'lar **açık onay** ister (SECURITY.md §9).
- Entity değişikliği ile migration aynı değişiklikte gelir; `ddl-auto=validate` uyuşmazlığı başlangıçta yakalar.
- Testler gerçek PostgreSQL üzerinde migration çalıştırır (Testcontainers veya Compose PostgreSQL — yaklaşım servis sahibince belirlenir).

## 7. Yedekleme ve ortamlar

- DEV verisi `postgres` volume'ündedir; volume silme veya DB reseti açık onay gerektirir.
- Production için günlük `pg_dump` (DB başına) + düzenli geri yükleme testi `[ÖNERİ]`. Üretim verisi DEV'e maskesiz kopyalanmaz.
