# GAME-26 — Final denetim, sertleştirme ve devir notu (11 Aralık 2026)

Sahip: Hamza. Kapsam: Game (koordinatör), Library, Review (yetkili); Community, Content (yalnız GAME-26 incelemesi; Nisa'nın bağımsız mantığına dokunulmadı); Auth (salt okunur). Performance bilinçli olarak kapsam dışıdır. Ön yüz kodu hiçbir serviste değiştirilmedi.

Taban: HEAD `e4e96615`. Bu belgedeki değişiklikler henüz commit edilmemiştir.

## 1. Bu turda bulunan ve düzeltilen sorunlar (Game)

| # | Önem | Bulgu | Kök neden | Düzeltme | Regresyon testi |
| --- | --- | --- | --- | --- | --- |
| 1 | Orta | COMMITTED sonrası eski türetilmiş veri kalıyordu: `game_rating_projection` (puan başka oyunun kimliğine ait kalır) ve DLC üst bağlantıları (`parent_game_id`, `DLC_PARENT` kaynak kaydı; `DlcParentService` yalnız üst bağı boş DLC'leri yeniden bağladığı için bayat bağ sonsuza kadar kalırdı) | `invalidateDerivedCaches` yalnız fiyat/yerelleştirme önbelleklerini siliyordu | İki oyun ve DLC çocukları için puan izdüşümü, `DLC_PARENT` kaydı ve `parent_game_id` sıfırlanır (sürüm artırılır) | `commitDiscardsDerivedRatingProjectionAndRebuildsDlcParentLinksOfBothGames`, `abortedOperationLeavesDerivedDataUntouched` |
| 2 | Orta | Başlangıç transaction'ı DB hatası/kilit zaman aşımında ham 500 verebiliyordu; sürücüde beklenmeyen çalışma zamanı hatası operasyonu `stale-after` süresi boyunca PREPARING bırakıyor, katılımcı engelleri o süre açık kalıyordu | Hata eşleme ve sürücü koruması yoktu | `startOperation` geçici DB hatalarını 503 `GAME_IDENTITY_COORDINATION_UNAVAILABLE` yapar (kayıt oluşmaz); `drive` beklenmeyen hatada `COORDINATOR_ERROR` ile iptal dener (commit yapılmışsa karar değişmez); teslim hatası kurtarma işçisine bırakılır | `unexpectedFailureWhilePreparingAbortsInsteadOfLeavingTheBlockUntilTheStaleTimeout` |
| 3 | Orta | Bayrak açıkken katılımcı listesi eksikse (ör. yalnız Library) koordinasyon sessizce kısmi çalışıyordu | Yalnız "boş olmayan liste" doğrulanıyordu | Dört zorunlu katılımcı (`library`, `review`, `community`, `content`) yoksa açılış reddedilir | `GameIdentityCoordinationPropertiesTest` |
| 4 | Orta | Katılımcı adresleri yalnız `http://<ad>:8080` varsayımına bağlıydı | `urls.*` özellikleri ENV'e bağlı değildi | `urls.<ad>` mevcut `*_SERVICE_URL` değişkenlerinden okunur (boşsa eski varsayılan); yeni ENV yok | `GameIdentityCoordinationPropertiesTest`, gerçek çok servisli koşu |
| 5 | Orta (flaky test + gerçek tutarsızlık) | Yeniden teslim zamanlaması JVM saati ile DB saatini karıştırıyordu (`next_attempt_at` JVM `Instant`, karşılaştırma DB `now()`); saat sapmasında `redeliver()`/`abortStale()` 0 dönebiliyordu | İki saat kaynağı | Tüm zamanlama DB saatine (`clock_timestamp()`) taşındı: `markDeliveryFailed(Duration)`, `staleOpen(Duration)`, satır başına `due` | `lostAcknowledgementKeepsTheCommitAndIsRetriedOnlyForThePendingParticipant` (3 art arda koşu temiz) |
| 6 | Düşük | Tekrarlanan teslim başarısızlığı için gözlemlenebilirlik yoktu | — | 5. denemeden itibaren WARN log | — |
| 7 | Düşük | Bayrak kapatıldığında işçi/durum/karar uçlarının sürdüğü test edilmemişti | — | `GameIdentityCoordinationDisabledTest` | aynı |

Ek: yeni özellik değil, PMD `PreserveStackTrace` ve sınıf karmaşıklığı kapısı için `GameIdentityOutcomes` (replay/hata eşleme/parmak izi) ayrıldı; `GameIdentityCoordinationException` nedenli yapıcı aldı.

## 2. Katılımcı ve referans kapsama (Faz 3-4)

Yazma koruması (aynı transaction'da, `GameIdentityGuard.requireWritable`): Library `LibraryEntryWriter.write`; Review `RatingWriter`, `RecommendationWriter`, `ReviewWriter.create`; Community `GameLinkedWriter.savePost/saveForum` (forum `game_id` güncellenemez); Content `ContentMetadataService.linkGame`. Düzenleme/silme/bağ kaldırma yeni oyun referansı eklemediğinden engellenmez. Game yerel: `game_developer_grants`, `game_developer_contents`, `game_developer_media`, `game_update_notes`, `game_achievement_definitions`, `game_developer_feedback`.

| Servis | Referans | Sınıf |
| --- | --- | --- |
| library, review, community, content | koordinasyon katılımcısı | COORDINATION REQUIRED — UYGULANDI |
| event (`events.game_id`) | kullanıcı verisi | COORDINATION REQUIRED — **KATILIMCI DEĞİL** (Nisa) |
| lfp (`lfp_listings.game_id`, `game_title_snapshot`) | kullanıcı verisi | COORDINATION REQUIRED — **KATILIMCI DEĞİL** (Umut) |
| recommendation (öneri geçmişi `game_id`) | yeniden üretilebilir geçmiş | SAFE WITHOUT COORDINATION (kimlikler çözülebilir kalır) |
| performance | oturum/rapor/deneyim | INTENTIONALLY OUT OF SCOPE (kullanıcı kararı; taşınan oyunun performans kayıtları eski kimlikte kalır, bu bilinen bir bütünlük riskidir) |
| user, social, messaging, notification, admin, hardware, gateway, mail, auth | oyun kimliği yok (Auth yalnız kapsam adları) | SAFE |

## 3. Çok servisli gerçek kabul (Faz 8-9)

Ortam: tek etiketli geçici `postgres:17-alpine`, altı veritabanı; Auth, Game, Library, Review, Community, Content jar'ları gerçek HTTP ile çalıştırıldı. Servis token'ları gerçek Auth'tan alındı. **Kullanıcı/admin token'ları fixture anahtarıyla imzalıdır; gerçek login değildir.** Betik repoda değildir (geçici çalışma alanı). Bayrak yalnız bu yığında açık; kısa süreler (stale 15 sn, çözücü grace 5 sn) kullanıldı.

Sonuç: **63/63 kontrol PASS.**

| Grup | Kapsam | Sonuç |
| --- | --- | --- |
| A. Başarı | 4 katılımcılı reassign COMMITTED, eşleme taşındı, dört katılımcıda yerel COMMITTED, 4/4 ACKED, replay aynı operasyon, farklı gövde 409, commit sonrası yazım engelsiz, eski kaynak 409/404 | PASS |
| B. Referans | Library ve Review referansı varken 409 `GAME_REFERENCES_EXIST`, eşleme değişmez, ABORTED, sonrası yazım engelsiz | PASS |
| C. Kesinti | Community kapalıyken 503 + ABORTED; Community dönünce ABORTED teslimi tamamlanır; yeni anahtarla başarı | PASS |
| D. Split | Sıfır referansla yeni oyun | PASS |
| E. Bayrak kapalı | Gerçek reassign 409 `FOREIGN_REFERENCE_SAFETY_UNVERIFIED`; durum ve karar uçları çalışır | PASS |
| F. Yetki | Token yok 401, PLAYER 403, `Idempotency-Key` yok 400; karar ucu yalnız kayıtlı katılımcı servis kimliği; kullanıcı ve ADMIN token'ı reddi; yanlış `aud` ve yanlış kapsam reddi; Auth kapsam eşlemeleri (8 çift) | PASS |
| G. Kurtarma | Game kararı PENDING iken katılımcı engeli kaldırmaz (fail-closed); ABORTED kararı doğrulanınca dört katılımcının çözücüsü engeli kendisi kaldırır (Content dahil; secret kurulumu doğruysa) | PASS |

Koşulmayanlar (dürüst durum): Community ve Content tarafında gerçek referansla 409 (yalnız modül testlerinde: Community 541, Content 443 test); Game sürecinin prepare ile karar arasında çökmesi (modül testlerinde `SimulatedCrash` ile kapsanır, süreç düzeyinde öldürme koşulmadı); COMMITTED kararının çözücüyle kurtarılması (yalnız ABORTED yolu çok servisli koşuldu); gerçek kullanıcı girişi; Gateway üzerinden istek; yük/eşzamanlılık.

## 4. Test ve kalite (Faz 10-11)

| Kontrol | Sonuç |
| --- | --- |
| Game `-Pci verify` (değişiklik sonrası) | 854 test PASS, Checkstyle 0, PMD 0, merkezi coverage kapısı PASS |
| Library/Review/Community/Content | Bu turda kodları değişmedi; HEAD'deki son doğrulamaları: Library 169, Review 258, Community 541, Content 443 PASS |
| Temiz şema (Flyway, `ddl-auto=validate`) | Altı servis temiz DB'de açıldı (çok servisli koşu) PASS |
| Yükseltme (eski şemadan) | NOT RUN — bu turda yeni migration yok; V177/V44/V197/V183/V198 HEAD'de ve ilk kez uygulanacak |
| `git diff --check` | temiz |
| Sonar | NOT RUN (tarama DEV DB ve `.env.dev` kullanır; onay gerekir) |
| `lint-ratchet check` | NOT RUN — tüm modüllerin raporlarını ister; modül başına Checkstyle/PMD kapıları geçti |
| pre-push | NOT RUN — DEV ayarlarını kullanır |

## 5. İşletme ve müdahale (runbook)

- **Takılı PREPARING:** `stale-after` (varsayılan 2 dk) sonunda işçi `COORDINATOR_TIMEOUT` ile iptal eder. Yönetici durumu `GET /api/v1/game/admin/identity/operations/{id}` ile görür.
- **Katılımcıda PREPARED engel kalıyor:** önce Game'de kararı doğrula (`GET .../decision` veya yukarıdaki durum). Karar COMMITTED/ABORTED ise katılımcı çözücüsü (varsayılan 30 sn'de bir, 60 sn grace) engeli kendisi kaldırır. Game 404/PENDING dönmeye devam ediyorsa engel bilerek kalkmaz; operasyonu Game'de sonlandırmadan katılımcı kaydını elle değiştirme. Elle müdahale yalnız Game'in kararı doğrulandıktan sonra, katılımcı sahibiyle yapılır.
- **Teslim tekrar başarısız:** Game logunda `GAME-26 karar teslimi tekrar tekrar başarısız` WARN satırı; katılımcıyı ve Auth kapsamını kontrol et.
- **Bayrağı kapatmak:** yeni operasyonlar 409 olur; işçi, durum ve karar uçları bayraktan bağımsız çalışır, uçuştaki operasyonlar tamamlanır.
- **Temizlik:** idempotency ve tombstone kayıtları otomatik silinmez (bilerek). Boyut ölçümü ve temizlik politikası ekip kararıdır.
- **ABORTED replay:** aynı anahtarla yeniden gönderim aynı hatayı verir; yeniden denemek için yeni anahtar gerekir.

## 6. Devirler

**Nisa (Community, Content, Event):**
- GAME-26 kapsamında kullanıcının açık talimatıyla Community (V183) ve Content (V198) servislerinde katılımcı kodu, migration ve testler eklendi; mevcut bazı testler de düzenlendi. İnceleme bekleniyor. Bu turda iki servise dokunulmadı.
- Event `events.game_id` kullanıcı verisidir ve bayrak açıkken denetlenmez. Gerekli iş: katılımcı sözleşmesi (`docs/service-docs/docs-Game Service/GAME-26-Servis-Sahipleri-Entegrasyon-Sozlesmesi.md`), `prepare/finalize/read` uçları, `game_identity_operations` tablosu ve yazma koruması. Etkinleştirme önünde ENGEL (BLOCKED) olarak kalır.

**Kerem (Auth, salt okunur):**
- Servis kimlikleri ve kapsamlar doğru çalışıyor (8 çift gerçek Auth'ta doğrulandı).
- Bilgi: `performance-service` ↔ `game-service` çiftleri Auth yapılandırmasında artık fazlalıktır (Performance iptal); işlevsel etkisi yok, temizlik önerisi.
- `docker-compose.yml` boşluğu için aşağıya bak (Auth ve Content ortamına `AUTH_CONTENT_SERVICE_CLIENT_SECRET`).

**Umut (LFP):** `lfp_listings.game_id` + `game_title_snapshot` kullanıcı verisidir; katılımcı olması gerekir. Sözleşme yukarıdaki belgede. Etkinleştirme önünde BLOCKED.

**Alper (Recommendation):** Yalnız bilgi: öneri geçmişi `game_id` tutar; bir oyun taşınınca eski kimlik çözülebilir kalır. Aksiyon gerekmez. Performance için yeni görev yoktur.

**Paylaşılan altyapı (kullanıcı onayı bekliyor; UYGULANMADI):** `docker-compose.yml` içinde `AUTH_CONTENT_SERVICE_CLIENT_SECRET` hem `auth-service` hem `content-service` ortam bölümünde eksik (`.env.example` ve `ops/dev.mjs` zaten tanımlar). Etkisi: Auth content istemcisini kapatır; Content çözücüsü kendi kendine kurtaramaz (güvenli tarafta kalır; Content'in gelen prepare/finalize çağrıları çalışır). Önerilen fark: her iki bölüme `AUTH_CONTENT_SERVICE_CLIENT_SECRET: ${AUTH_CONTENT_SERVICE_CLIENT_SECRET:-}` satırı eklenmesi (diğer `AUTH_*_SERVICE_CLIENT_SECRET` satırlarıyla aynı biçim).

## 7. Bayrak etkinleştirme hazırlığı (Faz 13)

Durum: **BLOCKED.** Engeller:
1. Event ve LFP katılımcı değil; bayrak açılınca bu servislerdeki oyun referansları denetlenmez (veri bütünlüğü riski).
2. Community/Content kodu Nisa incelemesi bekliyor.
3. `docker-compose.yml` Content secret boşluğu (onay gerekir).
4. Gerçek kullanıcı girişi ve Gateway üzerinden kabul, Community/Content gerçek referansla çok servisli koşu, süreç çökmesi senaryosu koşulmadı.
5. DEV'e dağıtım ve bayrak açma kullanıcının ayrı onayını ister; bayrak varsayılan `false` kalır.
