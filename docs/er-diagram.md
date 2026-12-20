# LTZ (LobbyTwoZero) — ER Diyagramları

> Gösterim:
> - Düz çizgi / `FK`: aynı veritabanı içindeki gerçek yabancı anahtar.
> - Kesikli çizgi / `REF`: servisler arası **mantıksal** referans (yalnız `uuid`, FK constraint yok).
> - Teknik tablolar (`outbox_events`, `inbox_events`, `idempotency_records`, `audit_logs`) diyagramlarda gösterilmez; kuralları database.md §2.4'tedir.

## 1. Kavramsal (servisler arası) görünüm

```mermaid
flowchart TB
  subgraph auth_db
    ACC[accounts]
  end
  subgraph user_db
    PROF[user_profiles]
    LINK[linked_accounts]
  end
  subgraph game_db
    GAME[games]
  end
  subgraph library_db
    LIBE[library_entries]
  end
  subgraph review_db
    REVW[reviews]
  end
  subgraph social_db
    FRND[friendships]
    BLK[user_blocks]
  end
  subgraph messaging_db
    CONV[conversations]
    MSGS[messages]
  end
  subgraph lfp_db
    LST[lfp_listings]
  end
  subgraph community_db
    POST[posts]
  end
  subgraph content_db
    CNT[contents]
  end
  subgraph event_db
    EVT[events]
    PART[event_participations]
  end
  subgraph hardware_db
    HWP[hardware_profiles]
    HWPR[hardware_products]
  end
  subgraph performance_db
    DEV[devices]
    SES[performance_sessions]
  end
  subgraph recommendation_db
    RECI[recommendation_items]
  end
  subgraph notification_db
    NOTF[notifications]
  end
  subgraph admin_db
    CASE[moderation_cases]
  end

  PROF -. user_id .-> ACC
  LINK -. user_id .-> ACC
  LIBE -. user_id .-> ACC
  LIBE -. game_id .-> GAME
  REVW -. user_id .-> ACC
  REVW -. game_id .-> GAME
  FRND -. user ids .-> ACC
  BLK -. user ids .-> ACC
  MSGS -. sender_id .-> ACC
  LST -. owner_id .-> ACC
  LST -. game_id .-> GAME
  POST -. author_id .-> ACC
  POST -. game_id .-> GAME
  CNT -. author_id .-> ACC
  EVT -. game_id .-> GAME
  PART -. user_id .-> ACC
  HWP -. user_id .-> ACC
  DEV -. user_id .-> ACC
  DEV -. hardware_profile_id .-> HWP
  SES -. game_id .-> GAME
  RECI -. target_id .-> GAME
  RECI -. target_id .-> HWPR
  RECI -. target_id .-> EVT
  NOTF -. user_id .-> ACC
  CASE -. target_id .-> REVW
  CASE -. target_id .-> POST
```

Kanonik kimlikler: kullanıcı için `auth_db.accounts.id` (= `userId`), oyun için `game_db.games.id` (= `gameId`).

## 2. auth_db

```mermaid
erDiagram
  accounts ||--o{ account_roles : has
  roles ||--o{ account_roles : grants
  accounts ||--o{ external_identities : "logs in with"
  accounts ||--o{ email_verification_codes : verifies
  accounts ||--o{ password_reset_tokens : resets
  accounts ||--o| two_factor_secrets : secures
  accounts ||--o{ refresh_tokens : issues
  accounts ||--o{ account_status_history : tracks
  accounts ||--o{ security_events : logs
  accounts ||--o{ auth_notification_outbox : "waits to notify"

  accounts {
    uuid id PK
    varchar email_normalized UK
    varchar username_normalized UK
    varchar password_hash
    varchar status
    timestamptz email_verified_at
    boolean two_factor_enabled
    bigint version
  }
  roles {
    uuid id PK
    varchar code UK
  }
  account_roles {
    uuid account_id PK,FK
    uuid role_id PK,FK
    uuid granted_by "REF"
  }
  external_identities {
    uuid id PK
    uuid account_id FK
    varchar provider "STEAM|GOOGLE"
    varchar provider_subject
  }
  email_verification_codes {
    uuid id PK
    uuid account_id FK
    varchar code_hash
    timestamptz expires_at
    int attempts
  }
  password_reset_tokens {
    uuid id PK
    uuid account_id FK
    varchar token_hash
    timestamptz expires_at
  }
  two_factor_secrets {
    uuid account_id PK,FK
    text secret_encrypted
  }
  refresh_tokens {
    uuid id PK
    uuid account_id FK
    uuid family_id
    varchar token_hash
    timestamptz revoked_at
  }
  account_status_history {
    uuid id PK
    uuid account_id FK
    varchar to_status
    varchar reason
  }
  security_events {
    uuid id PK
    uuid account_id FK
    varchar type
  }
  auth_notification_outbox {
    uuid id PK
    uuid account_id FK
    varchar notification_type
    bytea recipient_ciphertext
    timestamptz next_attempt_at
  }
```

## 3. user_db

> Uygulanan (V71–V74): `user_profiles`, `user_media`, `inbox_events`, `privacy_settings`, `social_friendships`, `social_blocks`, `profile_counters`, `user_preferences` (V73: `locale`, `theme`, `reduced_motion`, `compact_layout`), `linked_accounts` (V74: yalnız Steam, token saklanmaz; aşağıdaki şema uygulanan hâldir), `user_consents` (V76: `user_id` PK/FK, `recommendation_granted`, `recommendation_changed_at`, `updated_at`, `version`; diyagramda gösterilmedi), `erased_accounts` (V77: `user_id` PK, `erased_at`; ilişkisiz, diyagramda gösterilmedi). Ayrıntı: [database.md §3.2](database.md).

```mermaid
erDiagram
  social_friendships {
    uuid user_low_id PK "REF social"
    uuid user_high_id PK "REF social"
    boolean active
    timestamptz changed_at
  }
  social_blocks {
    uuid blocker_id PK "REF social"
    uuid blocked_id PK "REF social"
    boolean active
    timestamptz changed_at
  }
  profile_counters {
    uuid user_id PK "REF; FK yok"
    int library_collection_count
    int review_count
  }
  user_profiles ||--o{ user_media : has
  user_media {
    uuid id PK
    uuid user_id FK "ON DELETE CASCADE"
    varchar kind "AVATAR|COVER"
    varchar storage_key UK
    varchar status "CURRENT|PENDING_DELETE"
  }
  inbox_events {
    uuid event_id PK
    varchar event_type
    varchar producer
    timestamptz processed_at
  }
  user_profiles ||--|| privacy_settings : has
  user_profiles ||--|| user_preferences : has
  user_profiles ||--o{ linked_accounts : links

  user_profiles {
    uuid user_id PK "REF auth.accounts"
    varchar display_name
    varchar avatar_key
    varchar cover_key
    timestamptz onboarding_completed_at
  }
  privacy_settings {
    uuid user_id PK,FK
    varchar library_visibility
    varchar hardware_visibility
    varchar friends_visibility
    varchar performance_visibility
  }
  user_preferences {
    uuid user_id PK,FK
    varchar locale
    varchar theme
    jsonb favorite_genres
  }
  linked_accounts {
    uuid id PK
    uuid user_id FK "UQ(user_id, provider)"
    varchar provider "STEAM"
    varchar external_id "UQ(provider, external_id); NULL = kaldırıldı"
    boolean active
    boolean show_on_profile
    timestamptz consent_at
    timestamptz linked_at
    timestamptz changed_at
    bigint version
  }
```

## 4. mail_db

```mermaid
erDiagram
  mail_messages ||--o{ mail_delivery_attempts : tries

  erased_accounts {
    uuid user_id PK "REF"
    timestamptz erased_at
  }
  mail_messages {
    uuid id PK
    varchar idempotency_key UK
    varchar type "şablon dosyası adı"
    varchar recipient_email
    uuid recipient_user_id "REF"
    varchar status "PENDING|PROCESSING|SENT|FAILED"
    int attempts
  }
  mail_delivery_attempts {
    uuid id PK
    uuid message_id FK
    varchar result
  }
```

## 5. game_db

GAME-24 kaynak yükseltmesi (V173, 5 Kasım 2026); gerçek DEV dağıtımı yapılmadı:

```mermaid
erDiagram
  games ||--o{ game_price_quotes : prices
  games ||--o{ game_price_refresh_state : market_refresh
  game_price_quotes {
    uuid id PK
    uuid game_id FK
    varchar country
    varchar currency
    varchar store
    numeric regular_price
    numeric current_price
    smallint discount_percent
    varchar source "V173: ITAD veya STEAM"
    varchar url
    timestamptz source_updated_at
    timestamptz fetched_at
    timestamptz expires_at
    bigint version
  }
  game_price_refresh_state {
    uuid id PK
    uuid game_id FK
    varchar country
    varchar currency
    varchar status
    timestamptz checked_at
    timestamptz next_attempt_at
    varchar error_code
    bigint version
  }
  game_price_sync_lock {
    uuid id PK
    uuid owner
    timestamptz expires_at
    bigint version
  }
  game_price_market_demand {
    uuid id PK
    varchar country
    varchar currency
    date demand_date
    bigint read_count
    bigint version
  }
```

2026-10-24 kaynak yükseltmesi V171, hesap silme için aşağıdaki teknik bağlamı ekler.
account_id Auth kimliğine REF'tir; başka servis DB'sine FK yoktur. Satır yalnız
silme transaction'ında yaşar, başarıda silinir; hata olursa transaction ile geri alınır.
Audit tablolarının ilişkileri korunur. DEV'e bu çalışma kapsamında uygulanmadı.

```mermaid
erDiagram
  game_account_erasure_context {
    uuid id PK
    bigint transaction_id UK
    uuid account_id "Auth REF; nil olamaz"
    timestamptz created_at
    bigint version
  }
```

GAME-04/05/15 LTZ puan projeksiyonu (aktif V172): Review'ın imleçli dışa aktarma ucundan periyodik beslenen toplam bilgi; kişisel veri yok, Review DB'sine FK/erişim yok.

```mermaid
erDiagram
  games ||--o| game_rating_projection : rating
  game_rating_projection {
    uuid game_id PK,FK
    numeric average_rating "nullable, 1-10, 2 ondalik"
    bigint rating_count
    bigint last_seen_scan
    timestamptz synced_at
    bigint version
  }
  game_rating_sync_state {
    uuid id PK "tek satir"
    bigint scan_generation
    uuid lease_owner "nullable"
    timestamptz lease_until "nullable"
    timestamptz last_attempt_at
    bigint last_completed_scan
    timestamptz last_completed_at "bos ise projeksiyon hazir degil"
    varchar last_error_code
    bigint version
  }
```

Faz 6 eklentisi: başarım ve geri bildirim tabloları (tarihsel V172–V173; güncel aktif zincirde V39–V40, DEV'de uygulanmıştır):

```mermaid
erDiagram
  games ||--o{ game_achievement_definitions : definitions
  games ||--o{ game_developer_feedback : private_feedback
  game_achievement_definitions {
    uuid id PK
    uuid game_id FK
    varchar code "unique with game_id"
    varchar title
    varchar description "nullable"
    boolean visible
    bigint version
    timestamptz created_at
    timestamptz updated_at
  }
  game_developer_feedback {
    uuid id PK
    uuid game_id FK "ON DELETE RESTRICT"
    uuid author_id "REF auth user"
    varchar type "GENERAL|BUG_REPORT|EARLY_ACCESS"
    varchar status "OPEN|IN_PROGRESS|RESOLVED"
    varchar title
    varchar body "private plain text"
    bigint version
    timestamptz created_at
    timestamptz updated_at
  }
```

GAME-23 yerelleştirme ilişkileri (oyun alanları aktif V31,
destek/provenance tabloları aktif V38 / tarihsel V171; `game_languages` ilişkisi aynen korunur):

```mermaid
erDiagram
  games ||--o{ game_language_supports : language_details
  games ||--o{ game_metadata_provenance : field_sources
  games {
    uuid id PK
    varchar metadata_language "nullable"
    varchar language_data_state "UNKNOWN|EMPTY|INVALID|AVAILABLE"
  }
  game_language_supports {
    uuid game_id PK,FK
    varchar language_code PK
    varchar interface_support "UNKNOWN|SUPPORTED|UNSUPPORTED"
    varchar audio_support "UNKNOWN|SUPPORTED|UNSUPPORTED"
    varchar subtitle_support "UNKNOWN|SUPPORTED|UNSUPPORTED"
  }
  game_metadata_provenance {
    uuid game_id PK,FK
    varchar field PK
    varchar source
    varchar data_state
    timestamptz recorded_at
    timestamptz verified_at "nullable"
  }
```

Aşağıdaki başlangıç şema kaydı tarihseldir; fiyat tabloları güncel V173 diyagramında yukarıda gösterilmiştir.
2026-10-21 tarihli son açık talimatla başlangıç kaynakları kesintisiz V31–V40 olarak
10 dosyada yeniden numaralandırıldı. V35 admin yönetimi, V36 grant, V37 geliştirici
içeriği, V38 yerelleştirme/provenance, V39 başarım, V40 feedback'tir. İlişkiler ve
fiziksel şema aynı kalır. 2026-10-21 tarihinde `ltz-dev` Compose ortamı `down -v` ile
sıfırlanıp yeniden kuruldu; DEV `game_db` artık yeni V31–V40 zinciriyle (10 kayıt)
temiz oluşturuldu. Eski 13 dosyalı DEV geçmişi geri yüklenmedi.
Popülerlik bu aşamada editör seçimidir.
[Dosya haritası ve doğrulama raporu](../docs-Game%20Service/LTZ-HAM-GAME-Migration-Yeniden-Yapilandirma.md).

```mermaid
erDiagram
  games ||--o{ game_external_refs : references
  game_external_refs ||--o{ game_identity_audits : audited_by
  games ||--o{ game_identity_audits : identity_history
  games ||--o{ game_terms : has
  catalog_terms ||--o{ game_terms : classifies
  games ||--o{ game_developers : developed_by
  games ||--o{ game_publishers : published_by
  games ||--o{ game_media : shows
  games ||--o{ game_system_requirements : requires
  games ||--o{ game_languages : supports
  games ||--o{ game_field_overrides : locks
  games ||--o{ game_admin_audits : audited_by
  games ||--o{ game_developer_grants : grants
  games ||--o| game_developer_contents : describes
  games ||--o{ game_developer_media : links
  games ||--o{ game_update_notes : announces
  games {
    uuid id PK
    varchar title
    varchar game_type
    varchar origin
    varchar metadata_completeness
    varchar status
    varchar normalized_title
    varchar description
    date release_date
    boolean early_access
    boolean free "V31: Steam ucretsiz; null=bilinmiyor"
    boolean coming_soon "V31: Steam henuz cikmamis; null=bilinmiyor"
    boolean adult "V31: Steam +18 icerik; null=bilinmiyor"
    timestamptz delisted_at "V31: Steam magazadan kaldirilmis; null=listede"
    int editor_rank UK
    timestamptz popularity_updated_at
    uuid editor_actor_id "REF"
    varchar editor_evidence
    timestamptz details_fetched_at
    timestamptz details_expires_at
    timestamptz details_next_attempt_at
    int details_failure_count
    varchar details_last_error_code
    timestamptz created_at
    timestamptz updated_at
    bigint version
  }
  game_languages {
    uuid game_id PK,FK
    varchar language_code PK
  }
  game_external_refs {
    uuid id PK
    uuid game_id FK
    varchar provider "UK(provider,external_id)"
    varchar external_id
    timestamptz last_synced_at
    bigint version
  }
  game_identity_audits {
    uuid id PK
    uuid reference_id FK
    uuid from_game_id FK
    uuid to_game_id FK
    uuid actor_id "REF"
    varchar action
    varchar evidence
    timestamptz created_at
  }
  game_provider_sync_state {
    uuid id PK
    varchar provider UK
    bigint cursor
    varchar run_mode
    varchar sync_status
    timestamptz query_since
    timestamptz last_successful_at
    bigint processed_count
    int failure_count
    timestamptz next_attempt_at
    bigint version
  }
  catalog_terms {
    uuid id PK
    varchar kind "GENRE|CATEGORY|TAG|PLATFORM"
    varchar code "UK(kind,code)"
    varchar name_tr
    varchar name_en
    bigint version
  }
  game_terms {
    uuid game_id PK,FK
    uuid term_id PK,FK
  }
  game_developers {
    uuid game_id PK,FK
    varchar name PK
  }
  game_publishers {
    uuid game_id PK,FK
    varchar name PK
  }
  game_media {
    uuid id PK
    uuid game_id FK
    varchar type
    varchar url
    bigint version
  }
  game_system_requirements {
    uuid id PK
    uuid game_id FK
    varchar platform
    varchar level
    int ram_mb
    bigint version
  }
  game_field_overrides {
    uuid id PK
    uuid game_id FK "UK(game_id,field)"
    varchar field "TITLE|DESCRIPTION|RELEASE_DATE|GAME_TYPE|DEVELOPERS|PUBLISHERS|LOCALIZATION"
    uuid actor_id "REF"
    timestamptz created_at
    bigint version
  }
  game_admin_audits {
    uuid id PK
    uuid game_id FK "nullable"
    uuid actor_id "REF"
    varchar actor_role "ADMIN|MODERATOR|GAME_DEVELOPER"
    varchar action
    varchar reason
    varchar details
    timestamptz created_at
  }
  game_developer_grants {
    uuid id PK
    uuid game_id FK "partial UK(game_id,developer_user_id) where revoked_at is null"
    uuid developer_user_id "REF"
    uuid granted_by "REF"
    timestamptz granted_at
    uuid revoked_by "REF"
    timestamptz revoked_at
    bigint version
  }
  game_developer_contents {
    uuid game_id PK,FK
    varchar description
    uuid author_id "REF"
    varchar status "VISIBLE|HIDDEN"
    uuid moderated_by "REF"
    varchar moderation_reason
    timestamptz moderated_at
    bigint version
  }
  game_developer_media {
    uuid id PK
    uuid game_id FK
    uuid author_id "REF"
    varchar type "IMAGE|VIDEO|DEMO"
    varchar url "https"
    varchar alt_text
    varchar status "VISIBLE|HIDDEN|DELETED"
    uuid moderated_by "REF"
    bigint version
  }
  game_update_notes {
    uuid id PK
    uuid game_id FK
    uuid author_id "REF"
    varchar title
    varchar body
    varchar status "VISIBLE|HIDDEN|DELETED"
    uuid moderated_by "REF"
    bigint version
  }
```

## 6. library_db

```mermaid
erDiagram
  game_snapshots ||--o{ library_entries : describes

  library_entries {
    uuid id PK
    uuid user_id "REF, UK(user_id, game_id)"
    uuid game_id "REF"
    boolean in_collection
    boolean favorite
    boolean completed
    bigint version
  }
  game_snapshots {
    uuid game_id PK "REF game.games"
    varchar title
    varchar cover_url
    varchar status
  }
  library_summary_outbox {
    uuid user_id PK "REF"
    bigint change_seq
    int attempts
    timestamptz next_attempt_at
  }
```

> `game_snapshots` → `library_entries` ilişkisi mantıksaldır (aynı DB, FK zorunlu değil); oyun snapshot'ı event ile gelir.
> `library_summary_outbox` (V43, LIB-10) kullanıcı başına tek "özet değişti" işaretidir; `library_entries` ile FK yoktur (REF), `LibrarySummaryChanged` sayıları gönderimde okunur.

## 7. review_db

```mermaid
erDiagram
  reviews ||--o{ review_likes : liked
  reviews ||--o{ review_reports : reported

  reviews {
    uuid id PK
    uuid user_id "REF"
    uuid game_id "REF"
    smallint rating
    boolean recommended
    varchar status "VISIBLE|HIDDEN|DELETED"
  }
  review_likes {
    uuid review_id PK,FK
    uuid user_id PK "REF"
  }
  review_reports {
    uuid id PK
    uuid review_id FK
    uuid reporter_id "REF"
    varchar status
  }
  game_rating_summaries {
    uuid game_id PK "REF"
    int review_count
    numeric avg_rating
  }
```

## 8. social_db

```mermaid
erDiagram
  friend_requests {
    uuid id PK
    uuid sender_id "REF"
    uuid receiver_id "REF"
    varchar status "PENDING|ACCEPTED|REJECTED|CANCELLED"
    timestamptz created_at
    timestamptz responded_at
    bigint version
  }
  friendships {
    uuid user_low_id PK "REF"
    uuid user_high_id PK "REF"
    timestamptz created_at
  }
  user_blocks {
    uuid blocker_id PK "REF"
    uuid blocked_id PK "REF"
    timestamptz created_at
  }
  friend_invite_codes {
    uuid id PK
    uuid user_id "REF, UK(user_id) WHERE revoked_at IS NULL"
    varchar code UK
    timestamptz created_at
    timestamptz expires_at
    int max_uses
    int used_count
    timestamptz revoked_at
    bigint version
  }
  %% social_privacy_settings oluşturulmadı: arkadaş listesi görünürlüğü user-service'te tutulur (SOC-12).
```

## 9. messaging_db

```mermaid
erDiagram
  conversations ||--o{ conversation_members : includes
  conversations ||--o{ messages : contains
  conversations ||--o{ message_read_ranges : "read ranges"
  conversations ||--o{ message_attachments : "uploads"
  messages |o--o| message_attachments : attaches
  attachment_blobs ||--o{ message_attachments : "shared content"
  messages ||--o{ message_reactions : reacted
  messages ||--o{ message_hidden_for_users : "hidden for"
  messages |o--o{ messages : "reply_to"

  conversations {
    uuid id PK
    varchar type "DIRECT|GROUP"
    varchar title "yalnız GROUP, 1-100"
    varchar direct_key UK "yalnız DIRECT"
    uuid created_by "REF"
    timestamptz created_at
    bigint last_message_seq "mesaj sırası"
    timestamptz last_activity_at
    bigint version
  }
  conversation_members {
    uuid conversation_id PK,FK
    uuid user_id PK "REF"
    varchar role "OWNER|ADMIN|MEMBER; aktif tek OWNER"
    timestamptz joined_at
    timestamptz left_at "dolu: ayrıldı/çıkarıldı"
    uuid removed_by "REF"
    bigint visible_from_seq "görebildiği ilk mesaj"
    bigint last_read_seq "okuma işaretçisi"
  }
  messages {
    uuid id PK
    uuid conversation_id FK
    bigint seq "UK(conversation_id, seq)"
    uuid sender_id "REF"
    varchar client_message_id "UK(sender_id, client_message_id)"
    varchar type "TEXT|IMAGE|GIF|VOICE"
    text body "1-4000; TEXT'te zorunlu"
    varchar gif_provider "yalnız GIF: GIPHY"
    varchar gif_id
    varchar gif_url "https"
    varchar gif_preview_url "https"
    int gif_width
    int gif_height
    timestamptz created_at
    uuid reply_to_message_id FK "SET NULL"
    int forward_count "iletildi sayacı"
    timestamptz deleted_at "herkesten silindi"
    uuid deleted_by "REF"
  }
  message_attachments {
    uuid id PK
    uuid conversation_id FK "ON DELETE CASCADE"
    uuid uploader_id "REF"
    uuid message_id FK,UK "null: gönderilmedi"
    uuid blob_id FK "RESTRICT"
    boolean forwarded "iletme bağlantısı"
    varchar mime_type "png|jpeg|gif|audio/webm"
    int size_bytes "<= 1 MB"
    int width "yalnız görsel"
    int height "yalnız görsel"
    int frame_count "yalnız görsel"
    int duration_ms "yalnız ses, 500-121000"
    bytea waveform "yalnız ses, 64 bayt, opsiyonel"
    timestamptz created_at
  }
  attachment_blobs {
    uuid id PK
    int size_bytes "<= 1 MB"
    bytea content
    timestamptz created_at
  }
  message_reactions {
    uuid message_id PK,FK
    uuid user_id PK "REF; kişi başına tek"
    varchar emoji "1-32"
    timestamptz reacted_at
  }
  message_read_ranges {
    uuid id PK
    uuid conversation_id FK "ON DELETE CASCADE"
    uuid user_id "REF"
    bigint from_seq "CHECK >= 1"
    bigint to_seq "CHECK from_seq <= to_seq"
    timestamptz read_at "aralığın okunma saati"
  }
  message_hidden_for_users {
    uuid user_id PK "REF"
    uuid message_id PK,FK
    timestamptz hidden_at
  }
  rate_limit_windows {
    uuid user_id PK "REF"
    varchar bucket PK "gif-search|reaction"
    timestamptz window_start PK
    int hits
  }
  stream_relay_events {
    bigserial id PK
    timestamptz created_at "5 dk sonra silinir"
    text payload "alıcı başına olay JSON"
  }
```

## 10. lfp_db

```mermaid
erDiagram
  lfp_listings ||--|{ lfp_listing_roles : has

  lfp_listings {
    uuid id PK
    uuid owner_id "REF"
    uuid game_id "REF"
    varchar game_title_snapshot
    varchar platform "PC|PLAYSTATION|XBOX|NINTENDO_SWITCH|MOBILE|OTHER"
    varchar skill_level "nullable"
    int players_needed "1-50"
    timestamptz play_time_start "nullable"
    timestamptz play_time_end "nullable"
    boolean mic_required
    varchar description
    varchar status "OPEN|CLOSED|EXPIRED"
    timestamptz expires_at
    timestamptz created_at
    timestamptz closed_at "nullable"
    bigint version
  }
  lfp_listing_roles {
    uuid listing_id PK,FK
    int position PK "0-4"
    varchar role
  }
```

> V141 (LTZ-UMT-LFP-01). Önceki taslaktaki `lfp_reports` ilan raporlama görevi olmadığı için oluşturulmadı; `FULL` durumu kullanılmıyor.

## 11. community_db

```mermaid
erDiagram
  forums ||--o{ posts : groups
  posts ||--o{ post_images : has
  posts ||--o{ post_likes : liked
  posts ||--o{ comments : has
  comments |o--o{ comments : replies
  posts |o--o{ posts : reposts

  forums {
    uuid id PK
    uuid game_id "REF"
    varchar slug UK
    varchar title
    varchar status "VISIBLE|HIDDEN"
  }
  posts {
    uuid id PK
    uuid author_id "REF"
    uuid forum_id FK
    uuid game_id "REF"
    uuid repost_of_id FK "orijinal gonderi"
    text body "repost'ta null olabilir"
    varchar category
    varchar status
    int like_count
    int comment_count
  }
  post_images {
    uuid id PK
    uuid post_id FK
    bytea content
    varchar mime_type
    int sort_order
  }
  post_likes {
    uuid post_id PK,FK
    uuid user_id PK "REF"
    timestamptz created_at
  }
  comments {
    uuid id PK
    uuid post_id FK
    uuid parent_comment_id FK
    uuid author_id "REF"
    text body
    varchar status "VISIBLE|HIDDEN|DELETED"
  }
  community_reports {
    uuid id PK
    varchar target_type "POST|COMMENT"
    uuid target_id "polimorfik, FK yok"
    uuid target_author_id "REF"
    uuid reporter_id "REF"
    varchar reason
    varchar status "OPEN|RESOLVED|DISMISSED"
  }
  user_blocks {
    uuid blocker_id PK "REF"
    uuid blocked_id PK "REF"
    timestamptz created_at
  }
  user_block_markers {
    uuid blocker_id PK "REF"
    uuid blocked_id PK "REF"
    timestamptz last_event_at
  }
  outbox_events {
    uuid id PK
    varchar event_type
    jsonb payload
    varchar status "PENDING|SENT|FAILED"
  }
  inbox_events {
    uuid event_id PK
    varchar event_type
    varchar producer
  }
```

## 12. content_db

```mermaid
erDiagram
  content_categories ||--o{ content_category_assignments : classifies
  contents ||--o{ content_category_assignments : "categorized as"
  contents ||--o{ content_translations : "translated as"
  contents ||--o{ content_images : has
  contents ||--o{ content_sources : cites
  contents ||--o{ content_moderation_actions : "moderated by"
  contents ||--o{ content_votes : "voted (V200)"
  contents ||--o{ content_upvote_notices : "upvote notified (V200)"
  contents ||--o{ content_comments : "commented (V200)"
  contents ||--o{ content_reports : "reported (V200)"
  content_comments ||--o{ content_comment_moderation_actions : "moderated (V200)"
  content_comments ||--o{ content_comments : "replied (tek seviye)"

  content_categories {
    uuid id PK
    varchar code UK "sabit liste, 32 kayıt (V103, V108 CAMPAIGN, V200 GENRE)"
    varchar kind "PLATFORM|TOPIC|GENRE"
    varchar name_tr
    varchar name_en
    int sort_order
  }
  content_category_assignments {
    uuid content_id PK,FK
    uuid category_id PK,FK
  }
  contents {
    uuid id PK
    uuid author_id "REF"
    varchar type "NEWS|ANNOUNCEMENT|USER_CONTENT"
    uuid game_id "REF game-service (V104)"
    timestamptz published_at "V104"
    date source_publication_date "V202, kaynak yayım tarihi, isteğe bağlı"
    varchar slug UK "uygulanmadı"
    uuid event_id "REF event-service, yalnız ANNOUNCEMENT (V108)"
    timestamptz campaign_starts_at "V108, isteğe bağlı"
    timestamptz campaign_ends_at "V108, doluysa kampanya"
    varchar status "DRAFT|PUBLISHED|REMOVED|ARCHIVED"
    varchar default_locale "tr|en (V101)"
    varchar content_hash "mükerrer içerik, kısmi UQ (V101)"
    timestamptz deleted_at "soft delete (V101)"
    boolean featured "V104, yalnız PUBLISHED"
    timestamptz featured_at "V104"
    uuid featured_by "REF, ADMIN (V104)"
    timestamptz removed_at "V106, yalnız REMOVED"
    uuid removed_by "REF, moderatör (V106)"
    varchar removed_reason "V106"
    int upvote_count "V200"
    int downvote_count "V200"
    int comment_count "V200"
  }
  content_votes {
    uuid content_id PK,FK "V200"
    uuid user_id PK "REF, kişi başına tek oy"
    varchar direction "UP|DOWN"
    timestamptz created_at
    timestamptz updated_at
  }
  content_upvote_notices {
    uuid content_id PK,FK "V200"
    uuid user_id PK "REF, ilk yukarı oy bildirimi"
    timestamptz notified_at
  }
  content_comments {
    uuid id PK "V200"
    uuid content_id FK
    uuid parent_id FK "kök yorum, null"
    uuid author_id "REF; hesap silmede nil"
    varchar body "1-2000, DELETED iken null"
    varchar status "VISIBLE|DELETED|REMOVED"
    timestamptz created_at
    bigint version
  }
  content_reports {
    uuid id PK "V200 eki 2026-12-20"
    varchar target_type "NEWS|NEWS_COMMENT"
    uuid target_id "haber ya da yorum"
    uuid content_id FK
    uuid reporter_id "REF"
    uuid target_author_id "REF"
    varchar reason
    varchar status "OPEN|RESOLVED|DISMISSED"
    bigint version
  }
  content_comment_moderation_actions {
    uuid id PK "V200 eki 2026-12-20"
    uuid comment_id FK
    uuid content_id FK
    varchar action "REMOVE|RESTORE"
    uuid actor_id "REF"
    varchar actor_role "MODERATOR|ADMIN"
  }
  outbox_events {
    uuid id PK "V200, NewsUpvoted|NewsCommented|ContentReported"
    varchar event_type
    jsonb payload
    varchar status "PENDING|SENT|FAILED"
    int attempts
    timestamptz next_attempt_at
  }
  content_translations {
    uuid content_id PK,FK
    varchar locale PK
    varchar title "null olabilir (V202)"
    varchar summary
    text body
  }
  content_images {
    uuid id PK
    uuid content_id FK
    bytea content "V102, storage_key yok"
    varchar mime_type "image/jpeg|image/png"
    int sort_order "0-5"
    varchar alt_tr "V108, nullable"
    varchar alt_en "V108, nullable"
  }
  content_sources {
    uuid id PK
    uuid content_id FK
    varchar title
    varchar url "null olabilir (V201); doluysa yalnız https (V103)"
    date source_date "V202 öncesi veriler korunur"
    int sort_order "0-2, UQ (content_id, sort_order)"
  }
  content_moderation_actions {
    uuid id PK
    uuid content_id FK
    varchar action "REMOVE|RESTORE"
    uuid actor_id "REF, moderatör (V106)"
    varchar actor_role "MODERATOR|ADMIN, admin-service doğrulaması (V107)"
    varchar source "ADMIN_SERVICE (V107)"
    varchar reason
    uuid report_id "REF"
    uuid event_id
    timestamptz created_at
  }
  audit_logs {
    uuid id PK "V109, append-only"
    uuid actor_id "REF, ADMIN; hesap silmede nil"
    varchar actor_role "ADMIN"
    varchar action
    varchar target_type "CONTENT"
    uuid target_id "FK yok"
    jsonb metadata
    timestamptz created_at
  }
  inbox_events {
    uuid event_id PK "V106, olay tekilleştirme"
    varchar event_type
    varchar producer
    timestamptz processed_at
  }
```

## 13. event_db

```mermaid
erDiagram
  events ||--o{ event_participations : has
  event_participations ||--o| participation_penalties : causes
  events ||--o| event_polls : runs
  event_polls ||--o{ event_poll_options : offers
  event_polls ||--o{ event_poll_votes : collects
  event_poll_options ||--o{ event_poll_votes : chosen
  events ||--o{ event_reminders : schedules
  events ||--o| tournament_brackets : structures

  events {
    uuid id PK
    uuid organizer_id "REF"
    uuid game_id "REF"
    varchar type
    timestamptz starts_at
    int capacity
    int participant_count
    varchar status "PLANNED|ACTIVE|COMPLETED|CANCELLED"
    bigint version
  }
  event_participations {
    uuid id PK
    uuid event_id FK
    uuid user_id "REF"
    varchar status
  }
  participation_penalties {
    uuid id PK
    uuid user_id "REF"
    uuid source_participation_id FK
    varchar status "ACTIVE|CONSUMED"
    uuid consumed_event_id FK
  }
  event_polls {
    uuid id PK
    uuid event_id FK,UK
    varchar question
  }
  event_poll_options {
    uuid id PK
    uuid poll_id FK
    smallint position
    varchar label
  }
  event_poll_votes {
    uuid poll_id PK,FK
    uuid user_id PK "REF"
    uuid option_id FK
  }
  event_reminders {
    uuid id PK
    uuid event_id FK
    timestamptz remind_at
  }
  tournament_brackets {
    uuid id PK
    uuid event_id FK
    jsonb data
  }
```

## 14. hardware_db

**2026-11-08:** Onaylı V191, `hardware_product_sources.category` CHECK'ini GPU ile
genişletir; ilişkiler ve UUID'ler değişmez. GPU typed_specs: chipset, capacityGb
(VRAM GB), clockMhz, boostClockMhz, lengthMm, color; fiyat yoktur.

**2026-11-07 katalog aktarımı, V9/V10:** Kaynak tekilliği `(source_provider,external_product_id)`;
ürün varyantı `(category,normalized_model,catalog_variant)`. Eski profil/yorum
ilişkileri korunur. `hardware_product_sources.source_revision` sabit commit'i taşır.

```mermaid
erDiagram
  hardware_products ||--o| hardware_product_sources : "product_id unique FK CASCADE"
  hardware_product_sources ||--o{ hardware_product_media : "source_id FK CASCADE"
  hardware_product_sources {
    uuid id PK
    uuid product_id FK,UK
    varchar source_provider "OPEN_ICECAT veya PC_PART_DATASET"
    varchar external_product_id "teknik fingerprint"
    varchar source_revision "40 haneli commit"
    jsonb typed_specs "yalnız whitelist teknik alanlar"
  }
  hardware_dataset_import_runs {
    uuid id PK
    varchar source_revision
    jsonb files "SHA-256 ve kategori sayımları"
    jsonb summary "sonuç sayımları ve hata kodları"
    varchar status "SUCCEEDED veya PARTIAL"
    timestamptz started_at
    timestamptz finished_at
    bigint version
  }
```

**2026-10-24 Auth/D4 eklemesi:** V1–V7 korunur, V8 ile 17. tablo eklenir.
Bu teknik fence'in profil/hesap UUID FK'si yoktur; SHA-256 özeti ve expiry dışında
kişisel veri tutmaz. Kullanıcı yazması ve temizleme hesap bazlı transaction kilidi paylaşır.

```mermaid
erDiagram
  hardware_account_erasure_fences {
    varchar account_hash PK "SHA-256; pseudonymous, anonim değil"
    timestamptz expires_at "17 dakika etkin; periyodik purge"
  }
```

Audit trigger'ları normal UPDATE/DELETE/TRUNCATE'i reddeder; V8 yalnız onaylı hesap
temizliğinde actor veya o hesaba ait review hedefiyle bağlı satırları kalıcı kaldırır.
Tüm profil alt tabloları CASCADE ile, rapor/outbox/review/audit/kişisel bucket'lar
paket başına aynı transaction'da temizlenir. Paket commit'inden sonra 503 retry,
tüm hesap temizlenince 204 verilir. Global katalog ve ilgisiz kullanıcılar korunur.
[Politika ve mutabakat](../docs-hardware/integration/auth/entegrasyon-v1/auth-integration-02.md).
Devamındaki 16 tablo / 7 migration açıklaması 2026-10-21 başlangıç tarihçesidir.

**Güncel geliştirme envanteri (2026-10-21):** Kullanıcı onayıyla aynı 16 tablo,
7 ilişkili başlangıç migration'ında oluşturulur: V1 profil/gizlilik, V2 katalog,
V3 bileşenler, V4 kampanyalar, V5 yorum/audit/limitler, V6 rapor/outbox, V7 sync.
Son alanlar ve named constraint'ler doğrudan CREATE TABLE içindedir; ALTER yoktur.
Tablo ilişkileri, CASCADE/SET NULL, partial unique ve audit korumaları değişmedi;
eski/yeni pg_catalog karşılaştırması PASS. Eski history ile yerinde yükseltme yoktur.
[Güncel dosya envanteri](../docs-hardware/progress/hardware-migration-cleanup.md).
Aşağıdaki V1–V10 adımları ve test sayıları **önceki teslim tarihçesidir**;
ilişkiler geçerlidir, aktif dosya numaraları yukarıdaki yeni gruplamadır.

LTZ-ALP-HW-01 / 2026-10-21: V1 SQL/constraint kontrolü izole PostgreSQL 17'de PASS;
V1/V2 Flyway/JPA testleri PASS; canlı DB'ye uygulanmadı.
Uygulanan şema tanımı aşağıdadır; devamındaki geniş diyagram gelecek görevlerin önerisidir.

```mermaid
erDiagram
  hardware_profiles {
    uuid id PK
    uuid user_id "Dış REF; FK yok"
    varchar name "1..100"
    varchar device_type "DESKTOP|LAPTOP|OTHER"
    varchar source "MANUAL"
    bigint version
    timestamptz created_at
    timestamptz updated_at
  }
```

HW-02 V2 eklendi (PostgreSQL 17/Flyway/JPA testleri PASS):

```mermaid
erDiagram
  hardware_profiles ||--o{ hardware_profile_components : "CASCADE"
  hardware_products ||--o{ hardware_profile_components : "optional product/category FK"
  hardware_products ||--o{ hardware_product_brands : supports
  hardware_brands ||--o{ hardware_product_brands : supports
  hardware_product_brands |o--o{ hardware_profile_components : "optional product/brand FK"
```

HW-10 / V3 (PostgreSQL/Flyway/JPA PASS): ürün ve marka status alanları
ACTIVE/ARCHIVED; fiziksel silme yapılmaz. Aynı ürün/marka FK'leri korunur.
`hardware_catalog_audit` actor_id (dış REF), target_id, action, reason ve UTC zaman
tutar; iş mutasyonuyla atomik ve append-only'dir. Teknik audit tablosu yukarıdaki
genel gösterim kuralı gereği diyagrama eklenmez. V1/V2 değiştirilmedi.

HW-11/V4 teknik filtre indeksleri PostgreSQL/Flyway/JPA testlerinden geçti.
HW-14/V5 kampanya şeması (PostgreSQL/Flyway/JPA PASS; modül 134 test):

```mermaid
erDiagram
  hardware_products ||--o{ hardware_campaigns : promotes
  hardware_campaigns {
    uuid id PK
    uuid product_id FK
    varchar title
    varchar source_name
    varchar source_url
    numeric original_price
    numeric sale_price
    char currency
    timestamptz starts_at
    timestamptz ends_at
    timestamptz observed_at
    varchar status "ACTIVE|ARCHIVED"
    bigint version
  }
```

Kampanyanın fiyat ve kaynağı kayıtlı beyan; otomatik fiyat doğrulaması yok.
Arşivleme referansları korur; normal okumada ürün/kampanya ACTIVE ve geçerli pencere aranır.

HW-08/V6 gizlilik şeması (izole PostgreSQL/Flyway/JPA PASS):

```mermaid
erDiagram
  hardware_profiles ||--o{ hardware_profile_field_visibility : "CASCADE aggregate rules"
  hardware_profiles ||--o{ hardware_profile_category_visibility : "CASCADE aggregate rules"
  hardware_profiles {
    uuid id PK
    varchar visibility "PRIVATE default; FRIENDS|PUBLIC"
    bigint version "shared aggregate version"
  }
  hardware_profile_field_visibility {
    uuid profile_id PK,FK
    varchar field_name PK "six allowed fields"
    varchar visibility "PRIVATE|FRIENDS|PUBLIC"
  }
  hardware_profile_category_visibility {
    uuid profile_id PK,FK
    varchar category PK "12 categories"
    varchar visibility "PRIVATE|FRIENDS|PUBLIC"
  }
```

Eksik kural PRIVATE. User/Social sahipli dış tercih/ilişki verisi burada tutulmaz.
HW-09/HW-17 mevcut profil/component tablolarından sınırlı DTO üretir; yeni tablo yok.

HW-12/V8 yorum şeması (206 test / PostgreSQL/Flyway/JPA PASS):

```mermaid
erDiagram
  hardware_products ||--o{ hardware_reviews : "catalog target FK"
  hardware_reviews {
    uuid id PK
    uuid product_id FK
    uuid user_id "external REF"
    varchar body "1..5000 or deleted NULL"
    int rating "optional 1..5"
    varchar body_hash "normalized copy fingerprint"
    varchar status "VISIBLE|HIDDEN|DELETED"
    bigint version
    timestamptz created_at
    timestamptz updated_at
    timestamptz deleted_at
  }
```

Silinmemiş ürün/yazar ve yazar/body_hash partial tekillikleri vardır. Teknik audit
append-only, actor/socket-peer rate bucket'ları kısa TTL'lidir; diyagramda gösterilmez.
HW-13/V9 rapor şeması (239 test / PostgreSQL/Flyway/JPA PASS):

```mermaid
erDiagram
  hardware_reviews ||--o{ hardware_review_reports : "report target FK"
  hardware_review_reports {
    uuid id PK
    uuid review_id FK
    uuid reporter_id "external REF"
    varchar reason "six allowed reasons"
    varchar details "optional 1..500"
    uuid outbox_event_id "nullable FK; ON DELETE SET NULL"
    bigint version
    timestamptz created_at
  }
```

Review/reporter tekildir; audit ve outbox teknik tabloları genel kural gereği çizilmez.
Outbox sadece PENDING yerel kayıt üretir; gerçek Admin/Notification teslimi ertelenmiştir.

HW-07/V10 sync şeması (V1–V10 PostgreSQL/Flyway/JPA PASS; canlı DB'ye uygulanmadı):

```mermaid
erDiagram
  hardware_profiles ||--o| hardware_sync_consents : "CASCADE; one current consent"
  hardware_profiles ||--o{ hardware_profile_components : "CASCADE"
  hardware_sync_consents {
    uuid id PK
    uuid profile_id FK,UK
    uuid device_id "external REF"
    uuid generation
    varchar status "GRANTED|REVOKED"
    timestamptz granted_at
    timestamptz revoked_at
    bigint last_sequence
    timestamptz last_captured_at
    timestamptz last_synced_at
    bigint version
  }
  hardware_profile_components {
    uuid sync_component_key "nullable; unique with profile"
    varchar source "MANUAL|null key; DESKTOP_SYNC|required key"
  }
```

Profil source=MANUAL kökeni korunur. Teknik hardware_sync_receipts diyagramda
gösterilmez: profile CASCADE FK, key ve generation/sequence tekillikleri,
24 saat TTL ve profil başına 500 canlı kayıt sınırı vardır. Dış cihaz credential/
hesap tablosu veya cross-DB FK eklenmedi. Gerçek cihaz policy üretimde deny.

**Eski geniş tasarım önerisi (uygulanmış şemayı temsil etmez):**
Aşağıdaki eski diyagram yerine gerçek kapsam için yukarıdaki uygulanmış ilişkiler
ve güncel V1–V7 envanteri esas alınır; provider tabloları uygulanmadı.
Ürün/marka ilişkisi güncel V2 içinde ayrıdır.

```mermaid
erDiagram
  hardware_brands |o--o{ hardware_products : makes
  hardware_products ||--o{ hardware_profile_components : "used in"
  hardware_profiles ||--o{ hardware_profile_components : contains
  hardware_profiles ||--o{ hardware_sync_consents : allows
  hardware_products ||--o{ hardware_reviews : reviewed
  hardware_reviews ||--o{ hardware_review_reports : reported
  hardware_products ||--o{ hardware_campaigns : promoted
  hardware_products ||--o{ hardware_provider_refs : "mapped by"

  hardware_brands {
    uuid id PK
    varchar normalized_name UK
  }
  hardware_products {
    uuid id PK
    varchar category
    uuid brand_id FK "opsiyonel"
    varchar model
    jsonb specs
    int benchmark_score
  }
  hardware_profiles {
    uuid id PK
    uuid user_id "REF"
    varchar name
    varchar device_type "DESKTOP|LAPTOP|OTHER"
    varchar visibility
    varchar source "MANUAL|DESKTOP_SYNC"
    bigint version
  }
  hardware_profile_components {
    uuid id PK
    uuid profile_id FK
    uuid product_id FK "nullable"
    varchar category
    varchar custom_name
    varchar source
  }
  hardware_sync_consents {
    uuid id PK
    uuid profile_id FK
    uuid user_id "REF"
    timestamptz revoked_at
  }
  hardware_reviews {
    uuid id PK
    uuid product_id FK
    uuid user_id "REF"
    smallint rating
    varchar status
  }
  hardware_review_reports {
    uuid id PK
    uuid review_id FK
    uuid reporter_id "REF"
  }
  hardware_campaigns {
    uuid id PK
    uuid product_id FK
    numeric discount_percent
    timestamptz ends_at
  }
  hardware_provider_refs {
    uuid id PK
    uuid product_id FK
    varchar provider
    varchar external_id
  }
  hardware_deal_posts ||--o{ hardware_deal_comments : has
  hardware_deal_posts ||--o{ hardware_deal_votes : receives
  hardware_deal_posts ||--o{ hardware_deal_reports : reported
  hardware_deal_posts ||--o| hardware_deal_post_images : has_image
  hardware_deal_comments ||--o{ hardware_deal_comments : replies
  hardware_deal_posts {
    uuid id PK
    uuid author_id "REF"
    varchar category
    varchar status
    int upvote_count
    int downvote_count
    int comment_count
    bigint version
  }
  hardware_deal_comments {
    uuid id PK
    uuid post_id FK
    uuid parent_id FK
    uuid author_id "REF"
  }
  hardware_deal_votes {
    uuid id PK
    uuid post_id FK
    uuid user_id "REF"
    varchar direction
  }
  hardware_deal_reports {
    uuid id PK
    uuid post_id FK
    uuid comment_id FK
    uuid reporter_id "REF"
  }
  hardware_deal_audit {
    uuid id PK
    uuid actor_id "REF"
    varchar action
    uuid target_id
  }
  hardware_deal_post_images {
    uuid post_id PK
    varchar mime_type
    int width
    int height
    int size_bytes
    bytea content
    bigint version
  }
```

## 15. recommendation_db

**TASK 1–2 gerçek şeması — V11/V12 (2026-11-14):** Analitik bağımsız teknik tablodur;
kişisel geçmişte user_id/game_id servisler arası REF, run/item/feedback ilişkileri yerel FK'dır.

```mermaid
erDiagram
  recommendation_runs ||--o{ recommendation_items : "run_id CASCADE"
  recommendation_items ||--o| recommendation_feedback : "item_id UNIQUE CASCADE"
  recommendation_runs {
    uuid id PK
    uuid user_id "REF Auth"
    varchar algorithm_version
    varchar genre
    varchar platform
    int result_limit
    timestamptz created_at
    timestamptz expires_at
    bigint version
  }
  recommendation_items {
    uuid id PK
    uuid run_id FK
    uuid game_id "REF Game"
    int score
    int rank
    string matched_genres "varchar64 array, 0..10; katalog önerisinde boş"
    bigint version
  }
  recommendation_feedback {
    uuid id PK
    uuid item_id FK,UK
    varchar feedback "LIKE veya NOT_INTERESTED"
    timestamptz updated_at
    bigint version
  }
  recommendation_observations {
    uuid id PK "sunucunun runId değeri"
    varchar algorithm_version
    timestamptz occurred_at "indeks; 30 gün saklama"
    varchar outcome "GENERATED veya EMPTY veya UNAVAILABLE"
    int candidate_count "0..500"
    int result_count "0..50 ve aday sayısından küçük/eşit"
    int total_score
    bigint version
  }
```

**Aşağıdaki eski hedef diyagramı ÖNERİ'dir; V12'nin uygulanmış kolonları yukarıdadır:**

```mermaid
erDiagram
  recommendation_runs ||--o{ recommendation_items : produces
  recommendation_items ||--o{ recommendation_feedback : receives

  user_taste_profiles {
    uuid user_id PK "REF"
    jsonb genre_weights
  }
  user_hardware_snapshots {
    uuid user_id PK "REF"
    uuid profile_id PK "REF hardware"
    int cpu_score
    int gpu_score
  }
  game_requirement_snapshots {
    uuid game_id PK "REF"
    int min_gpu_score
    int rec_gpu_score
  }
  recommendation_runs {
    uuid id PK
    uuid user_id "REF"
    varchar type
    varchar algorithm
    varchar algorithm_version
  }
  recommendation_items {
    uuid id PK
    uuid run_id FK
    varchar target_type
    uuid target_id "REF"
    numeric score
    jsonb reasons
    numeric estimated_fps
  }
  recommendation_feedback {
    uuid id PK
    uuid item_id FK
    uuid user_id "REF"
    varchar feedback
  }
  assistant_rules {
    uuid id PK
    varchar topic
    varchar rule_key
    jsonb conditions
  }
  recommendation_metrics_daily {
    date date PK
    varchar type PK
    int impressions
  }
```

## 16. performance_db

> Cihaz kimliği, eşleştirme kodu, cihaz token'ı ve iptal `auth_db`'dedir (AUTH-17). Performance yalnız cihaz **referansını** (`device_links.auth_device_id`, FK yok) tutar.
> V21 ile kurulan tablolar: `sync_consents`, `device_links`, `sync_batches`, `performance_write_limits`, `performance_account_erasure_fences`. V22 (Faz 2) ile `performance_sessions` ve `performance_reports` eklendi. V24 (REC-09) ile `performance_sessions` değiştirilemez ölçüm bağlamı (`measurement_context_id`, `hardware_profile_version`, `measurement_resolution`, `measurement_graphics_preset`, `measurement_rendering_mode`) ve `performance_samples.measurement_context_id` aldı; `sync_batches.schema_version` 3'ü kabul eder. V23 (Faz 3) ile `performance_samples` eklendi; `performance_sessions.sample_count` ve `sync_batches.session_id/stored_count/duplicate_count` sütunları geldi.
> `performance_sessions.user_id`, `game_id` ve `hardware_profile_id` başka servis/hesap kimlikleridir (REF, FK yok). `device_links → performance_sessions` ilişkisi `ON DELETE RESTRICT`, `performance_sessions → performance_reports` ilişkisi `ON DELETE CASCADE`'dir.

```mermaid
erDiagram
  device_links ||--o{ sync_batches : receives
  device_links ||--o{ performance_sessions : "records (RESTRICT)"
  performance_sessions ||--o{ performance_samples : "contains (CASCADE)"
  device_links ||--o{ performance_samples : "reported by (RESTRICT)"
  performance_sessions ||--o| performance_reports : "summarizes (CASCADE)"

  sync_consents {
    uuid user_id PK "REF"
    varchar status "GRANTED|REVOKED"
    timestamptz granted_at
    timestamptz revoked_at
  }
  device_links {
    uuid id PK
    uuid auth_device_id UK "REF auth_db"
    uuid user_id "REF"
    varchar label
    varchar status "ACTIVE|DISABLED"
    timestamptz last_sync_at
  }
  sync_batches {
    uuid id PK
    uuid device_link_id FK
    uuid user_id "REF"
    uuid idempotency_key "UK(device_link_id, key)"
    varchar request_hash "SHA-256 hex"
    int schema_version "1|2"
    int sample_count
    uuid session_id "REF, v2'de dolu (FK yok)"
    int stored_count
    int duplicate_count
    timestamptz expires_at
  }
  performance_write_limits {
    varchar bucket_key PK
    timestamptz window_start PK
    int hits
  }
  performance_account_erasure_fences {
    varchar account_hash PK "SHA-256 hex"
    timestamptz expires_at
  }
  performance_sessions {
    uuid id PK
    uuid user_id "REF, UK kısmi (ACTIVE)"
    uuid device_link_id FK "nullable, RESTRICT"
    uuid game_id "REF game_db"
    varchar game_title "gösterim kopyası"
    uuid hardware_profile_id "REF hardware_db, nullable"
    varchar source "MANUAL (Faz 2)"
    varchar status "ACTIVE|COMPLETED|ABANDONED"
    timestamptz started_at
    timestamptz ended_at
    int sample_count "0..100000, sayaç"
    bigint version
  }
  performance_samples {
    uuid id PK
    uuid session_id FK "CASCADE; UK(session_id, metric, captured_at)"
    uuid user_id "REF"
    uuid device_link_id FK "RESTRICT"
    uuid batch_id "sync_batches.id (FK yok, makbuz 24 sa sonra silinir)"
    varchar metric "10 metrik (CHECK)"
    double value "metriğe özgü CHECK"
    timestamptz captured_at
    timestamptz received_at
    varchar source "DEVICE"
  }
  performance_reports {
    uuid id PK
    uuid session_id FK,UK "CASCADE"
    uuid user_id "REF"
    varchar resolution "WIDTHxHEIGHT"
    varchar graphics_preset "LOW|MEDIUM|HIGH|ULTRA|CUSTOM"
    double avg_fps "nullable"
    double p1_low_fps "nullable"
    double max_cpu_temp_c "nullable"
    double max_gpu_temp_c "nullable"
    double avg_cpu_usage_percent "nullable"
    double avg_gpu_usage_percent "nullable"
    varchar notes
    varchar source "MANUAL"
    bigint version
  }
```

## 17. admin_db

```mermaid
erDiagram
  moderation_cases ||--o{ moderation_actions : resolves

  moderation_cases {
    uuid id PK
    varchar source_service "community-service|content-service (V164)"
    varchar target_type "POST|COMMENT|NEWS|NEWS_COMMENT"
    uuid target_id "REF"
    uuid context_id "REF, haber yorumu vakasında haber (V164)"
    varchar status
    uuid assigned_to "REF"
  }
  moderation_actions {
    uuid id PK
    uuid case_id FK
    uuid actor_id "REF"
    varchar action
    varchar reason
    varchar apply_status
  }
  user_sanctions {
    uuid id PK
    uuid user_id "REF"
    varchar type "SUSPEND|BAN"
    timestamptz ends_at
  }
  admin_permissions {
    uuid id PK
    uuid admin_user_id "REF"
    varchar permission
  }
  platform_stats_daily {
    date date PK
    int new_users
  }
```

## 18. notification_db

```mermaid
erDiagram
  announcements ||--o{ announcement_reads : "read by"

  notifications {
    uuid id PK
    uuid user_id "REF"
    varchar type
    uuid source_event_id "UK(user_id, source_event_id)"
    timestamptz read_at
  }
  notification_preferences {
    uuid user_id PK "REF"
    varchar type PK
    varchar channel PK
    boolean enabled
  }
  announcements {
    uuid id PK
    varchar audience
    timestamptz published_at
  }
  announcement_reads {
    uuid announcement_id PK,FK
    uuid user_id PK "REF"
  }
```
