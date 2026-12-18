# Admin Talebi 03 — Bilgilendirme: Community moderasyonu ortak yönetim paneline Community'nin kendi uçlarıyla bağlandı

> Tarih: 2026-12-18 · Gönderen: Nisa (community-service) → `admin-service` sahibi (ortak servis, `AGENTS.md` §1)
> Durum: **UYGULANDI / GÜNCELLENDİ (2026-12-18).** Ekip kararıyla ortak servislerdeki Community entegrasyonu Nisa tarafından tamamlandı: Admin Service'e yalnız `ContentReported` alıcısı eklendi (§4). Moderasyon kararı Community'de kalır. §1–§3 ilk bilgilendirme metnidir; güncel karar §4'tedir.
> Community gereksinimleri: **COM-16**, **COM-17**.

## 1. Ne yapıldı

`admin-service` backend'i bugün boştur (uygulama sınıfı dışında uç, tablo ya da istemci yoktur). Moderasyonun beklemeden kullanılabilmesi için Review Service'in (`/api/v1/review/admin/**`) ve Auth'un (`/api/v1/auth/admin/**`) emsali izlendi:

- Community kendi yönetim uçlarını sağladı (`docs/api.md` → COMMUNITY → "Yönetim: …"):
  - `GET /api/v1/community/admin/reports` — içerik bazında gruplu rapor kuyruğu
  - `GET /api/v1/community/admin/targets/{POST|COMMENT}/{id}` — içerik (gizli olsa da), raporlar, moderasyon geçmişi
  - `POST /api/v1/community/admin/targets/{POST|COMMENT}/{id}/actions` — `HIDE | RESTORE | REMOVE | DISMISS` + zorunlu gerekçe
  - `GET /api/v1/community/admin/forums`, `POST /api/v1/community/admin/forums/{id}/actions` — forum gizle/aç
- Yetki: kullanıcı token'ı + `MODERATOR` veya `ADMIN` rolü, **Community sunucusunda** denetlenir. Yönetim panelinin gizli yolu ve 2FA zorunluluğu mevcut frontend/Auth akışından gelir; yeni yetki mekanizması eklenmedi.
- Denetim kaydı Community'nin kendi tablosundadır (`community_moderation_actions`, V185): işlemi yapan, hedef, işlem, gerekçe, zaman. Hesap silinince işlemi yapanın kimliği anonimleştirilir. Yanıtlar raporlayanın ve moderatörün kimliğini döndürmez.
- Mevcut rapor moderasyonu akışı (`ModerationService`) yeniden kullanıldı; işlem kuralları ve rapor sonuçlandırma `req-01.md`'deki `ModerationActionTaken` önerisiyle aynı anlamdadır.
- Frontend: ortak yönetim paneline (`features/admin`) yeni bir **Community** grubu eklendi: "Raporlar" (açık rapor rozeti) ve "Forumlar". Yeni bir yönetim paneli kurulmadı.

## 2. Admin Service'e etkisi

- Admin Service'te kod, migration ya da yapılandırma değişikliği **yoktur**.
- Admin Service ileride merkezi bir vaka kuyruğu kurarsa Community uçları yerinde kalabilir ya da Admin bunları tüketebilir; Community sözleşmesi geriye dönük uyumlu tutulacaktır.

## 3. Karar istenen konu

| Belge | Öneri |
| --- | --- |
| `req-01.md` (`ContentReported` alıcısı / `ModerationActionTaken` göndericisi) | **Askıya alınsın.** Panel artık Community'nin kendi uçlarıyla çalışıyor. Admin merkezi vaka yönetimi kurmaya karar verirse yeniden açılır. `ContentReported` olayı Community'de üretilmeye devam eder; relay kapalı olduğu için kimseye gönderilmez. |
| `req-02.md` (servis token'ıyla iç içerik okuma ucu) | **Gerek kalmadı.** Moderatör içeriği `GET /api/v1/community/admin/targets/...` ile kendi oturumuyla görür; yeni Auth kapsamı (`moderation:read`) istenmez. |

Admin sahibi bu öneriye itiraz ederse (ör. tüm servislerin moderasyonu tek kuyrukta toplanacaksa) `req-01.md` yeniden değerlendirilir; bu durumda Community uçları Admin'in istemcisine dönüştürülebilir.

## 4. Gerçekleşen geliştirme (2026-12-18)

Kullanıcı kararı: "Admin Service'e yalnızca Community ContentReported olaylarını kabul edecek entegrasyonu ekle… Servis token doğrulamasını ve eventId tekilleştirmesini uygula… Admin ve Community arasında çelişkili moderasyon kayıtları oluşturma."

**Admin Service** (asıl sözleşme: `docs/api.md` → ADMIN → "Olay alımı (iç uç): ContentReported"):

- `POST /internal/events` (Gateway'e kapalı). Yalnız `community-service` üreticisinden `ContentReported` v1 kabul edilir; başka tür/sürüm/üretici `422 UNSUPPORTED_EVENT`.
- Auth servis token'ı doğrulanır: `typ=svc+jwt`, RS256/JWKS, `iss`, `aud=admin-service`, `scope=events:ingest`, `sub=svc:<producer>` (zarftaki `producer` ile aynı olmalı), `jti`, ömür ≤ 60 sn. Kullanıcı token'ı ve diğer her istek reddedilir (`denyAll`).
- `eventId` tekilleştirmesi (`inbox_events`); aynı olay ikinci kez gelirse etkisiz 204.
- Yalnız **alındı kaydı** (`content_report_receipts`, migration **V161**): rapor, hedef, neden, raporlanma ve alınma zamanı. **Durum kolonu yoktur** ve kişisel alanlar (raporlayan, içerik sahibi, açıklama) saklanmaz. Böylece iki serviste çelişen moderasyon durumu oluşamaz.
- Testler: `ContentReportIngestTest` (6) + uygulama bağlamı testi; gerçek PostgreSQL ve yerel JWKS. Modül `clean verify`: Checkstyle/PMD 0.

**Community:** relay varsayılan açıldı; `ContentReported` artık Admin'e teslim edilir. Rapor durumu, moderasyon işlemleri ve denetim kaydı yine yalnız Community'dedir (`/api/v1/community/admin/**`, V185).

**Ortak yönetim paneli:** Topluluk → Forumlar bölümüne "Yeni forum" eklendi (Community'nin forum oluşturma formu yeniden kullanıldı; uç: `POST /api/v1/community/forums`, ADMIN). Raporlar ve forum gizle/aç akışları değişmedi.

**DEV uçtan uca (2026-12-18):** Gateway üzerinden açılan rapor Community outbox'ından SENT oldu; Admin'de tek alındı kaydı ve inbox satırı oluştu; rapor Community'de OPEN kaldı; oyuncu yönetim kuyruğunu açamadı (403).

**Belgelerin akıbeti:**

| Belge | Durum |
| --- | --- |
| `req-01.md` | `ContentReported` alıcısı **uygulandı** (yalnız alındı kaydı; vaka kuyruğu yok). `ModerationActionTaken` göndericisi **gerekmiyor**: karar Community yönetim uçlarıyla verilir. |
| `req-02.md` | **Gerek kalmadı** (moderatör içeriği Community yönetim uçlarıyla görür). |

**Bilinen yan durum:** Auth'un hesap silme dağıtımı Admin'i hedef listesinde tutuyorsa `DELETE /internal/v1/accounts/{id}` çağrısı önceden de başarısızdı (uç yoktu), şimdi 403 alır. Admin kişisel veri saklamadığı için silme ucu eklenmedi; hedefin Auth listesinden çıkarılması ya da Admin'e boş bir silme ucu eklenmesi Admin sahibinin kararıdır.
