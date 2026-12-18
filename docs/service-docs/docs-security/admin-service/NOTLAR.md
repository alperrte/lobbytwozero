# admin-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **2026-12-18 — Community `ContentReported` alıcısı (Nisa, ekip kararıyla):** Servisin ilk ucu `POST /internal/events`; yalnız `community-service` → `ContentReported` v1. V161: `content_report_receipts` (durum kolonu ve kişisel veri yok) + `inbox_events`. Moderasyon kararı Community'de kalır; Admin'de çelişen durum kaydı oluşmaz.
- **Güvenlik:** `SecurityConfig` yalnız health'i açar, `POST /internal/events` için `SCOPE_events:ingest` ister, diğer her istek `denyAll` (403). `JwtConfig` yalnız servis token'ı kabul eder: `typ=svc+jwt`, issuer, `aud=admin-service`, `sub` `svc:` önekli, `jti` zorunlu, ömür ≤ 60 sn, 30 sn saat kayması. `sub` zarftaki `producer` ile eşleşmezse 422. Yeni ENV yok: `AUTH_SERVICE_URL` ve `JWT_ISSUER` compose'daki ortak çalışma anchor'ından gelir.
- **Hesap silme:** Auth'un silme dağıtımı Admin'i hedefliyorsa `DELETE /internal/v1/accounts/{id}` önceden de başarısızdı (uç yoktu), şimdi 403 alır. Admin kişisel veri saklamadığı için uç eklenmedi; karar Admin sahibinde.
- **Testler:** `IntegrationTestSupport` (Testcontainers PostgreSQL + yerel JWKS); `pom.xml`'e test kapsamlı `testcontainers-postgresql` eklendi (sürüm üst POM'dan). `clean verify` PASS — 7 test, Checkstyle/PMD 0, kapsam %86,5.
- **Ortam notu:** `clean` bir kez `target/classes/db/migration` altındaki salt okunur `.tmp` dosyası (IDE kaynaklı) yüzünden başarısız oldu; dosya silinince geçti.
