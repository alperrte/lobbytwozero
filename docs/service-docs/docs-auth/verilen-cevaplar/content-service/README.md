# CONTENT-SERVICE — AUTH'A VERİLEN CEVAPLAR

**Sahip:** Nisa · **Branch:** `feature/content-service` · **Güncelleme:** 2026-11-29

---

## DURUM (AUTH AÇISINDAN)

| Konu | Durum |
|---|---|
| Servisin durumu | İçerik, yayın, moderasyon alıcısı ve hesap silme ucu uygulandı (hesap silme çalışma kopyasında; `main`'de değil) |
| Kullanıcı token doğrulaması (JWT) | Var (JWKS, RS256, `at+jwt`, `aud=ltz-api`). Gerçek Auth ile yalıtılmış ortamda doğrulandı (2026-11-29) |
| Hesap silme ucu (`DELETE /internal/v1/accounts/{accountId}`) | Uygulandı. Gerçek Auth silme akışında `content` görevi `CONFIRMED` (yalıtılmış ortam, 2026-11-29). Dağıtılmış dev doğrulaması bekliyor |

## BU BRANCH İÇİN AUTH'TAN GELEN TALEP VE CEVAPLAR

- **Cevap (2026-11-05 bilgilendirmesi ve 2026-11-18 hatırlatması):** silme ucu yazıldı (yukarıdaki tablo). Saklama istisnası: silinen hesap başkasının içeriğinde yönetici/moderatörse yalnız aktör referansı nil UUID yapılır, karar ve gerekçe korunur; **Auth sahibinin teyidi bekleniyor** ([req-03](../../../docs-content/auth-service/talep/req-03.md)).
- **Açık talep (Content → Auth, Kerem):** [req-03](../../../docs-content/auth-service/talep/req-03.md) (anonimleştirme teyidi, ortak dev silme doğrulaması, `AUTH_EVENT_TARGETS` teyidi). User için ayrıca [user req-01](../../../docs-content/user-service/talep/req-01.md).
- **2026-11-30 eki (req-03 §1B):** resmî duyuruların anonim saklanması için teyit istendi; teyit gelene kadar content bu davranışı açmaz. Özet: [Kerem talep indeksi](../../../docs-content/KEREM-TALEP-INDEKSI.md).
- **Ortak servis aşamasına ertelenenler:** [req-01](../../../docs-content/auth-service/talep/req-01.md) (`admin-service → content-service` `events:ingest`), [req-02](../../../docs-content/auth-service/talep/req-02.md) (`content-service → notification-service` `events:ingest`). Content talepleri bu klasörde değil, content belge kökünde tutulur.

## BİLMEN GEREKENLER

- Kullanıcı token'ını nasıl doğrulayacağın: `docs/AUTH_SERVICE_ENTEGRASYON_REHBERI.md`
- Servisler arası sözleşmeler ve servis token kuralları: `docs/service-docs/docs-auth/servis-sozlesmeleri.md`
- Hesap silme ucunu nasıl yazacağın: `docs/service-docs/docs-auth/d4-ekip-notlari/01_ORTAK_SILME_UCU_UYGULAMA_REHBERI.md`
- Açık güvenlik borçları ve gecikmeler: `docs/service-docs/docs-auth/acik-guvenlik-borclari.md`
- Token ömrü artık 60 saniye. Banlanan ya da çıkış yapan kullanıcı en fazla 90 saniye (60 + 30 tolerans) görünür. Ek bir şey yapman gerekmiyor
- Auth kaynağını derleyen testin varsa (ProductionAuthSupport gibi) `docs/service-docs/docs-auth/README.md` içindeki "Başkalarının bağlı olduğu Auth imzaları" bölümüne bak

Auth'un genel kuralı: talep ya da soru bu klasöre `talep-NN-...md` olarak yazılır. Content'in talepleri yukarıdaki yollardadır.

> **Yeni (2026-11-05):** [bilgilendirme-2026-11-05.md](bilgilendirme-2026-11-05.md) — Auth değişiklikleri ve bu servisten beklenenler. Durum: AÇIK
