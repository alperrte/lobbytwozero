# Auth Talebi 03 — Hesap silme: saklama teyitleri, ortak dev doğrulaması ve ortam ayarı

> Tarih: 2026-11-29, güncelleme 2026-11-30 · Gönderen: Nisa (content-service) → `auth-service` (**Kerem**)
> Durum: **AÇIK.** Auth'ta kod değişikliği istenmiyor; iki saklama teyidi, bir ortak doğrulama ve bir ortam ayarı teyidi isteniyor. **§1B teyit edilmeden content'in onaylı silme politikasını değiştiren davranışı açılmayacak.**
> Gereksinim: **CONT-19**, **AUTH-16**; `docs/service-docs/docs-auth/d4-ekip-notlari/01_ORTAK_SILME_UCU_UYGULAMA_REHBERI.md` §3 ve §6.
> Bu talep, req-01 §7'de bilgi olarak yazılan teyit isteğinin yerine geçer. Admin/Notification'a bağlı izinler req-01 ve req-02'dedir ve ortak servis aşamasına ertelenmiştir.

## İhtiyaç ve gerekçe

**İhtiyaç:** (a) başkasının içeriğindeki moderasyon kaydının ve yönetici denetim kaydının anonim saklanmasına, ayrıca resmî duyuruların anonim saklanmasına Auth sahibinin onayı; (b) dağıtılmış ortak dev ortamında `content` silme görevinin birlikte doğrulanması; (c) olay hedefi ayarının teyidi.
**Gerekçe:** silme rehberi saklama istisnasının Auth sahibiyle birlikte kararlaştırılmasını (§3) ve servisin “bitti” sayılması için dev'de birlikte doğrulamayı (§6.5) ister.

## 1A. Moderasyon ve denetim kaydı istisnası (teyit)

Silinen hesabın **yazdığı** her şey kalıcı silinir (taslak, yayımlanmış, kaldırılmış, silme işaretli içerik; çeviri, görsel, kategori bağı, kaynak ve o içeriklerin moderasyon kayıtları).

Silinen hesap **başkasının** içeriğinde yönetici ya da moderatör olarak geçiyorsa:

| Alan | İşlem |
| --- | --- |
| `contents.featured_by`, `contents.removed_by`, `content_moderation_actions.actor_id` | nil UUID (`00000000-0000-0000-0000-000000000000`) |
| `content_moderation_actions`: `action`, `actor_role`, `source`, `created_at`, `report_id`, `event_id`, `reason` | Korunur |
| `contents.removed_reason`, `removed_at` | Korunur |

Gerekçe: kaldırma kararı, içeriği kaldırılan **diğer** kullanıcıya ait kaydın parçasıdır ve CONT-10 gerekçenin ve zamanın kaydını ister. `reason`, moderatörün yazdığı serbest metindir; content bunu kişisel veri için taramaz.

**Denetim kaydı (2026-11-30, V109):** yöneticinin resmî duyuru, kampanya ve öne çıkarma işlemleri `audit_logs`'a yazılır (NFR-SEC-06). Satırda yalnız aktör kimliği, işlem, içerik kimliği ve türü ile zaman vardır; metin ve kişisel veri yoktur. Silinen hesabın `actor_id` değeri nil UUID olur; satır silinmez ve veritabanı başka hiçbir değişikliğe izin vermez. Rehber §3'ün örnek verdiği “append-only denetim kaydı, aktör REF'i anonimleşir” durumudur. Bu iki saklama **bugün koddadır** (aktör anonimleştirmesi olmadan silme kişi referansı bırakırdı).

**Sorulan:** bu istisna kabul mü? Kabul değilse moderasyon `reason` alanında ya da denetim kaydında ne yapılmalı?

## 1B. Resmî duyuruların anonim saklanması (politika değişikliği — teyit olmadan açılmayacak)

**Bugünkü davranış (açık olan):** silinen hesabın yazdığı resmî duyurular da kalıcı silinir (`LTZ-NIS-CONT-AUTH-01`).

**İstenen değişiklik (content karar 3):** silinen hesabın yazdığı resmî duyurulardan

| Satır | İşlem |
| --- | --- |
| Yayımlanmış ve moderatörce kaldırılmış (silme işaretsiz) | **Saklanır**; `author_id` nil UUID olur. Başlık, metin, çeviri, görsel, kategori, kaynak ve moderasyon kaydı korunur |
| Taslak ve silme işaretli | Kalıcı silinir |
| Duyuru olmayan bütün içerik | Kalıcı silinir (değişmez) |

**Gerekçe:** resmî duyuru kişisel paylaşım değil, platformun kurumsal metnidir; bir yöneticinin ayrılması duyuruları yok etmemelidir. Saklanan duyuruyu diğer yöneticiler yönetir. **Dikkat:** metin yöneticinin yazdığı serbest metindir ve görsel yüklemiş olabilir; content bunları kişisel veri için taramaz.

**Not (Auth davranışı):** `ADMIN` rolündeki hesap silinemediği için (`ADMIN_DELETION_FORBIDDEN`) bu durum yalnız rolü kaldırılmış eski yöneticide oluşur.

**Content tarafının hazırlığı:** kod yazıldı ve `ltz.content.erasure.retain-official-announcements=false` ile **kapalı**. Açık davranış otomatik testte sınandı (`AnnouncementRetentionHttpIntegrationTest`: iki yöneticinin aynı metinli duyurusu dahil). Dağıtımda ENV eklenmedi.

**Sorulan:** bu saklama kabul mü? Kabul ise koşul (ör. görsellerin silinmesi) var mı? Ret ise ayar kapalı kalır.

## 2. Ortak dev ortamında doğrulama

**Content tarafının hazırlığı (2026-11-30 notu: eski yönetici silmesi de destek talebi akışıyla yalıtılmış ortamda `CONFIRMED` oldu):** `DELETE /internal/v1/accounts/{accountId}` yazıldı ve testlidir (`docs/api.md` → CONTENT → Hesap Verisi Silme). İki ayrı yalıtılmış gerçek servis denemesinde gerçek Auth koordinatörü `content` görevini `CONFIRMED` yaptı (`PT0S` ve 45 sn bekleme süresi). **Kod henüz commit edilmedi ve `main`'de yok.**

**Ön koşullar:** content dalının `main`'e girmesi ve dev'e dağıtılması (Nisa); auth, user, content, gateway ve e-posta teslim yolunun dev'de çalışması.

**Adımlar:**

1. Atılabilir bir test hesabı açılır ve bir haber yayımlanır.
2. Hesap silme istenir ve onaylanır.
3. Bekleme süresi dolar (varsayılan 14 gün). Hızlı deneme için `AUTH_DELETION_GRACE_PERIOD=PT0S` gerekir; ortak ortamda bu ayar **ortamdaki bütün silme taleplerini etkiler**, değiştirme ve geri alma kararı Auth sahibinindir.
4. Beklenen: `account_deletion_tasks` içinde `service='content'` görevi `CONFIRMED`, `last_error` boş; `content_db`'de o `author_id` ile satır yok; haber Gateway'de `404`.

Hesabın bütünüyle silinmesi diğer hedeflerin de onayını gerektirir; bu doğrulamanın konusu yalnız `content` görevidir.

## 3. Gerekli servis yapılandırması

- **content-service için yeni ENV gerekmiyor.** Compose'taki ortak çalışma ayarları `AUTH_SERVICE_URL`, `JWT_ISSUER`, `JWT_AUDIENCE` ve `GAME_SERVICE_URL` değerlerini content-service'e zaten aktarıyor. Auth'un hedef adresi `CONTENT_SERVICE_URL` ve `ltz.auth.deletion.targets` içindeki `content` mevcuttur.
- **Teyit istenen:** ortak dev ortamında `AUTH_EVENT_TARGETS` listesinde `user` bulunmalı. `docker-compose.yml` bu değeri auth-service'e varsayılanı boş olarak aktarır; boşsa User, `UserRegistered` ve `AccountStatusChanged` olaylarını alamaz: yazar profili olayla açılmaz ve **yasaklı ya da silinmeyi bekleyen yazarın adı gizlenmez** (content kararı K1/K2 buna dayanır). Yalıtılmış denemede `user` hedefiyle her iki davranış doğrulandı. Ortamdaki gerçek değer okunmadı.
- content-service Auth'un olay hedefi **değildir** ve eklenmesi istenmiyor (content `AccountStatusChanged` ile bir şey yapmaz).
- Bu talep ENV ya da Compose dosyası değiştirmedi; gizli değer istenmiyor.

## 4. Güvenlik

Silme ucu yalnız `typ=svc+jwt`, `aud=content-service`, `sub=svc:auth-service`, `scope=account:erase`, `account_id` = yol olan token'ı kabul eder; Gateway'de yoktur. Doğrulama yalnız atılabilir test hesabıyla yapılır; token, e-posta ya da hesap verisi kayıtlara yazılmaz.

## 5. Kabul kriterleri

1. §1A istisnası için yazılı kabul ya da istenen değişiklik.
   - §1B için ayrı yazılı karar: kabul (varsa koşullarıyla) ya da ret. Kabul gelince content `ltz.content.erasure.retain-official-announcements=true` yapar, `LTZ-NIS-CONT-AUTH-01` politikasını günceller ve §2 doğrulamasını eski bir yönetici hesabıyla da yapar.
2. §2 adımlarıyla dev'de `content` görevi `CONFIRMED` ve sonucun birlikte kaydedilmesi.
3. §3'teki `AUTH_EVENT_TARGETS` için “dev'de `user` var” teyidi (değer paylaşmadan).
