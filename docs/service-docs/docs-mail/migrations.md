# Mail Service migration açıklamaları

Konum: `backend/services/mail-service/src/main/resources/db/migration/`. Numara aralığı: V81–V90; sıradaki boş numara **V90**.

Açıklamalar SQL dosyalarına değil buraya yazılır: uygulanmış bir migration'da yorum değiştirmek bile Flyway checksum'ını bozar ve
servis açılmaz. Yeni migration eklendiğinde bu belgeye de satırı eklenir.

## Özet

| Sürüm | Dosya | Ne yapar |
| --- | --- | --- |
| V81 | `create_mail_tables` | Gönderim kuyruğu, deneme geçmişi ve (sonradan kaldırılan) şablon tablosunu kurar |
| V82 | `seed_account_mail_templates` | İlk 10 hesap e-postasının TR/EN şablonlarını ekler |
| V83 | `add_account_takeover_notification_types` | 4 güvenlik bildirimi türü ve şablonları |
| V84 | `redesign_mail_templates_dark` | Koyu temalı şablonları sürüm 2 olarak ekler, sürüm 1'i pasife alır |
| V85 | `add_welcome_mail_type` | `WELCOME` türü ve şablonu |
| V86 | `drop_mail_templates_table` | Şablon tablosunu kaldırır; şablonlar artık dosyadır |
| V87 | `add_platform_notice` | Diğer servislerin duyuru maili için `NOTICE` türü ve `caller` kolonu |
| V88 | `add_deletion_cancelled_and_suspicious_login_types` | `ACCOUNT_DELETION_CANCELLED` ve `SUSPICIOUS_LOGIN` türleri |
| V89 | `create_erased_accounts` | Verisi silinen hesapların kimlik izini tutar |

## Güncel tablolar

### `mail_messages` — gönderim kuyruğu (V81, V87)

Her satır bir e-postadır. İstek buraya yazılır, arka plandaki işleyici SMTP ile gönderir.

| Kolon | Anlamı |
| --- | --- |
| `id` | Kayıt kimliği |
| `idempotency_key` | Aynı isteğin iki kez kuyruğa girmesini engeller (benzersiz) |
| `request_hash` | İsteğin özeti; aynı anahtar farklı içerikle gelirse çakışma anlaşılır |
| `type` | E-posta türü (`MailType`) |
| `recipient_user_id` | Alıcı hesabın kimliği (başka servise REF, FK değil) |
| `recipient_email` | Tam adres; yalnız gönderim bekleyen kayıtta durur |
| `recipient_masked` | Maskeli adres; gönderimden sonra da kalır |
| `locale` | `tr` ya da `en` (boş olabilir) |
| `payload_encrypted` | Kod, bağlantı gibi şablon verisi (şifreli); yalnız bekleyen kayıtta durur |
| `payload_key_version` | Şifrelemede kullanılan anahtar sürümü |
| `status` | `PENDING`, `PROCESSING`, `SENT`, `FAILED` |
| `attempts`, `next_attempt_at` | Deneme sayısı ve sıradaki denemenin zamanı |
| `lease_until` | İşleyicinin kaydı sahiplendiği sürenin sonu |
| `expires_at` | Bu andan sonra gönderilmez |
| `last_error_code` | Son hatanın sabit kodu |
| `created_at`, `updated_at`, `sent_at` | Zaman damgaları (UTC) |
| `version` | İyimser kilit (aynı satırın üzerine yazmayı engeller) |
| `caller` | Duyuruyu isteyen servis; boşsa istek Auth'tan gelmiştir (V87) |

Önemli kural (`ck_mail_messages_sensitive_data`, V81'de kuruldu, V87'de genişletildi):

- `PENDING`/`PROCESSING` satırda şifreli veri bulunur; ayrıca ya adres ya da `caller` doludur.
- `SENT`/`FAILED` satırda adres de şifreli veri de boştur. Gönderimden sonra veritabanında yalnız maskeli adres kalır.
- `ck_mail_messages_sent_at`: `sent_at` yalnız ve her zaman `SENT` satırda doludur.

İndeksler:

| İndeks | Ne için |
| --- | --- |
| `ix_mail_messages_status_next_attempt` | Gönderilmeyi bekleyen kayıtları bulmak |
| `ix_mail_messages_processing_lease` | Süresi dolan sahiplenmeleri geri almak |
| `ix_mail_messages_recipient_user_id` | Hesap verisi silme |
| `ix_mail_messages_terminal_updated` | Eski `SENT`/`FAILED` kayıtların saklama temizliği |
| `ix_mail_messages_caller_rate` | Duyuru hız sınırı sayımı (V87) |

### `mail_delivery_attempts` — deneme geçmişi (V81)

Her gönderim denemesi için bir satır: deneme numarası, zaman, sonuç (`SENT`, `TRANSIENT_FAILURE`, `PERMANENT_FAILURE`, `EXPIRED`),
SMTP kodu, hata kodu ve süre. Kayıt silinince denemeleri de silinir (`ON DELETE CASCADE`).

### `erased_accounts` — silinen hesap izi (V89)

`user_id` ve `erased_at`. Verisi silinmiş bir hesap için sonradan gelen bilgilendirme isteğinin kuyruğa yazılmasını engeller.
Kişisel veri tutmaz.

## Dikkat edilecekler

- `type` kolonunda `CHECK` kısıtı vardır: `MailType`'a yeni tür eklenirse kısıtı yeniden oluşturan bir migration da gerekir
  (V83, V85, V87, V88 böyle yapar).
- Şablonlar V86'dan beri `src/main/resources/mail/templates/<TÜR>.<dil>.mail` dosyalarıdır; bkz. [sablon-rehberi.md](sablon-rehberi.md).
