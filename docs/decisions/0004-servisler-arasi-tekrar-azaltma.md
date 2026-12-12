# ADR 0004 — Servisler arası kod tekrarını azaltmak için ortak kütüphane modülü

Durum: **TASLAK — mimari onay bekliyor. Bu ADR kabul edilmeden hiçbir ortak modül, taşıma veya refactor uygulanmaz.**
Tarih: 2026-12-12 · Öneren: Hamza · Etkilenen sahipler: tüm servis sahipleri (Alper, Hamza, Kerem, Nisa, Umut).
İlgili: `docs/folder-structure.md` §8 (ortak kütüphane `[KARAR BEKLİYOR]`), `docs/architecture.md`, ADR 0002 (GAME-26).

## 1. Sorun

Sonar "Overall Targets Backend" denetimi toplam tekrar oranını en çok %3 ister. Ölçülen değer **%5,9**
(6.433 tekrar eden satır / 109.859 satır; 253 blok, 164 dosya). `Quality Gate Backend` (yeni kod) geçiyor;
yalnız bu genel hedef kırmızıdır. %3 sınırı yaklaşık **3.295** tekrar eden satıra karşılık gelir; yani en az
**~3.140 satır** tekrar kalkmalıdır.

## 2. Analiz (Sonar duplication API, 2026-12-12)

- Tekrar eden satırların **%88'i (5.677 / 6.433) birden çok serviste aynı dosyanın kopyasıdır**. Yalnız servis içinde
  kalan tekrar yaklaşık 445 blok satırıdır (~%0,4 puan).
- Kopyalar bilerek yapılmıştır: `docs/folder-structure.md` §8 servisler arası kaynak paylaşımını yasaklar ve ortak
  kütüphaneyi ADR'ye bağlar. Bu yüzden tekrar bir kod kalitesi hatası değil, mevcut kuralın sonucudur.

| Aile (dosya adı) | Servis | Tekrar satırı | Not |
| --- | --- | --- | --- |
| GameIdentityParticipantService | 6 | 804 | Yalnız yerel referans sorguları servise özgüdür; protokol akışı aynıdır |
| AuthServiceTokenClient | 8 | 505 | Servis token'ı alma/önbellek istemcisi |
| JwtConfig | 7 | 495 | Kod aynı; kopyalar yalnız açıklama satırlarında ayrışır |
| GameIdentityOperationRepository | 6 | 462 | Aynı tablo şeması (V44/V118/V142/V183/V197/V198), farklı şema adı yok |
| RequestBodySizeLimitFilter | 5 | 412 | |
| GlobalExceptionHandler | 8 | 395 | Servise özgü istisnalar içerir; kısmen paylaşılabilir |
| GameIdentityController | 6 | 282 | |
| ServiceTokenDecoderConfiguration | 3 | 264 | |
| GameIdentityDecisionResolver | 6 | 258 | |
| SecurityConfig | 7 | 203 | Servise özgü yetki kuralları; paylaşılmaz |
| GameIdentityExceptionHandler / Exception | 6 + 6 | 174 + 162 | |
| SocialBlockCheckClient, AccountErasureController, ImageSanitizer, ProblemDetailSecurityHandler, GameIdentityDecisionClient/Worker/Guard/CallerAuthorization, diğer | 2–6 | ~1.100 | |

GAME-26 katılımcı kümesi (10 aile) tek başına **2.514 satır (%39)** tekrar üretir; `AuthServiceTokenClient`,
`JwtConfig`, `ServiceTokenDecoderConfiguration` ve `ProblemDetailSecurityHandler` birlikte 1.342 satır daha ekler.

## 3. Seçenekler

| Seçenek | Açıklama | Sonuç |
| --- | --- | --- |
| **A. `ltz-service-kit` Maven kütüphane modülü (önerilen)** | `backend/libs/ltz-service-kit` altında Spring'e bağımlı olmayan çekirdek + isteğe bağlı otomatik yapılandırma; servisler `com.ltz:ltz-service-kit` bağımlılığı ile kullanır | Tekrarı kaynağında bitirir; mimari karar ve CI değişikliği gerektirir |
| B. Kod üretimi / arketip | Kopyalar şablondan üretilir, tekrar kalır | Sonar oranını düşürmez |
| C. Sonar duplication exclusion | GAME-26 ve altyapı dosyalarını tekrar ölçümünden çıkarmak | **Reddedildi:** eşik/kural gevşetmesidir; kalite kapısını yapay geçirir |
| D. Hiçbir şey yapmamak | Genel hedef kırmızı kalır | Yalnız ekip bilinçli kabul ederse; ayrı karar |

Önerilen A için kapsam kuralları:

1. Modül yalnız **durumsuz ve alan bilgisi taşımayan** altyapı kodu içerir. Entity, repository'nin SQL'i, iş kuralı ve
   servise özgü yetki kuralı serviste kalır.
2. Servis bağımsızlığı korunur: her servis kendi DB'si, kendi `SecurityConfig` yetki kuralları ve kendi migration'larıyla
   çalışır; modül yalnız derleme zamanı bağımlılığıdır, runtime'da servisler arası yeni çağrı doğurmaz.
3. Modül sürümlenir (`0.x` → semver); tek `backend/pom.xml` reaktöründe aynı anda inşa edilir. Servis sahipleri
   değişikliği kendi modüllerinde onaylar (CODEOWNERS ile modül sahibi: kimlik/güvenlik için Kerem).

## 4. Aşamalı kapsam ve tahmini etki

Tahminler Sonar'ın şu anki blok verisine dayanır; gerçek değer her aşamadan sonra ölçülerek doğrulanır. Taşınan kodun
yerinde kalan ince adaptörleri (yaklaşık %10) hesaba katılmıştır.

| Aşama | Taşınacak | Kalkan tekrar | Beklenen oran |
| --- | --- | --- | --- |
| Faz 0 (bugün) | — | — | %5,9 |
| Faz 1 | GAME-26 katılımcı çekirdeği: operasyon deposu (şema ortak, SQL parametreli), karar çözücü, worker, guard, çağıran yetkilendirme, karar istemcisi, hata tipleri/handler | ~2.250 | **~%3,6–3,9** |
| Faz 2 | Servis-token altyapısı: `AuthServiceTokenClient`, `JwtConfig` doğrulayıcıları, `ServiceTokenDecoderConfiguration`, `ProblemDetailSecurityHandler` | ~1.200 | **~%2,4–2,7** |
| Faz 3 | `RequestBodySizeLimitFilter`, `SocialBlockCheckClient`, `AccountErasureController` iskeleti, `ImageSanitizer`, Outbox/Inbox depoları | ~700 | ~%1,9–2,2 |

**%3 hedefine ulaşmak için en az Faz 1 + Faz 2 gerekir.** Yalnız Faz 1 hedefi karşılamaz.

## 5. Etki analizi

**GAME-26.** Koordinatör Game'de kalır; protokol, endpoint yolları, scope adları (`game-identity:*`), operasyon
tabloları ve migration numaraları değişmez. Katılımcı çekirdeğinin taşınması davranışı değiştirmemelidir; bunun kanıtı
`ops/game26-integration.mjs` (406 senaryo) ile her servisin mevcut `GameIdentityParticipantTest` setidir. Taşıma
**bayrak kapalıyken de açıkken de** aynı sonucu vermelidir. DEV'deki açık bayrak bu çalışmayla değiştirilmez.

**JWT güvenliği.** Olumlu: JWT/servis-token doğrulama kuralları (`typ=svc+jwt`, `iss=ltz-auth`, tek `aud`, `jti`
zorunlu, ömür ≤ 60 sn) tek yerde sabitlenir ve kopyaların sessizce ayrışması biter. Olumsuz: tek hata 7–8 servisi aynı anda
etkiler (yarıçap büyür). Önlem: modül sahibi Kerem; kapsamı doğrulayan sözleşme testleri modülde ve her serviste
çalışmaya devam eder (negatif senaryolar: çoklu `aud`, eksik `jti`, yanlış `typ`, süre aşımı). `ServiceAudienceTokenTest`
ve servislerdeki `*JwtContractTest` testleri değiştirilmeden geçmelidir.

**Servis bağımsızlığı.** `folder-structure.md` §8 değişmelidir: "servisler arası kaynak kod paylaşımı yasak" kuralı
"yalnız onaylı `ltz-service-kit` modülü hariç" olarak güncellenir. Yeni bir servisten servise runtime bağımlılığı yoktur;
ancak servisler ortak sürüme kilitlenir (aynı anda yükseltme gerekir).

**Build ve CI.** `backend/pom.xml` modül listesine kütüphane eklenir; `pre-push/ci/backend.mjs` ve coverage politikası
(`backend/config/coverage-policy.json`) yeni modülü tanımalıdır (bağımsız owner review gerektirir). Servis Dockerfile'ları kök bağlamla derler, yalnız
`backend/pom.xml`, `backend/config`, tüm `pom.xml` dosyaları ve **o servisin kaynağını** kopyalar, `-pl ... -am` kullanır.
Kütüphane servisin bağımlılığı olduğu için `-am` onu da derler, ancak kütüphane kaynağı Dockerfile'daki `COPY` katmanına
eklenmelidir (17 servis Dockerfile'ı + `docker-compose.yml` etkilenir; kütüphane değişince tüm servis imajları yeniden derlenir). Yeni bağımlılık Trivy taramasına girer; kütüphane ek üçüncü taraf bağımlılık taşımamalıdır.

**Sonar/Coverage.** Taşınan kodun testleri modüle taşınır; "değişen satır coverage ≥ %80" ve lint-ratchet kuralları
modül için de geçerlidir. Sonar proje yapısına modül eklenir (kapı gevşetilmez).

**Veritabanı ve ENV.** Migration, tablo ve ENV değişikliği yoktur. `docs/api.md` kayıtları değişmez (endpoint sözleşmesi aynı).

## 6. Servis içi (düşük riskli) tekrarlar — bu ADR'den bağımsız

Yalnız servis içinde kalan tekrar yaklaşık 445 blok satırıdır ve en fazla ~%0,4 puan kazandırır: auth
`AccountDeletionToken`/`PasswordResetToken` (~90), social `*Event` kayıtları (~90, `SocialEvent` varsayılan
`eventVersion()`), game `SteamStoreItemService`/`EmptyDescriptionService`/`LocalizedDescriptionService`/`GameDetailBulkService`
(~150). Bu kazanç hedefi tek başına karşılamaz; her biri servis sahibinin kendi servisinde ayrı görev olarak ele alınabilir.

## 7. Onay gereksinimleri ve açık sorular

- [ ] Mimari onay: ortak kütüphane modülü modeli (A) kabul edilsin mi?
- [ ] Kimlik/güvenlik kodunun (JwtConfig, servis-token) ortaklaştırılması için Kerem'in onayı.
- [ ] GAME-26 katılımcı çekirdeği için Nisa, Umut (Community/Content/Event/LFP) ve Hamza (Library/Review) onayı.
- [ ] Coverage politikası (`coverage-policy.json`) için yeni modülün eklenmesi: bağımsız owner review.
- [ ] Aşama sırası: GAME-26 sahip incelemeleri bitmeden Faz 1'e başlanmamalı (kararlı kod tabanı gerekir).

## 8. Sonuç (taslak)

Güvenli ve onaylı kapsamla %3 hedefine ulaşılamaz; çünkü tekrarın %88'i servisler arası kopyadır ve ortak kod
paylaşımı mevcut mimari kuralla yasaktır. Önerilen yol, bu ADR'nin kabulünden sonra Faz 1 + Faz 2'dir.
Kabul edilene kadar Sonar Overall Targets kırmızı kalır; eşik düşürülmez, kural kapatılmaz.
