# Content'ten Kerem'e — talep indeksi

> Tarih: 2026-11-30 · Gönderen: Nisa (content-service) · Alıcı: Kerem (auth-service, user-service)
> Ayrıntı ve örnekler bağlantılı req dosyalarındadır. Content kodu `feature/content-service` çalışma kopyasındadır; henüz commit edilmedi ve `main`'de yok.

## Şimdi beklenenler (5)

### K1 — Misafir için toplu açık profil kartı · **zorunlu değişiklik** (user-service)
- **İstenen:** oturumsuz ziyaretçinin en çok 50 yazarın temel kartını tek istekte alması.
- **Neden:** haber listesi misafire açık ve yazar adı misafire de gösterilecek; bugün toplu uç `401`, tekil istekler toplu okuma kuralına aykırı.
- **Bizim hazırlık:** hazır; content kodu değişmeyecek (`authorId` kartta, sayfa sınırı 50).
- **Beklenen sözleşme:** `POST /api/v1/user/profiles/batch` anonim çağrılabilsin; biçim ve görünürlük kuralları aynı.
- **Kabul:** oturumsuz `200` ve yalnız temel kart; gizli/silinmiş hesap atlanır; üye davranışı değişmez; 51 kimlik `400`; Gateway'den çerezsiz çalışır; `docs/api.md` güncellenir.
- **Ayrıntı:** [user-service/talep/req-01.md](user-service/talep/req-01.md)

### K2 — Moderasyon ve denetim kaydının anonim saklanması · **teyit** (auth-service)
- **İstenen:** silinen hesabın başkasının içeriğindeki moderasyon referanslarının ve `audit_logs.actor_id` değerinin nil UUID yapılıp kayıtların korunmasına onay.
- **Neden:** silme rehberi §3 saklama istisnasının Auth sahibiyle kararlaştırılmasını ister; CONT-10 ve NFR-SEC-06 kayıt ister.
- **Bizim hazırlık:** uygulanmış ve testli.
- **Kabul:** yazılı kabul ya da istenen değişiklik.
- **Ayrıntı:** [auth-service/talep/req-03.md](auth-service/talep/req-03.md) §1A

### K3 — Resmî duyuruların anonim saklanması · **teyit; onaylı silme politikasını değiştirir** (auth-service)
- **İstenen:** silinen (eski) yöneticinin yayımlanmış ve kaldırılmış duyurularının anonim saklanmasına karar.
- **Neden:** bir yöneticinin ayrılması platform duyurularını yok etmesin.
- **Bizim hazırlık:** kod hazır ve testli, **ayar kapalı**; bugün duyurular da siliniyor. Teyitsiz açılmayacak.
- **Kabul:** yazılı kabul (koşullarıyla) ya da ret. Kabulde content ayarı açar, politikayı günceller ve dev'de doğrular.
- **Ayrıntı:** [auth-service/talep/req-03.md](auth-service/talep/req-03.md) §1B

### K4 — `AUTH_EVENT_TARGETS` içinde `user` · **teyit** (ortam)
- **İstenen:** ortak dev ortamında listede `user` bulunduğunun teyidi (değer paylaşmadan).
- **Neden:** boşsa (Compose varsayılanı) User profili açılmaz ve yasaklı ya da silinmeyi bekleyen yazarın adı gizlenmez.
- **Bizim hazırlık:** yalıtılmış ortamda `user` hedefiyle doğrulandı. content hedef listesine eklenmesi istenmiyor.
- **Kabul:** “var” teyidi.
- **Ayrıntı:** [auth-service/talep/req-03.md](auth-service/talep/req-03.md) §3

### K5 — Ortak dev ortamında hesap silme · **ortak deneme** (auth-service)
- **İstenen:** atılabilir test hesabıyla birlikte silme; `content` görevi `CONFIRMED`.
- **Neden:** silme rehberi §6.5. Yalıtılmış ortam bunun yerine geçmez.
- **Bizim hazırlık:** uç hazır; **ön koşul bizde:** commit, `main`, dev dağıtımı (Nisa).
- **Kabul:** req-03 §2 adımlarının sonucu birlikte kaydedilir.
- **Ayrıntı:** [auth-service/talep/req-03.md](auth-service/talep/req-03.md) §2

## Şimdi işlem beklenmeyenler — ortak servis aşaması
- [auth-service/talep/req-01.md](auth-service/talep/req-01.md): `admin-service → content-service` `events:ingest`.
- [auth-service/talep/req-02.md](auth-service/talep/req-02.md): `content-service → notification-service` `events:ingest`.

content'in bugün çalışan akışları (JWT, hesap silme, oyun ve etkinlik doğrulaması) için yeni Auth izni, ENV ya da Compose değişikliği gerekmez.
