# LTZ-KER-MAIL-02 — Hesap E-postaları ve TR/EN Şablonlar

Sorumlu: Kerem. Görevler: MAIL-01, 02, 03, 04, 05, 08, 09. Durum: **KOD + TEST TAMAM** (2026-10-31), `WELCOME` ve `SUSPICIOUS_LOGIN` hariç. Ön koşul: MAIL-01 fazı (kuyruk/SMTP) tamam.

## Gerçekleşen durum (2026-10-31)

- Şablon türleri (V82 seed, her biri TR + EN, `MailType`): `EMAIL_VERIFICATION`, `PASSWORD_RESET_LINK`, `ACCOUNT_DELETION_CONFIRMATION`, `PASSWORD_CHANGED`, `PASSWORD_RESET_COMPLETED`, `EMAIL_CHANGED`, `ACCOUNT_SUSPENDED`, `ACCOUNT_BANNED`, `ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED` (kodda: `SecurityNotificationType` → `MailType` eşlemesi). Aşağıdaki tablodaki ad farkları: kod `EMAIL_VERIFICATION` doğrulama + e-posta değişikliği kodunu birlikte karşılar; `PASSWORD_RESET` → `PASSWORD_RESET_LINK`, `ACCOUNT_DELETION` → `ACCOUNT_DELETION_CONFIRMATION`.
- **Güncelleme:** bu fazda yoktu; `WELCOME` ve `SUSPICIOUS_LOGIN` sonradan eklendi ve Auth tetikliyor (bkz. [MAIL-04](LTZ-KER-MAIL-04.md)).
- Render: `layout.html` + `ltz-logo.png` (CID gömülü), HTML-escape, başlıkta CRLF temizliği, iki dilli (TR+EN) varsayılan, bağlantı host allowlist (`LinkPolicy`). `TemplateRendererTest` (6) + `MailDispatchServiceTest` içinde iki dilli/tek dilli gönderim.
- **Yapıldı (2026-10-31):** Mailpit ile uçtan uca deneme (doğrulama kodu, TR+EN iki dilli); Auth adaptörü yazıldı, `docs-auth/verilen-cevaplar/mail-service/README.md` güncellendi. **Yapılmadı:** logonun gözle kontrolü. (4 e-posta akışı ve silme ucu Compose'ta uçtan uca doğrulandı.)

## Kapsam

| Görev | Şablon kodu | İçerik değişkeni | Not |
| --- | --- | --- | --- |
| MAIL-01 | `EMAIL_VERIFICATION` (e-posta değişikliği kodu da bunu kullanır) | `code` (6 hane), `validitySeconds` | Kod Auth'ta üretilir; Mail yalnız iletir, düz kalıcı tutmaz |
| MAIL-02 | `PASSWORD_RESET_LINK`, `ACCOUNT_DELETION_CONFIRMATION` | `link`, `validitySeconds` | Bağlantı frontend adresini Auth üretir; Mail host/allowlist doğrulaması yapar (açık yönlendirme/`javascript:` yok) |
| MAIL-03 | `PASSWORD_CHANGED`, `PASSWORD_RESET_COMPLETED`, `EMAIL_CHANGED` (eski adrese), `SUSPICIOUS_LOGIN` | `occurredAt` | İçerikte parola/token/bağlantı yok; şüpheli giriş tetikleyicisi sonradan eklendi (`KnownDeviceService`) |
| MAIL-04 | `ACCOUNT_SUSPENDED`, `ACCOUNT_BANNED`, `ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED` | `occurredAt` | Gerekçe metni taşınmaz (kişisel/UGC riski) — onay sorusu |
| MAIL-05 | `WELCOME` | — | Tetik: Auth, hesap ACTIVE olunca |
| MAIL-08 | tümü | — | Responsive HTML (tablo tabanlı, inline CSS, 600 px), düz metin alternatifi, LTZ logosu (dosya/URL repoda aranacak; uzak görsel yerine barındırılan HTTPS URL ya da CID — K karar), koyu mod uyumlu |
| MAIL-09 | tümü | `locale` | `tr`/`en`; eksik çeviri = başlangıçta başarısızlık (test); bilinmeyen locale → `tr` |

## İş kırılımı
1. V82 seed: `mail_templates` (code × locale × version, `active`) — SQL içinde HTML kaçışsız sabit metin; değişken yer tutucular allowlist.
2. `TemplateRenderer` (HTML-escape zorunlu, değişken şeması şablona bağlı, fazla/eksik değişken hata), `SubjectLine` (başlık enjeksiyonu: satır sonu temizliği).
3. Tür başına doğrulayıcı (`type` ↔ zorunlu değişkenler ↔ çağıran `sub`).
4. ~~Auth adaptörü ve Mailpit denemesi~~ yapıldı (2026-10-31); 4 akışın tamamı uçtan uca doğrulandı.
5. Testler: her tür × TR/EN render snapshot'ı, escape (XSS yük dizileri), başlık enjeksiyonu, eksik değişken, locale geri dönüşü, sır sızıntısı yok, link allowlist.
