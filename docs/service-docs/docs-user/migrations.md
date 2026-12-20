# User Service migration açıklamaları

Konum: `backend/services/user-service/src/main/resources/db/migration/`. Numara aralığı: V71–V80; sıradaki boş numara **V79**.

Açıklamalar SQL dosyalarına değil buraya yazılır: uygulanmış bir migration'da yorum değiştirmek bile Flyway checksum'ını bozar ve
servis açılmaz. Yeni migration eklendiğinde bu belgeye de satırı eklenir.

## Özet

| Sürüm | Dosya | Ne yapar |
| --- | --- | --- |
| V71 | `create_user_profile_tables` | Profil, profil görseli ve olay tekilleştirme (inbox) tablolarını kurar |
| V72 | `create_privacy_and_social_projection` | Arama kolonu ve indeksleri, gizlilik ayarları, arkadaşlık/engel yansıması ve profil sayaçları |
| V73 | `create_user_preferences` | Dil, tema ve arayüz tercihleri |
| V74 | `create_linked_accounts` | Bağlı dış hesaplar (yalnız Steam) |
| V75 | `add_user_profile_member_since` | Üyelik tarihi kolonu |
| V76 | `create_user_consents` | Öneri rızası |
| V77 | `create_erased_accounts` | Verisi silinen hesapların kimlik izi |
| V78 | `allow_five_player_types` | Profil başına oyuncu türü sınırını 2'den 5'e çıkarır |

`user_id` her tabloda Auth hesabının kimliğidir (başka servise REF, FK değil). Parola, e-posta ve token bu serviste tutulmaz.

## Güncel tablolar

### `user_profiles` — oyuncu profili (V71, V72, V75, V78)

| Kolon | Anlamı |
| --- | --- |
| `user_id` | Hesap kimliği (birincil anahtar) |
| `username_snapshot` | Kullanıcı adının Auth olayından gelen kopyası; olay gelene kadar boş |
| `username_normalized` | Küçük harfli kopya; benzersiz, arama ve ada göre profil okuma için |
| `display_name` | Görünen ad (yeni girişte uygulama 15 karaktere sınırlar; kolon 32) |
| `display_name_normalized` | Aramada kullanılan küçük harfli, Türkçe i katlamalı kopya |
| `bio` | Biyografi |
| `player_types` | Oyuncu türleri, en çok 5 |
| `favorite_genres`, `favorite_platforms` | Favori tür ve platform kodları, en çok 10'ar |
| `country` | İki harfli ülke kodu |
| `account_status` | Auth'taki hesap durumunun kopyası |
| `status_changed_at` | Son durum olayının zamanı; geç gelen eski olay yeni durumu ezmesin diye |
| `onboarding_completed_at` | İlk kurulumun tamamlandığı an; boşsa tamamlanmamış |
| `member_since` | Kayıt olayındaki zaman; boşsa API `created_at` döner |
| `created_at`, `updated_at`, `version` | Kayıt zamanları ve iyimser kilit sürümü |

### `user_media` — profil görselleri (V71)

Dosya diskte, burada yalnız üst veri durur. Profil silinince satırlar da silinir.

| Kolon | Anlamı |
| --- | --- |
| `id`, `user_id` | Görsel ve sahibinin kimliği |
| `kind` | `AVATAR` ya da `COVER` |
| `storage_key` | Diskteki dosya adının kökü (benzersiz) |
| `content_type`, `byte_size`, `width`, `height`, `frame_count` | Saklanan dosyanın türü, boyutu, ölçüleri ve kare sayısı |
| `status` | `CURRENT` ya da `PENDING_DELETE`; kullanıcı başına her türde tek `CURRENT` |
| `created_at` | Yükleme zamanı (yükleme sınırı ve temizlik buna bakar) |

### `inbox_events` — olay tekilleştirme (V71)

İşlenen olayların kimliği tutulur; aynı olay ikinci kez uygulanmaz. Yük ve hesap kimliği saklanmaz. Eski kayıtlar zamanlanmış
temizleyiciyle silinir.

| Kolon | Anlamı |
| --- | --- |
| `event_id` | Olayın kimliği (birincil anahtar) |
| `event_type`, `producer` | Olayın türü ve gönderen servis |
| `processed_at` | İşlenme zamanı |

### `privacy_settings` — gizlilik ayarları (V72)

Satır yoksa uygulama varsayılanları geçerlidir.

| Kolon | Anlamı |
| --- | --- |
| `user_id` | Profil sahibi |
| `friends_visibility`, `library_visibility`, `hardware_visibility`, `performance_visibility` | `PUBLIC`, `FRIENDS`, `PRIVATE` |
| `guest_profile_access` | Misafirin gördüğü kapsam: `BASIC` ya da `DETAILED` |
| `updated_at`, `version` | Son değişiklik ve iyimser kilit sürümü |

### `social_friendships` ve `social_blocks` — Social yansıması (V72)

social-service olaylarından gelen son durum. Kaldırılan ilişki silinmez, `active=false` kalır; böylece sırası bozuk eski bir
olay yeni durumu ezemez.

| Kolon | Anlamı |
| --- | --- |
| `user_low_id`, `user_high_id` | Arkadaşlığın iki tarafı (social-service'in sırasıyla) |
| `blocker_id`, `blocked_id` | Engelleyen ve engellenen; kısıtlama iki yönde uygulanır |
| `active` | İlişki şu an geçerli mi |
| `changed_at` | Durumu belirleyen son olayın zamanı |

### `profile_counters` — profil özetleri (V72)

Library ve Review olaylarından gelen mutlak sayılar. Boş değer "henüz veri gelmedi" demektir. Profil yokken de oluşabilir;
hesap silmede ayrıca silinir.

| Kolon | Anlamı |
| --- | --- |
| `library_collection_count`, `library_completed_count`, `library_favorite_count` | Koleksiyon, bitirilen ve favori sayıları |
| `library_changed_at` | Son kütüphane olayının zamanı |
| `review_count`, `review_changed_at` | İnceleme sayısı ve son olayın zamanı |

### `user_preferences` — tercihler (V73)

| Kolon | Anlamı |
| --- | --- |
| `user_id` | Profil sahibi |
| `locale` | `tr` ya da `en` |
| `theme` | `LIGHT`, `DARK`, `SYSTEM` |
| `reduced_motion`, `compact_layout` | Azaltılmış hareket ve sıkışık yerleşim |
| `updated_at`, `version` | Son değişiklik ve iyimser kilit sürümü |

### `linked_accounts` — bağlı dış hesaplar (V74)

Bağlama ve kaldırma Auth'ta yapılır; burada Auth olaylarının son durumu tutulur.

| Kolon | Anlamı |
| --- | --- |
| `id`, `user_id` | Kayıt ve sahibinin kimliği |
| `provider` | Yalnız `STEAM` |
| `external_id` | 17 haneli Steam kimliği; bağlantı kaldırılınca boşaltılır |
| `active` | Bağlantı geçerli mi (`external_id` dolu olmasıyla aynı) |
| `show_on_profile`, `consent_at` | Açık profilde gösterim izni ve verildiği an |
| `linked_at`, `changed_at` | Bağlanma zamanı ve son olayın zamanı |
| `version` | İyimser kilit sürümü |

### `user_consents` — rızalar (V76)

Satır yoksa rıza yoktur. Geri çekilen rıza silinmez, `false` olarak kalır. Görünürlük ayarlarından bağımsızdır.

| Kolon | Anlamı |
| --- | --- |
| `user_id` | Rızayı veren |
| `recommendation_granted` | Kişiselleştirilmiş öneri için veri işleme izni |
| `recommendation_changed_at` | Son kararın zamanı |
| `updated_at`, `version` | Son değişiklik ve iyimser kilit sürümü |

### `erased_accounts` — silinen hesapların izi (V77)

Gecikmiş bir olay ya da süresi dolmamış bir token, silinen hesabın profilini yeniden açamasın diye tutulur.

| Kolon | Anlamı |
| --- | --- |
| `user_id` | Silinen hesabın kimliği |
| `erased_at` | Silinme zamanı |
