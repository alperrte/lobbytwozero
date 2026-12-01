# content-service — gereksinim, kod ve test tablosu

> Tarih: 2026-11-30 · Servis: content-service (Nisa) · Dal: `feature/content-service` (commit edilmemiş çalışma kopyası)
> Kararlar: [decisions/CONT-tamamlama-kararlari-2026-11-30.md](decisions/CONT-tamamlama-kararlari-2026-11-30.md). Kerem: [KEREM-TALEP-INDEKSI.md](KEREM-TALEP-INDEKSI.md). Hamza: [HAMZA-TALEP-INDEKSI.md](HAMZA-TALEP-INDEKSI.md).

## Durum işaretleri

**Tamam:** onaylanan backend kapsamı kod ve testle var. **Bekliyor:** content tarafı hazır, başkasının işi ya da onayı gerekiyor. **Ertelendi:** karar ya da ortak servis aşaması; tamamlanmış sayılmaz.

Kod yolları `backend/services/content-service/src/main/java/com/ltz/content/`, test adları aynı modülün `src/test` ağacındadır.

## 1. CONT görevleri

| Gereksinim | Kod | Test | Durum |
| --- | --- | --- | --- |
| CONT-01 haber yayımlama ve listeleme | `ContentPublishingService`, `ContentFeedService`, `JdbcContentFeed` | `ContentPublicationLifecycleIntegrationTest`, `JdbcContentFeedIntegrationTest` | Tamam |
| CONT-02 detay: başlık, metin, özet, görsel, kaynak, tarih | `ContentViewAssembler`, `ContentMapper` | `ContentWorkflowControllerTest`, `ContentPublicationLifecycleIntegrationTest` | Tamam |
| CONT-03 oyun, platform, konu kategorileri | `ContentMetadataService`, V103 | `ContentMetadataServiceTest`, `ContentRepositoryIntegrationTest` | Tamam |
| CONT-04 resmî duyuru yalnız yönetici; ayrım | `ContentAccess`, `ContentType` | `ContentManagementHttpIntegrationTest`, `ContentPublishingServiceTest` | Tamam (karar 1 dahil) |
| CONT-05 kayıtlı kullanıcı içerik oluşturur | `ContentService.createDraft` | `ContentServiceTest`, `ContentCampaignAndEventLinkHttpIntegrationTest` (kampanya kuralı bu hakkı daraltmaz) | Tamam |
| CONT-06 kendi içeriğini düzenleme, IDOR | `ContentAccess`, `ContentService.updateContent` | `ContentServiceTest`, `ContentManagementHttpIntegrationTest.theAdministratorRoleGivesNoRightsOverAnotherUsersNews` | Tamam |
| CONT-07 silme ve tutarlılık | `ContentService.deleteContent`, `Content.markDeleted` | `ContentLifecycleIntegrationTest` | Tamam |
| CONT-08 taslak yönetimi | `ContentService`, `ManagedContentService`, `ManagedContentController` | `ContentServiceTest`, `ContentManagementHttpIntegrationTest.theOwnListShows…`, `…administratorsListEveryOfficialAnnouncement…` | Tamam (karar 4) |
| CONT-09 ön onaysız yayın | `ContentPublishingService` | `ContentPublishingServiceTest` | Tamam |
| CONT-10 moderatör kaldırması; gerekçe, karar veren, zaman | `InternalEventController`, `InboundEventService`, `ContentModerationService` | `InternalEventControllerTest`, `ContentModerationIntegrationTest` | **Alıcı tamam; gönderici ertelendi** (admin-service yok). Uçtan uca çalışmaz |
| CONT-11 öne çıkarma ve yetki | `ContentPublishingService.feature` | `ContentPublishingServiceTest` | Tamam |
| CONT-12 arama | `JdbcContentFeed`, V105 | `JdbcContentFeedIntegrationTest` | Tamam (noktasız `ı` bilinen sınır) |
| CONT-13 kategori, oyun, tarih filtresi | `ContentFeedService` | `JdbcContentFeedIntegrationTest` | Tamam |
| CONT-14 görsel; tür, boyut, erişim güvenliği | `ContentImageService`, `ImageSanitizer`, `ExifOrientation`, V108 | `ImageSanitizerTest`, `ExifOrientationTest`, `ContentImageControllerTest`, `ContentSafeguardsHttpIntegrationTest` | Tamam |
| CONT-15 Türkçe ve İngilizce | `ContentTranslationService`, görsel `altTr`/`altEn` | `ContentTranslationServiceTest`, `ContentSafeguardsHttpIntegrationTest.optionalAlternativeTexts…` | Tamam |
| CONT-16 kaynak ve kullanım hakkı | `ContentMetadataService.replaceSources` | `ContentMetadataServiceTest` | Tamam (hak denetimi politika/moderasyon; telif uyarısı arayüz sözleşmesinde) |
| CONT-17 İçerik Üreticisi | `ContentService.requireWithinQuotas` | `ContentServiceTest` | Tamam |
| CONT-18 yayın kuralları, spam, sahiplik, RBAC | `ContentPublishRules`, `ContentFingerprint`, `ContentRepository.lockAuthorForCreation`, `infrastructure/security/WriteRateLimitInterceptor`, `RequestBodySizeLimitFilter` | `ContentPublishRulesTest`, `ContentSafeguardsHttpIntegrationTest`, `WriteRateLimiterTest` | Tamam |
| CONT-19 auth | `SecurityConfig`, `JwtConfig` | `ContentSecurityTest`, `JwtConfigTest`; canlı | Tamam |
| CONT-19 hesap silme | `AccountErasureController`, `AccountErasureService` | `AccountErasureControllerTest`, `AccountErasureIntegrationTest`, `AccountErasureHttpIntegrationTest`; canlı | **Bekliyor:** teyit ve ortak dev denemesi (Kerem) |
| CONT-19 game | `GameServiceClient` | `GameServiceClientTest`, `GameCatalogClientWiringTest`; canlı | Tamam |
| CONT-19 user | `authorId` sözleşmesi | `ContentProductDecisionsHttpIntegrationTest`; canlı | Content tamam; **misafir listesi bekliyor** (Kerem) |
| CONT-19 event | `ContentEventLinkService`, `EventServiceClient`, V108 | `ContentCampaignAndEventLinkHttpIntegrationTest` (sahte Event); canlı (gerçek Event) | Tamam (karar 5) |
| CONT-19 notification ve admin | alıcı dışında yok | — | **Ertelendi** (ortak aşama) |
| CONT-19 başka servisin DB'sine erişmeme | Yalnız `content_db`; dış kimlikler REF | — | Tamam |

## 2. Diğer gereksinimler

| Gereksinim | Kod / karar | Test | Durum |
| --- | --- | --- | --- |
| FR-CONT-01 haber listesi: başlık, özet, kaynak/zaman | Kart: başlık, özet, yayın zamanı; detay: kaynaklar | `ContentFeedControllerTest` | Tamam (kaynak detayda; kartta zaman) |
| FR-CONT-02 süreli kampanya | `ContentCampaignService`, `CampaignStatus`, V108 (karar 6) | `ContentCampaignAndEventLinkHttpIntegrationTest`, `WriteRateLimiterTest.campaignStatus…`; canlı | Tamam (kampanya **içeriği**; fiyat/indirim verisi HW-14 ve GAME-24'te) |
| FR-CONT-03 rehber ve duyuru | `GUIDE` kategorisi, `ANNOUNCEMENT` | mevcut | Tamam |
| FR-CONT-04 ana sayfada öne çıkanlar | content ayağı: `featured` | `JdbcContentFeedIntegrationTest` | Haber ayağı tamam; oyun, inceleme, topluluk content verisi değil |
| FR-ADM-05 yönetici haberleri yönetir | Duyuru yönetimi, öne çıkarma, kampanya; haber kaldırma moderasyonla (karar 2) | `ContentManagementHttpIntegrationTest` | **Kısmen; ertelendi** (admin aşaması). Admin yazılana kadar kural dışı kullanıcı haberini yazarı dışında kimse kaldıramaz |
| FR-ADM-07, NFR-SEC-06 denetim kaydı | `ContentAuditRecorder`, `JdbcContentAuditLog`, V109 | `ContentManagementHttpIntegrationTest`; canlı | Tamam (okuma ucu admin aşamasında) |
| FR-NOT-07 içerik bildirimi | — (karar K4) | — | Ertelendi |
| SECURITY §10 gövde sınırı | `RequestBodySizeLimitFilter` | `ContentSafeguardsHttpIntegrationTest`; canlı | Tamam |
| SECURITY §11 özel yanıtta önbellek | Yönetim listesi `no-store, private`; görseller `no-store` | `ContentManagementHttpIntegrationTest` | Tamam |
| SECURITY §12 oran sınırı | `WriteRateLimitInterceptor` | `ContentSafeguardsHttpIntegrationTest`, `WriteRateLimiterTest` | Tamam (kullanıcı bazlı). IP bazlı sınır Gateway'in (Alper); content için yok, isteğe bağlı |
| SECURITY §13 yükleme güvenliği | `ImageSanitizer`, görsel başlıkları | `ImageSanitizerTest`, `ContentImageControllerTest` | Tamam |
| EVT-22 (content ayağı) | karar 5 | yukarıda | Content ayağı tamam; **EVT-22 açık** (bildirim) |
| EVT-24 (`content-service` entegrasyonu) | karar 5; belge `docs-event/event-service/evt-22-content-baglantisi.md` | yukarıda | Content ayağı tamam; **EVT-24 açık** (diğer entegrasyonlar) |
| GAME-26 | uygulanmadı | — | **Bekliyor** (Hamza); CONT görevi değil, Game entegrasyonunu engellemiyor |
| NFR-PERF-01 P95 < 2 sn | İndeksler (V104, V105, V108) | — | **Ölçülmedi** |
| NFR-MAINT-07 OpenAPI | springdoc bağımlılığı, `SWAGGER_ENABLED` | — | Yapılandırma mevcut; bu turda açılıp denenmedi |

## 3. Admin ve Notification aşamasında content'te yazılacaklar

Bunlar bugün **yoktur**:

| İş | İçerik |
| --- | --- |
| Bildirim gönderen kod | `outbox_events` migration'ı (**V110**, content aralığındaki son boş numara; sonrasında yeni aralık için ekip kararı gerekir), iş verisiyle aynı transaction'da `ContentRemoved` ve (kitle kararından sonra) duyuru `ContentPublished` yazımı, yeniden denemeli relay, `notification-service` istemcisi |
| Servis token istemcisi | Auth `POST /internal/v1/service-tokens` (`audience=notification-service`) |
| Yapılandırma | `docker-compose.yml`: `AUTH_CONTENT_SERVICE_CLIENT_SECRET` → auth-service ve content-service; `AUTH_ADMIN_SERVICE_CLIENT_SECRET` → admin-service (ENV onayı). Auth `application.properties`: `…admin-service.targets.content-service=events:ingest`, `…content-service.targets.notification-service=events:ingest` |
| Moderasyon | Content'te alıcı hazır; gönderici admin-service'tedir. Admin ekranı için denetim kaydı okuma ihtiyacı o aşamada değerlendirilir |
| Talepler | [admin req-01](admin-service/talep/req-01.md), [auth req-01](auth-service/talep/req-01.md), [auth req-02](auth-service/talep/req-02.md), [notification req-01](notification-service/talep/req-01.md), [notification req-02](notification-service/talep/req-02.md) |

## 4. Ayrı iş paketleri ve teslim

| İş | Sahip |
| --- | --- |
| Content arayüzü ([arayüz sözleşmesi](LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md)) | Nisa, ayrı frontend işi |
| Commit, PR, `main`, dağıtım | Nisa. Kerem'le ortak dev denemesinin ön koşulu |
| `pre-push full dev` ve SonarQube taraması | Nisa (karar 7) |
| Content için IP bazlı Gateway sınırı (isteğe bağlı) | Alper |

## 5. Doğrulama

Sonuçlar [entegrasyon raporu](LTZ-NIS-CONT-19-Entegrasyon-Raporu.md) §2'dedir.
