# Event Service — kapsam, entegrasyon ve doğrulama raporu

> Sahip: Nisa · Dal: `feature/event-service` · İlk kayıt 2026-12-01, güncelleme 2026-12-11 · Taban: `9ba5eefa`.

**Sonuç:** Teslim kapsamındaki Event backend'i hazırdır: hedefli testler, izole Event CI, gerçek servis denemesi ve `pre-push event-service` geçti; Event üretim kodunda açık Sonar bulgusu yoktur. §1'de sayılan görevler ve §6'daki eksiklikler tamamlanmış değildir.

İlgili: [arayüz sözleşmesi](evt-arayuz-sozlesmesi.md) · API: [docs/api.md](../../../api.md) → EVENT.

## 1. Kapsam kararı

Amaç Event entegrasyonudur. Merge edildiğinde mevcut servisleri davranış değiştirmeye ya da kod uyarlamaya zorlayan özellik istenmez. 2026-12-01'de aynı gün önce onaylanan geniş kapsam bu kararla daraltıldı; 2026-12-11'de teslim yaklaştığı için başka ekiplerden yeni geliştirme istenmemesine karar verildi.

**Uygulanmayan ya da geri alınan (tamamlanmış sayılmaz):** katılım cezası ve takibi (EVT-10, EVT-11, EVT-09'un ceza kısmı), otomatik durum geçişleri (EVT-16), hatırlatma (EVT-21), yetişkin görünürlük kısıtı, "içerir" oyun adı araması, yalnız başlamadan katılma/ayrılma, ayrılana yeniden katılma yasağı, oyun gecesinde oyun zorunluluğu, günlük oluşturma sınırı, mevcut yanıtlara yeni alan.

**Korunan yeni uçlar** mevcut istek, yanıt, erişim kuralı ve iş akışını değiştirmez:

| Özellik | Uç | Not |
| --- | --- | --- |
| Takvim (EVT-07) | `GET /events/calendar` | Liste sorgusu ve öğe biçimi aynı |
| Güncelleme (EVT-14) | `PUT /events/{id}` | Yalnız organizatör, başlamadan |
| İptal (EVT-15) | `POST /events/{id}/cancel` | Hesap silmenin zaten ürettiği durumları üretir |
| Katılımcılar (EVT-12) | `GET /events/{id}/participants` | Organizatör, kayıtlılar, `MODERATOR`, `ADMIN` |
| Geçmiş (EVT-23) | `GET /me/participations` | Yalnız kendi kayıtları |
| Oylama (EVT-20) | `…/poll`, `…/poll/vote` | `V119` tabloları; oy yalnız etkinlik sürerken, sonuç bitince |

Uygulama yorumları: güncelleme tam yerine koymadır; iptal edilen etkinliğin oylama sonucu gösterilmez; takvim en çok 62 gün ve 200 etkinlik; yeni uçların zaman kuralları anlık hesaplanır, yanıtlardaki `status` saklanan değerdir.

## 2. Entegrasyonlar

| Bağlantı | Durum | Not |
| --- | --- | --- |
| Auth → Event: JWT, roller | Korundu | |
| Auth → Event: hesap silme | Korundu, iki hata düzeltildi | Metinler anonimleştirilir (§3) |
| Event → Game: doğrulama, ad araması | Korundu, istemci değiştirilmedi | Sınırlar §6 |
| Content → Event: duyuru bağlantısı | Korundu | content kodu değişmedi |
| Recommendation → Event: liste, katılım | Korundu | content ve recommendation kodu değişmedi; `409`'a `code` eklendi |
| Gateway → Event | Korundu | Yeni yapılandırma yok |
| User | Event User'ı çağırmaz | İstemci `POST /api/v1/user/profiles/batch` ile ad çözer |
| Mail, Notification, Admin | **Yok** | Alıcı ya da izin yok; sahte uygulama eklenmedi (§6) |

## 3. Düzeltilen hatalar

| Hata | Düzeltme |
| --- | --- |
| Hesap silme bitmiş etkinliği de iptal ediyordu | İki silme sorgusuna `ends_at > now` koşulu |
| Silme sırasında commit edilen katılım iptal edilen etkinlikte `ACTIVE` kalabiliyordu | Silme, organizatörün etkinlik satırlarını önce kilitler |
| Bitmiş etkinlikten ayrılınabiliyordu | `409 EVENT_NOT_OPEN`; süren etkinlikten ayrılma aynen çalışır |
| Ön yüz katılım reddinin nedenini okuyamıyordu | `409` yanıtına `reason` ile aynı değerde `code` |
| `EventServiceTest` S5778 | Lambda tek çağrıya indirildi |

Silme önce etkinlik satırını kilitlediği için eski ayrılma sırası (önce katılım, sonra etkinlik) karşılıklı kilitlenme üretiyordu; ayrılma artık sayaç güncellemesinin zaten alacağı kilidi baştan alır. 2026-12-01'de her koruma geçici olarak kaldırılıp ilgili testin düştüğü görüldü (ayrılma kilidinde gerçek `deadlock`).

Hata düzeltmesi olmayan uyum değişikliği: silinen hesabın etkinlik başlığı, açıklaması ve oylama metinleri sabit metne döner (Auth silme rehberi: `204` "kişisel veri kalmadı" demektir).

## 4. Doğrulama (2026-12-11, güncel kod)

| Kontrol | Sonuç |
| --- | --- |
| Hedefli testler | 123/123 (2 dk 14 sn) |
| İzole Event CI (`backend.mjs --modules services/event-service`) | 289/289; satır coverage'ı %98,37, değişen satırlarda %98,21; yeni Checkstyle/PMD ihlali 0; Trivy PASS (5 dk 58 sn) |
| Gerçek servis denemesi | 41/41 (5 dk 25 sn): gerçek Auth, User, Game, Content, Recommendation, Gateway ve Event; geçici PostgreSQL |
| Başlangıç jar'ı ile yan yana karşılaştırma | 66 aynı istek; yalnız iki beklenen fark (`409`'da `code`; bitmiş etkinlikten ayrılma reddi) |
| SonarQube | Tam tarama (18 modül, 5437 test, 0 hata). Event'te 3 bulgu çıktı (`S5778`, yeni bir test dosyasında) ve düzeltildi; düzeltme pre-push'ta derlenip test edildi, **ikinci bir Sonar taramasıyla doğrulanmadı**. Üretim kodunda Event bulgusu ve incelenmemiş hotspot yok. Proje geneli Quality Gate **FAILED**: yeni koddaki diğer 80 bulgu başka servislerdedir |
| Pre-push | `pre-push.cmd event-service` (geçici veritabanı): `BACKEND TEST CHECK PASSED`; 289 test, %98,37, yeni lint ihlali 0 (1 dk 35 sn). 18 modüllük `pre-push backend` bu sürümde çalıştırılmadı |

Deneme kısayolları: ilk `ADMIN` rolü ve bir oyunun yetişkin işareti SQL ile verildi; HTTP ve `Secure` olmayan çerez; Docker imajı yerine jar; Recommendation adımında Auth token ömrü 60 sn.

**Doğrulanmayanlar:** `pre-push full dev`; `V119`'un dev veritabanında çalışması; ortak/dağıtılmış ortam ve HTTPS; tarayıcı ekranları; yük.

## 5. Migration

`V119__create_event_polls.sql`: yalnız üç oylama tablosu; var olan tablo ve veriye dokunmaz. İlk adı `V118__create_event_polls.sql` idi; main'e GAME-26 için `V118__create_game_identity_operations.sql` girdiğinden 2026-12-12 main birleştirmesinde `V119` oldu (iki ayrı V118 Flyway açılışını bozardı). 2026-12-11'de dev `event_db` salt okunur sorgulandı: şema `V117`, oylama migration'ı uygulanmamış. Merge sonrası event-service yeni koddan build edilince uygulanır; uygulandıktan sonra dosya değiştirilemez. Event aralığında `V120` boş.

## 6. Bilinen eksiklikler (teslim kapsamında yeni geliştirme istenmiyor)

- **Bildirim ve hatırlatma yok:** notification-service iskelet; güncelleme ve iptal katılımcılara bildirilmez (EVT-21, EVT-22'nin bildirim ayağı).
- **Moderasyon yok:** admin-service iskelet; yönetici ya da moderatör etkinlik iptal edemez (yalnız organizatör).
- **E-posta yok:** Event, Mail'i çağırmaz.
- **Oyun adı araması:** yalnız önek, yalnız ana oyun, en çok 1000 eşleşme; yetişkin oyuna bağlı etkinlik oyun adıyla bulunamaz ([game req-01](../game-service/talep/req-01.md)).
- **Yetişkin oyuna bağlı etkinlik** giriş yapan herkese görünür.
- **Durum ilerlemez:** süren ve biten etkinlik `PLANNED` görünür; istemci zamanlardan hesaplar.
- **Ceza yok** (EVT-10/11): `web-rules.md` §7.3'teki ceza gösterimi karşılanamaz.
- **Anonim saklama teyidi** Auth sahibinden alınmadı; ortak dev ortamında silme denemesi yapılmadı.
- Oran sınırı ve denetim kaydı yok. İki hesap aynı anda silinirken birbirlerinin etkinliklerine kayıtlıysa veritabanı bir işlemi iptal edebilir; Auth yeniden dener.
