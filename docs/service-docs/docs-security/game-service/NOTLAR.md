# game-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Hamza.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## 14 Aralık 2026 — GAME-11 Steam başarımları

- Önceki modül yalnız V39 tablosundaki yönetici tanımlarını okuyordu. Katalog içe aktarımı Steam App ID eşlemesini saklıyordu, ancak Steam başarım şemasını alan bir yol yoktu. Bu yüzden tanım girilmeyen oyunlarda modül boş dönüyordu.
- V178 mevcut tanım tablosunu genişletir ve oyun başına senkronizasyon zamanlaması, son başarı ve süreli iş kilidi tutar. Tek ve geçerli Steam eşlemesi olan aktif kanonik oyunlar adaydır. Kimlik birleştirme veya ayırma sırasında türetilmiş kayıtlar yeniden üretilmek üzere temizlenir.
- Aktivasyon için Game Service JVM ayarında `-Dltz.game.achievements.sync.enabled=true` kullanın. Varsayılan kapalıdır. Mevcut backend sırrı `STEAM_WEB_API_KEY` gerekir. Sistemde yeni bir secret alanı açılmaz. Steam anahtarı ortak katalog kotasını kullanır ve istemciye gönderilmez.
- Onaylı ortamda tek Game Service örneğinde etkinleştirin. İlk tur 60 saniye sonra başlar. Varsayılan 10 saniyelik turda bir aday işlenir. Başarım paneli ve oyun detayı dış sağlayıcıyı beklemeden sınırlı yerel sıraya talep ekler. Yeni panel ve detay taleplerini editör sıralı oyunlar ve eski talepler izler. Her dört işte bir sıra katalogdaki en eski uygun adaya ayrılır. Kesinti sonrası süreli iş kilidi dolduğunda iş tekrar alınabilir.
- Başarılı şema 30 gün, doğrulanmış boş şema 90 gün sonra yeniden aday olur. Global yüzdeler şema turunda güncellenir. Yüzde isteği başarısızsa önceki değer korunur. Geçici hatalarda artan bekleme ve Steam `Retry-After` dikkate alınır.

## 17 Aralık 2026 — DEV'de Steam başarım eşitlemesi açıldı

Kullanıcı onayıyla DEV Game servisinde worker açıldı. Compose artık `GAME_ACHIEVEMENTS_SYNC_ENABLED` (varsayılan `false`) ve `GAME_ACHIEVEMENTS_SYNC_STEAM_APP_IDS` (boş = uygun tüm oyunlar) değerlerini `LTZ_GAME_ACHIEVEMENTS_SYNC_ENABLED` ve `LTZ_GAME_ACHIEVEMENTS_SYNC_STEAM_APP_IDS` olarak Game konteynerine geçirir; `.env.example` iki anahtarı kapalı varsayılanla belgeler. Yerel/izole başlatmalar (`ops/dev.mjs`, `ops/game26-integration.mjs`, `frontend/e2e/game-real/stack.mjs`) bayrağı açıkça `false` yapar, böylece test ve yerel koşular Steam'e çağrı yapmaz. Şema bilgisi olmayan oyunlarda Steam `INVALID_PROVIDER_RESPONSE` benzeri boş yanıt döndürür; worker bu oyunları artan bekleme ile `UNAVAILABLE` işaretler, mevcut tanımları silmez. Kapatmak için `GAME_ACHIEVEMENTS_SYNC_ENABLED=false` yapıp Game konteynerini yeniden oluşturun.

## 16 Aralık 2026 — GAME-11 talep odaklı yerel çalışma

Yerel Game örneğinde `LTZ_GAME_ACHIEVEMENTS_SYNC_ENABLED=true` ile worker açıldı ve `LTZ_GAME_ACHIEVEMENTS_SYNC_STEAM_APP_IDS` boş bırakıldı. Kodun varsayılanı kapalıdır. PostgreSQL'de tek Steam eşlemesi olan 274.904 aktif oyun uygun bulundu. V178 başarıyla doğrulandı ve önceki 177 Steam satırı korundu. Son ölçümde 25 oyun `AVAILABLE`, 1 oyun `EMPTY`, 45 oyun `UNAVAILABLE` ve toplam 1.953 gerçek Steam başarımı kayıtlıydı.

DEV toplam Steam bütçesi günlük 20.000, production 90.000 çağrıdır. Arka plan payı %75 olarak korunur ve başarım çağrıları ayrıca toplam bütçenin %5'iyle sınırlıdır. Tek örnekte günlük üst sınır DEV'de 1.000, production'da 4.500 başarım çağrısıdır. Bu katalog ve DEV kotasında salt ilk tarama, oyun başına bir ila üç çağrı varsayımıyla yaklaşık 275–825 günlük teorik kapasite gerektirir. Steam limitleri, tekrarlar, öncelikli işler ve düzenli yenilemeler süreyi uzatabilir. Kota sayacı süreç belleğindedir. [Valve Steam Web API kullanım koşulları](https://steamcommunity.com/dev/apiterms)

Başarım durumu `PENDING` veya `SYNCING` iken açık ve görünür panel en çok sekiz yenileme dener. Easter Egg paneli aynı Community kaydını gösterir. Açıklama ve görseller açık spoiler işlemi sonrasında görünür. Yazar ve tarih Community yanıtından gelir. Community görünürlüğü tekrar okumada yansır.

Zamanı gelen ilk deneme ve yeniden deneme işleri aynı tarih sıralamasını kullanıyordu. İlk taraması bekleyen eski katalog kayıtları, yeniden denemeleri geriye itiyordu. Arka plana ayrılan tur artık sırayla zamanı gelen yeniden denemeyi ve genel katalog adayını seçer. Yerelde AppID 10, 20, 30, 40, 50 ve 60 için deneme sayısı 1'den 2'ye, bekleme 2 dakikadan 4 dakikaya ilerledi. Yeni hatalar AppID, hata kodu ve yeniden deneme zamanı ile kaydedilir. Önceki satırlarda hata kodu bulunmadığından tarihsel nedenler tek tek çıkarılamaz. Sağlayıcı reddi, erişim, kota, ağ ve Steam şema biçimi aynı `UNAVAILABLE` kullanıcı durumuna yol açabilir. Yerelde yeni gözlemlerin bir bölümünde Steam şeması `INVALID_PROVIDER_RESPONSE` olarak sınıflandırıldı. `EMPTY` yalnız doğrulanmış boş şema için kullanılır.

Baldur’s Gate 3 (54), Red Dead Redemption 2 (51) ve Marvel’s Spider-Man Remastered (78) için iki dilde Steam şemaları HTTP 200 döndü. Steam, PostgreSQL ve Game modülü toplamları eşleşti. Derlenmiş arayüzde tüm sayfalar iki dilde sayıldı. Sırasıyla 29, 12 ve 38 gizli başarımın açıklaması API'de kapalıydı. RDR2 ve Spider-Man, ilk geçerli paralel API gözleminden yaklaşık 13 ve 31 saniye sonra `AVAILABLE` oldu. BG3 bu gözlem başladığında hazırdı. Yerel Game'de henüz başarım kaydı bulunmayan God of War, sayfası tarayıcıda açıldıktan 6,1 saniye sonra `AVAILABLE` oldu. PostgreSQL ve Game modülünde 37 kayıt doğrulandı. Game backend paketi ve migration dahil 101 hedefli test geçti.

### Sağlayıcı ve durum izleme
- İşleyişi `game_achievement_sync` tablosunda `outcome`, `last_success_at` ve `next_attempt_at` üzerinden izleyin. Geçici hata mevcut tanımları korur. Son başarı tarihi şema senkronizasyonuna aittir. İsteğe bağlı global yüzdeler ve Türkçe çeviri kullanılabilir olduğunda güncellenir.
- Şema `ISteamUserStats/GetSchemaForGame/v2` ile İngilizce ve isteğe bağlı Türkçe alınır. Global yüzde `ISteamUserStats/GetGlobalAchievementPercentagesForApp/v2` ile alınır. Steam'in kısıtladığı veya kesin sonuç vermediği yanıtlar boş koleksiyon olarak kabul edilmez.

- Steam'in genel Web API sunucusu kullanılır. Şema isteği backend anahtarı gerektirir. Bu sunucuda global yüzde uç noktası anahtarsız yanıt verdi. Valve'ın günlük 100.000 çağrı sınırı anahtarın toplam trafiği için değerlendirilmelidir. [Steamworks ISteamUserStats](https://partner.steamgames.com/doc/webapi/ISteamUserStats?language=english) · [Steam Web API koşulları](https://steamcommunity.com/dev/apiterms)
- 14 Aralık 2026 salt okunur Steam kontrolünde The Witcher 3 (292030) için 78, Elden Ring (1245620) için 42, Cyberpunk 2077 (1091500) için 57 global yüzde satırı döndü. Bunlar şema veya LTZ kayıt sayıları değildir. Yetkili Steam anahtarının süreçte bulunmaması nedeniyle bu üç oyunun şema → PostgreSQL → Game API → tarayıcı akışı BLOCKED kaldı.
- Yetkili test ortamında doğrulama için bu üç App ID'nin `game_external_refs` satırlarından kanonik `game_id` değerlerini bulun. `game_achievement_sync` üzerinde `last_success_at` değerini, `game_achievement_definitions` üzerinde sağlayıcı ve harici kimlikleri kontrol edin. Ardından aynı kanonik kimliklerle `GET /api/v1/game/games/{gameId}/modules/ACHIEVEMENTS?contractVersion=2` yanıtını ve oyun detay panelindeki sayfalı listeyi karşılaştırın.

## 14 Aralık 2026 — GAME-11 yerel doğrulama ve Easter Eggs

Yerel Game konteynerinde `STEAM_WEB_API_KEY` zaten enjekte edilmişti. Önceki kontrolün çalıştığı host süreci bu anahtarı devralmamıştı. Pilot öncesi Game DB, Flyway V177'deydi. Katalogda 273.567 oyun, başarım tanımı tablosunda 0 satır vardı. Pilot ayrı HTTP portunda aynı Game DB'ye V178'i uyguladı. `ltz.game.achievements.sync.enabled=true` ve `ltz.game.achievements.sync.steam-app-ids=292030,1245620,1091500` yalnız bu üç App ID'yi etkinleştirdi. Filtre boş bırakıldığında mevcut kontrollü katalog taraması çalışır.

Steam şema uç noktası her oyun için hem İngilizce hem Türkçe HTTP 200 döndürdü. Gerçek yanıtın `availableGameStats.achievements` dizisi sayıldı. Steam'in global yüzde ucundaki `percent` alanı metin biçiminde de geldiği için ayrıştırıcı bu biçimi destekleyecek şekilde güncellendi.

| Oyun | Şema EN / TR | Game DB | Game API | Tarayıcı EN / TR | Global yüzde | Gizli |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| The Witcher 3 (292030) | 78 / 78 | 78 | 78 | 78 / 78 | 78 | 26 |
| Elden Ring (1245620) | 42 / 42 | 42 | 42 | 42 / 42 | 42 | 36 |
| Cyberpunk 2077 (1091500) | 57 / 57 | 57 | 57 | 57 / 57 | 57 | 21 |

Son Chromium kontrolü 5001 portundaki üretim frontend’i ve 5080 portundaki normal Gateway üzerinden yapıldı. Altı oyun-dil oturumunda ağ yanıtları gerçek Game servisinden geldi. Gizli açıklamalar API'de null, tarayıcıda spoiler etiketiyle geldi. İkon alanları üç oyunda da doluydu. Cyberpunk'ta Arachnophobia / Örümcek Fobisi örneği yerelleşti. Witcher 3 ve Elden Ring'de kaynak Türkçe isteği kimi başarımlarda İngilizce metin döndürdü.

Yerel katalogda aktif ve tek Steam eşlemesi olan 273.565 oyun bulunuyor. Varsayılan 15 saniye ve tur başına bir oyun, ağ süreleri hariç yaklaşık 47,5 günlük bir alt sınır verir. DEV günlük Steam bütçesi 20.000 çağrı ve arka plan payı %75. Katalog trafiği, üç çağrı gerektiren oyunlar ve hata beklemeleri süreyi uzatır. Yerel PostgreSQL'de katalog geneli aday sorgusunun tek ölçümü yaklaşık 142 ms sürdü. İlk üç oyunluk pilot ayrı JVM'de çalıştırıldı. Ardından yalnız yerel Game konteyneri test edilmiş JAR ile güncellendi. Normal Gateway üzerinden çalışan Game örneğinde senkronizasyon bayrağı açık ve üç App ID sınırı etkin. Diğer oyunların backfill'i için filtreyi boş bırakan ayrı bir yerel çalıştırma gerekir.

### Easter Eggs

Game modülünün v2 sözleşmesi Easter Eggs'i Community'nin türlü içerik API'sine yönlendiriyor. Community'nin mevcut genel paylaşım formu `contentType` ve `title` göndermediği için o formdan oluşturulan oyun gönderileri `EASTER_EGGS` filtresine girmiyor. Game DB'de Easter Egg tablosu bulunmuyor. Yerel Gateway üzerinden Witcher 3, Cyberpunk 2077, RDR2 ve Spider-Man Remastered için görünür türlü içerik sayısı 0 döndü. Game paneli artık mevcut Community paylaşım ucuna kanonik oyun kimliği, `EASTER_EGGS` türü, başlık ve kaynaklı düz metin gönderiyor. İçerik sahibi, yayımlanma tarihi ve varsa görseller mevcut sözleşmeden gelir. Kategori, konum, keşif yöntemi, sürüm ve dil bilgisi yazarın düz metninde belirtilebilir. Kaynak doğruluğunu otomatik tasdik eden bir yayın kaydı veya `gameId + kaynak` benzersizlik kuralı mevcut yazma sözleşmesinde yoktur. Yetkilendirme, görünürlük ve yayımlama kotası Community'nin mevcut sözleşmesine bağlı. Liste başlık, özet ve görselleri kullanıcı açana dek gizli tutuyor.

Steam ve IGDB belgelerinde katalog geneline yönelik bir Easter Egg veri alanı bulunamadı. Geliştirici sayfaları tekil doğrulama için elverişli. MediaWiki API erişimi her sitenin içerik lisansından ayrı değerlendirilir. Örneğin PCGamingWiki, aksi belirtilmedikçe ticari olmayan ve aynı lisansla paylaşım koşullarını uyguluyor. Üretim için izinli toplu sağlayıcı seçilemediği için Community üzerinden kullanıcıların kendi sözcükleriyle, HTTPS kaynak vererek yayımlaması desteklendi. Kaynak gösterimi otomatik editoryal doğrulama anlamına gelmez. [Steamworks](https://partner.steamgames.com/doc/webapi) · [IGDB](https://api-docs.igdb.com/) · [PCGamingWiki lisansı](https://www.pcgamingwiki.com/wiki/PCGamingWiki:Copyrights) · [MediaWiki lisans notları](https://www.mediawiki.org/wiki/API:Licensing)

Yayımlamadan önce incelenebilecek adaylar

- Cyberpunk 2077 (1091500), Update 2.0 içindeki gizli Arasaka Tower 3D kabini. [GamesRadar](https://www.gamesradar.com/cyberpunk-2077s-20-update-adds-an-arcade-shooter-thats-basically-doom/)
- The Witcher 3 (292030), Skellige'deki Game of Thrones göndermesi. [PC Gamer](https://www.pcgamer.com/tyrion-lannisters-dead-body-is-an-easter-egg-in-the-witcher-3/)
- Red Dead Redemption 2 (1174180), Hani’s Bethel UFO karşılaşması. [Stevivor](https://stevivor.com/guides/red-dead-redemption-2-ufo-guide-solve-a-crazy-mystery/) · [RDR2.org](https://www.rdr2.org/wiki/easter-eggs/4/)

Üç aday tarayıcıdaki Game formundan, fixture RSA/JWKS kullanan ayrı Community örneğine yayımlandı. Üç POST 201, üç kanonik liste 1, her çapraz oyun detayı 404 döndürdü. Geçici Community PostgreSQL'de her oyun için bir `EASTER_EGGS` satırı görüldü. Başlık yalnız spoiler etkileşimi sonrasında göründü ve HTTPS kaynak bağlantısı eşleşti. Bu doğrulamada oyun kimliğini çalışan Game Service doğruladı. Yazma isteği yalnız tarayıcı testinde izole örneğe yönlendirildi. Geçici veritabanı temizlendi. Normal Community ortamında gerçek hesapla yayımlama ve görünür içerik bulunması ayrı doğrulamadır.

## Bilinen durumlar

- Windows'ta `core.autocrlf=true` ise SQL migration dosyaları CRLF kalır ve 8 migration testi kırmızı çıkar (kod hatası değil, Linux CI'da yok). `.gitattributes` (`*.sql text eol=lf`) bunu çözer; eski checkout'ta migration klasörünü silip `git checkout -- <klasör>` ile LF'e çevir.

## 11 Aralık 2026 — GAME-26 tam entegrasyon turu (altı katılımcı, kod hazır, bayrak KAPALI)

- Koordinatör altı zorunlu katılımcıya genişledi: Library, Review, Community, Content, **Event, LFP**. `GameIdentityCoordinationProperties.REQUIRED_PARTICIPANTS` ve `application.properties` (`urls.event-service`, `urls.lfp-service` = mevcut `EVENT_SERVICE_URL`, `LFP_SERVICE_URL`) güncellendi; yeni ENV yok.
- Katılımcı kümesi operasyon başına dondurulur; eski dört katılımcılı operasyonlar kendi kümeleriyle kurtarılır (testli: `operationStartedWithTheLegacyFourParticipantSetIsRecoveredWithItsOwnPersistedSet`). Yeni migration gerekmedi.
- Doğrulama: Game `-Pci verify` 856 test PASS. Sekiz servisli yalıtılmış gerçek koşu (`node ops/game26-integration.mjs`): gerçek kayıt/OTP/login + Gateway; son tam koşu (A–J, tek koşu) 406/406 PASS; yükseltme (J) dahil.
- Bayrak varsayılan false kalır. Etkinleştirme: sahip incelemeleri ve DEV onayı bekliyor. Ayrıntı, runbook ve geri alma: `docs/service-docs/docs-Game Service/GAME-26-Final-Denetim-ve-Devir.md`.

## 11 Aralık 2026 — GAME-26 final denetimi ve sertleştirme

- Koordinatör bağımsız incelendi; düzeltmeler: COMMITTED sonrası `game_rating_projection` ve DLC üst bağlantılarının sıfırlanması, başlangıçta geçici DB hatasının 503'e çevrilmesi, sürücüde beklenmeyen hatada `COORDINATOR_ERROR` ile iptal, bayrak açıkken dört zorunlu katılımcının doğrulanması, katılımcı adreslerinin `*_SERVICE_URL`'den okunması, teslim/kurtarma zamanlamasının DB saatine taşınması (JVM/DB saat karışımından doğan flaky test), tekrarlayan teslim hatası için WARN.
- Doğrulama: Game `-Pci verify` 854 test, Checkstyle 0, PMD 0, coverage kapısı PASS. Gerçek Auth + Game + Library + Review + Community + Content (izole PostgreSQL) çok servisli koşu 63/63 PASS; kullanıcı/admin token'ları fixture imzalıdır (gerçek login değil). Sonar, pre-push, lint-ratchet ve eski şemadan yükseltme NOT RUN.
- Bayrak (`ltz.game.identity.coordination.enabled`) varsayılan false kalır; (Bu madde tam entegrasyon turuyla aşıldı: Event ve LFP artık katılımcı; yukarıdaki bölüme bak.) Ayrıntı, runbook ve devirler: `docs/service-docs/docs-Game Service/GAME-26-Final-Denetim-ve-Devir.md`.

## 10 Kasım 2026 — Katalog yaşam döngüsü: görünürlük, hız, Steam yedeği, tüm mağazalar, TR, +18 (kod hazır, DEV'e uygulanmadı)

- **Kapsam:** Steam durum kolonları (`games.free`, `coming_soon`, `adult`, `delisted_at`) V31'e, fiyat kaynağı kısıtı (ITAD+STEAM) V173'e taşındı (kullanıcı onaylı tek seferlik migration kuralı istisnası; yeni migration yok; checksum değişti); `SteamReleaseStatusService` (erken erişim, ücretsiz,
  yakında, +18, mağazadan kaldırılma iki ardışık gözlemle, Steam tür kayması koruması); `SteamTypeClassificationService` (IGDB'yi beklemeden `type=0` ana oyun,
  `type=4` DLC; terimler `SteamTermMapper` ile yalnız mevcut kodlara); `CatalogClassificationService` IGDB uzlaştırması (`IGDB_TYPE_CHECK`, IGDB kanıtı Steam
  türünün ve terimlerinin yerini alır); `DlcParentService` toplu Steam bağlama (100 DLC/istek) ve IGDB'siz mod; `CatalogImportService` `sync-interval` (dev 1 sa,
  canlı 15 dk); `SteamRequestBudget` önceliği (`ProviderPriority`: arka plan taramaları günlük payın %75'inde durur, sayfası açılan ve sıcak işler sürer);
  DLC fiyatları; ITAD'de tüm mağazalar (`capacity=5` kalktı, `ItadRequestLimiter` 5 dk'da ≈850 istek); TR/TRY pazarı; `includeAdult` filtresi; dump'ta fiyat
  verisi yok; `ops/game-freshness-report.mjs`.
- **Doğrulama:** backend modül testleri, ops testleri (`node --test`) ve frontend birim testleri PASS (sayılar son rapor mesajındadır). DEV dağıtımı, birleşik V176
  uygulaması ve Sonar taraması bu kayıtta YAPILMADI (ayrı onay gerekir).
- **IGDB ticari kullanım (kullanıcı işi):** ücretsiz kullanım yalnız ticari olmayan uygulamalar içindir; ticari lansman öncesi IGDB (Twitch) ile ortaklık/şartlar
  görüşülmelidir. Sistem IGDB'siz tam çalışır (Steam yedeği tür, terim, tarih, DLC ana oyun bağlama sağlar); canlıda ortaklık gelene kadar IGDB anahtarı boş
  bırakılabilir, kod değişikliği gerekmez. Resmî metin okunamadı; ikincil kaynaklara dayanır.
- **Türkiye (TRY):** ITAD TR için tüm teklifleri TL döndürür; Fanatical, Humble, GameBillet, IndieGala, DLGamer sabit kurla dönüştürülmüş (TRY/USD ≈50,2),
  Epic, GOG, GreenManGaming bölgesel fiyat verir. Steam Türkiye'de USD ile sattığından ITAD'in "Steam TRY" satırı gösterilmez ve Steam doğrudan fiyatı TR için
  alınmaz. Arayüzde şeffaflık notu görünür. ITAD atıf satırı eklenmez (ürün kararı).
- **Bilinen sınırlar:** "En düşük seçenek" kuralı bazı pazarlarda üst sürümü (Edition) gösterebilir. +18 onay kutusu yaş doğrulaması değildir (içerik/yaş politikası
  ayrı ürün/hukuk kararı). Mağazadan kaldırılmış oyun kaydı korunur; yeniden tanınırsa işaret kalkar. Sıcak olmayan oyunların release-status taraması Steam kotası %75'e
  ulaşınca durur (sıcak ve sayfası açılan oyunlar sürer).
- **Kilit çakışması (deadlock) düzeltildi:** Postgres günlüğünde katalog işlerinin oyun satırı kilidi (`lockCatalogGames`, eskiden `for update`) ile fiyat yenilemesinin `game_price_refresh_state` yazımı çakışıyordu: fiyat satırı `games`'e yabancı anahtarla bağlı olduğundan yazarken oyun satırında anahtar paylaşım kilidi tutar. Kilit `for no key update` yapıldı (anahtar paylaşımıyla çakışmaz; oyun güncellemeleri zaten bu kilidi alır). `CatalogLockCompatibilityTest` eski kilitle kırmızı, yenisiyle yeşildir. Katalog taraması (`SteamGameProvider.catalog`) saniyede-1 bütçe beklemesini diğer işler gibi yeniden dener.
- **Gateway gecikmesi (Game dışı):** Game servisine doğrudan liste isteği ≈135 ms (p50), api-gateway üzerinden ≈350 ms; aradaki ≈220 ms gateway katmanındadır ve Game'in sahibi olmadığı bir servistedir.
- **Liste sorguları (11 Kasım 2026, 264 bin oyun, fiyat dolumu bittikten sonra ölçüldü):** karışık yükte (sayfalama, sıralama, arama, tür, indirim) Game servisine doğrudan p50 110 ms / p95 139 ms; api-gateway üzerinden p50 329 ms / p95 358 ms (gateway payı ≈220 ms, Game dışı). Tür filtresi önceden 500-650 ms'ydi: parametreli `(:bayrak = false or exists(...))` kalıbı ve `EXISTS` yazımı planlayıcıyı 168 bin tek tek aramalı iç içe döngüye düşürüyordu. `GameDiscoveryRepository` artık yalnız etkin filtrelerin sabit parçalarını birleştirir ve tür/platform/dil/indirim filtrelerini `IN (alt sorgu)` ile yazar (hash yarı-birleşimi, tür ≈80-120 ms, indirim ≈65 ms). İndeks gerekmedi (kapsayan indeks denendi, kazanç yok).
- **ITAD kotası ve kademe payı (DEV gözlemi, 11 Kasım 2026):** DEV anahtarı ekip tarafından paylaşılır; kota yetmeyince ITAD 429 + `Retry-After` döner ve servis tüm pazarlar için o süre kadar yeni istek atmaz (`PRICE_LOCAL_THROTTLE`, hata sayılmaz). Aday sıralaması sıkı öncelikliyken sıcak kademe (≈198 bin çift, 20 dk) tüm kapasiteyi yiyip ılık ve soğuk oyunları aç bırakıyordu; adaylar artık kademeler arasında paylaştırılır (sıcak %40, ılık %30, soğuk %30). Kota yetmezse gerçek yenileme aralıkları hedeften uzar; canlıda ITAD 429 sayısı ve tazelik raporu izlenir, gerekirse önce soğuk süre uzatılır, sonra pazar sayısı azaltılır (yapılandırma).
- **GAME-24 fiyat tazeliği (12 Kasım 2026, S1–S7):** Oyun sayfasındaki "fiyatın güncelliği doldu" mesajının kaynağı yenilemenin yetişememesiydi (DEV'de pazar başına ≈125 bin oyun bayat; ITAD ≈160-220 istek/5 dk'da 429 verir; saatte ≈1,25 milyon oyun-fiyatı gerekir). Yapılanlar: (S1) 429 ve istek telemetrisi, `ops/game-freshness-report.mjs` kırılımı; (S2) arayüzde bayat fiyat "güncel olmayabilir" etiketiyle gösterilir; (S3) 429/yerel kısıtlama/ITAD bloğu oyunu `FAILED` yazmaz, zehirli parti ikiye bölünerek ayıklanır, `next_attempt_at` boş kalmaz; (S4) `ItadRateProperties` ile ayarlanabilir, uyarlamalı (AIMD) limitleyici, DEV limiti 150/30, `floor` 90; (S5) düşen sayfa-açılışı ipucu en çok iki kez yeniden kuyruğa alınır; (S6) eşlemesiz AppID 24 saat önbellekte, `NO_OFFER` aralığı 6 katı, boş kademe payı devredilir; (S7) arka plan yenilemesi talebe göre (ABD, TR + okunan en çok 3 pazar; V176 `game_price_market_demand`). **Bilinen sınır:** ITAD eşlemeleri yalnız bellekte tutulur; her yeniden başlatma ≈1300 `lookup` isteğini yeniden harcar (S8 adayı: eşlemeyi veritabanında kalıcı tutmak). Etkin olmayan pazarlarda STALE beklenen davranıştır. Paylaşılan DEV anahtarında başka makinenin 429'u bizim limitimizi haksız yere düşürmez (küçük gözlemde 429 limiti değiştirmez), yalnız `Retry-After` bloğu geçerli olur.
- **Yetişkin içerik (+18) kapısı (12 Kasım 2026):** `includeAdult=true` yalnız Auth'un imzaladığı access token'daki boolean `adult_verified=true` iddiasıyla uygulanır (`AdultAccess` + `AdultAccessArgumentResolver`, merkezi güvenlik katmanı; controller JWT okumaz). Kapalı varsayılan: anonim, iddiasız, `false` ve boolean olmayan değer yetkisiz sayılır ve sessizce yok sayılır (`includeAdultApplied=false`, hata yok). Yalnız `/games` ve `/games/search` kapıdadır; popüler liste, detay, `batch`, Library ve Review okumaları etkilenmez. İddia adı `adult_verified` değişirse Auth `TokenClaims.ADULT_VERIFIED`, bu sınıftaki sabit ve `docs/api.md` birlikte değişir. Geri almada ≤60 sn gecikme kabul edilmiştir (`ver` artırılmaz). `includeAdult` istenen yanıtlarda `Cache-Control: private, no-store` + `Vary`. **Dağıtım uyarısı:** Auth iddiayı yazmadan bu Game sürümü dağıtılırsa +18 kutusu herkes için boş döner. **Canlı doğrulandı (12 Kasım 2026, yerel ltz-dev, Gateway :5080):** anonim `includeAdult=true` → `200`, `includeAdultApplied=false`; `includeAdult` yanıtında `cache-control: no-store, private` ve `vary: Authorization, Cookie` Gateway'den değişmeden geçiyor; çerezli (`ltz_access`) GET Gateway'de CSRF istemiyor (sahte token Game'e ulaşıp `401` alıyor, aynı çerezle POST `403 CSRF_TOKEN_INVALID`). **Girişli uçtan uca canlı doğrulandı (12 Kasım 2026, yerel ltz-dev, gerçek Auth + Gateway + Game, kullanıcı onayıyla `.env.dev`'den yalnız dev hesap parolası kullanıldı):** (1) tier A hesap yaş beyanında `403 STEP_UP_REQUIRED` aldı; (2) TOTP ile güvenilir (tier B) yapılan hesap `POST /account/age-verification` ile `204` aldı; (3) token yenilenmeden `includeAdultApplied=false` kaldı (≤60 sn gecikme beklenen davranış); (4) `session/refresh` sonrası token'da `adult_verified: true` göründü, `/me` `adultVerified=true`, `GET /games?includeAdult=true` `includeAdultApplied=true` döndü ve toplam 189.153 → 199.537 oldu (10.384 yetişkin oyun); ilk 100 kayıtta `adult=true` görüldü; (5) `includeAdult` gönderilmeyince yetişkin içerik gelmedi; `/games/popular` kapı dışı kaldı; (6) `DELETE /account/age-verification` ve yenilemeden sonra claim kalktı ve `includeAdultApplied=false` döndü. Hesap sonunda eski haline döndürüldü (TOTP kapatıldı, aktif yaş doğrulaması yok). **Yönetici geri alma (Auth V67, canlı doğrulandı 12 Kasım 2026, `main`'de):** yönetici `POST /api/v1/auth/admin/accounts/{id}/age-verification/revoke` ile geri alınca eski token ≤60 sn yetkili kalır, `session/refresh` sonrası claim kalkar ve `includeAdultApplied=false` döner; kullanıcı yeniden beyan etmeye çalışırsa `403 AGE_VERIFICATION_BLOCKED`, sıradan kullanıcı yönetici ucuna `403`; `lift-block` sonrası yeniden beyan `204` ve claim yeniden `true` olur. Game için değişen bir şey yoktur: claim yine yalnız doğrulanmışken boolean `true` gelir. Review frontend'i `main`'e girdi (PR #126). **Kapsam dışı kaldı:** tarayıcı arayüzü (kutu, ipucu) elle denenmedi.
- **Geri alma:** kaynağı STEAM olan tür ve terimler tek SQL ile geri alınır: `update games g set game_type='UNKNOWN', parent_game_id=null from game_metadata_provenance p
  where p.game_id=g.id and p.field='GAME_TYPE' and p.source='STEAM'` ve ilgili `STEAM_TYPE` işaretleri silinir; `ltz.game.catalog.steam-type.enabled=false` yedeği kapatır.

## 15 Kasım 2026 — Game Sonar raporu (14 Kasım 21:57) düzeltmeleri

- Rapordaki 85 açık kod kokusu (58 ana kod, 27 test) kodda giderildi: tekrarlanan sabitler (`SteamTermMapper`, `IgdbDetailSource`, Steam istemcileri), bilişsel karmaşıklık (`DescriptionLanguage`, `DlcParentService`, `GameRefreshProperties`), iç içe üçlü işleçler (`pause` yardımcıları), kendi çağrısı `@Transactional` (`CatalogImportService.resume`), kullanılmayan alan/metot, döngüde regex, `record` adlı metot, `null` yerine boş liste, test lambdalarında tek fırlatan çağrı. Davranış değişmedi.
- `ITGamePriceLivePilot` içindeki `Thread.sleep(1200)` kaldırıldı: hız sınırını `ItadRequestLimiter` uygular. Canlı pilot bu değişiklikle çalıştırılmadı (NOT VERIFIED).
- Maven `services/game-service verify`: 806/806 test, Checkstyle, PMD ve merkezi coverage kapısı PASS. Sonar yeniden taraması bu kayıtta yapılmadı (NOT VERIFIED).

## 7 Kasım 2026 — Game Sonar düzeltmeleri

- Gerçek Sonar analizinde Game'in 42 açık bulgusu kapandı: bug, vulnerability ve
  code smell 0. Sonar coverage %91,5, duplication %1,9. Proje geneli kapı diğer
  servislerdeki 88 yeni bulgu nedeniyle FAIL; bu çalışma yalnız Game'i düzeltir.
- Maven `services/game-service verify`: 429/429 test, Checkstyle, PMD ve merkezi
  coverage kontrolü PASS. JaCoCo LINE %98,05; değişen executable satırlar %98,91.
  Sonar coverage ölçümü dalları da kapsadığından LINE oranıyla aynı değildir.
- Mevcut eşzamanlılık testi admin başlığının katalog tarafından ezilebildiğini
  yakaladı. Katalog, manuel alan bilgisini okumadan önce eşlenmiş oyun satırlarını
  kimlik sırasıyla kilitler; 13 eşzamanlılık testi PASS.
- Review puan istemcisinin yolu `ltz.game.rating.summary-path` üzerinden verilir;
  varsayılan `/internal/v1/games/rating-summaries` korunur. Özel yolun bearer
  yetkilendirmesi ve sayfalama parametrelerini koruduğu test edilir.
- Canlı pilotlar `ITGameProviderLivePilot` ve `ITGamePriceLivePilot` adlarıyla
  yalnız açık pilot komutunda çalışır; standart Surefire testlerine dahil olmaz.
  Pilot runner testleri 3/3 PASS. Pre-push bu doğrulamada çalıştırılmadı.

## 7 Kasım 2026 — sağlayıcı ve web kabulü

- Gerçek IGDB pilotu normal test setinden bilerek ayrıdır (sınıf adı
  `ITGameProviderLivePilot`); `node ops/game-provider-pilot.mjs --allow-env-files`
  yalnız kullanıcı o oturumda `.env` / `.env.dev` okumasını onayladıysa çalıştırılır.
  Sadece sağlayıcı değişkenleri ayrıştırılır; secret çıktı/argv/dosyaya yazılmaz.
  Test geçici PostgreSQL kullanır; gerçek DEV/prod DB'ye bağlanmaz.
- Gerçek Auth/Gateway/Game: `node ops/game-auth-e2e.mjs`, yalnız sentetik hesaplar,
  geçici PostgreSQL/Mailpit, üretilen anahtarlar ve temizlenen süreçler. 8/8 PASS;
  HTTP CookieJar kullanır, tarayıcı Secure-cookie/HTTPS deploy kabulü değildir.
- ITAD anahtarı izin verilen iki ENV'de de yok; canlı ITAD NOT VERIFIED. Şablon ve
  Compose aktarımı önceden onaylıdır; gerçek ENV bu görevde değiştirilmez.
- Web yazmaları mevcut CSRF sözleşmesini kullanır; otomatik POST tekrarı yoktur.
  409 taslağı korur; mutation sonucu belirsizken yeniden göndermeden önce durum
  kontrol edilir. Rol/sahiplik için backend denetimi esastır.

- Son Game kapısı: 427/427, LINE %97,96, değişen %90 (9/10), yeni kalite ihlali 0,
  Trivy HIGH/CRITICAL 0; BACKEND TEST CHECK PASSED. Frontend lint/typecheck PASS,
  395 PASS/1 mevcut SKIP, Chromium 5/5 PASS, frontend Trivy PASS.
  Kanıtlar: `logs/game-remaining-verify.log`, `logs/game-remaining-browser-final.log`,
  `logs/game-remaining-unit.log`, `logs/game-web-dependencies.log`.

## 7 Kasım 2026 — ITAD canlı fiyat pilotu güncellemesi

- Önceki anahtar eksikliği giderildi: kullanıcının açık yazma talimatıyla yalnız
  .env.dev içine ITAD_API_KEY eklendi. Dosya ignore edilir; secret raporlanmadı.
- `node ops/game-provider-pilot.mjs --allow-env-files --itad` gerçek ITAD adaptörü,
  geçici PostgreSQL, güvenlik filtreleri etkin fiyat API'si ve TTL tekrar turuyla PASS.
  Diğer sağlayıcı anahtarları bu sürece aktarılmaz; normal testler dış ağa çıkmaz.
- Gerçek sözleşme düzeltmeleri: `/lookup/id/shop/61/v1`, resmî `https://itad.link`
  host'u ve TR/TRY varsayılanı. Affiliate URL korunur; benzer host/userinfo/HTTP
  reddedilir. Yanlış para birimi halen hata; kur dönüşümü yoktur.
- Anahtar erişimi ve yerel pilot, ticari kullanım onayı veya DEV/prod dağıtım kabulü değildir.

- ITAD düzeltmeleri sonrası son merkezi Game koşusu: 428/428, LINE %97,96,
  değişen satırlar %94,12 (16/17), baseline/yeni ihlal/Trivy PASS;
  BACKEND TEST CHECK PASSED (`logs/game-itad-verify.log`). Frontend lint/typecheck
  PASS, 395 PASS/1 mevcut SKIP; sağlayıcı çalıştırıcı testleri 3/3 PASS.

## 7 Kasım 2026 — DEV runtime kabulü

Kullanıcının açık başlatma talimatıyla bütün LTZ DEV Compose servisleri açıldı:
20 konteyner çalışıyor, 18/18 Java health UP. Güncel Game JAR hash'i ve ITAD
anahtarının .env.dev ile eşleşmesi gizli değer yazdırılmadan doğrulandı. Gerçek
Gateway katalog/durum okuması 200; fiyat okuması TR/TRY için UNAVAILABLE: mevcut
2 aktif oyunun hiçbirinde Steam MAIN_GAME referansı yok (aday ve teklif sayısı 0).
Gerçek fiyat kabulü önceki geçici DB ITAD pilotunda PASS; tekrar edilmedi.
Mevcut volume'lar korundu; kalıcı test kaydı veya manuel DB onarımı yapılmadı.
Kanıt: `logs/ltz-game-dev-check.log`, `logs/ltz-dev-runtime-health.json`.

## 11 Aralık 2026 — GAME-26 kimlik koordinasyonu (kod hazır, bayrak KAPALI)

- **Sonar durumu:** 15 Kasım Sonar düzeltmelerinden sonra kullanıcı pre-push (`SAFE TO COMMIT`) ve Sonar'ı çalıştırdı; Game kendi servisi açısından temiz geçti. Bu kayıttan sonraki GAME-26 kodu için Sonar yeniden taraması YAPILMADI (NOT VERIFIED).
- **Kapsam:** Game koordinatör olarak iki aşamalı prepare/finalize protokolünü uyguladı (`GameIdentityCoordinator`, `AdminGameIdentityService`, migration V177: `game_identity_operations`, `game_identity_operation_participants`). Katılımcılar Library, Review, Community, Content; Game'in kendi 6 referans tablosu yerel sayılır. Performance katılımcısı iptal edildi.
- **Varsayılan KAPALI:** `ltz.game.identity.coordination.enabled=false`. Kapalıyken eski koruma aynen sürer (gerçek reassign/split → 409 `FOREIGN_REFERENCE_SAFETY_UNVERIFIED`). Açmak ekip kararıdır; açmadan önce Event (`events.game_id`), LFP (`lfp_listings.game_id`) ve Recommendation referansları katılımcı DEĞİL olduğundan bu boşluk kabul edilmeli ya da kapatılmalıdır.
- **Zamanlanmış işçi bayraktan bağımsız çalışır** (`worker=true`): takılı PREPARING operasyonları ABORTED yapar, bekleyen finalize çağrılarını yeniden dener. Kapalıyken yapılacak iş yoktur.
- **Yerel yazıcı korumaları:** `DeveloperGrantService`, `DeveloperContentService`, `GameModuleService`, `GameFeedbackService` yazımdan önce `GameIdentityLocalGuard` ile aynı advisory kilidine bakar; hazırlık sürerken 409 verir.
- **API:** `GameIdentityService.reassign/split` artık paket-içi (package-private); HTTP girişi yalnız `AdminGameIdentityService` üzerindendir.
- **Doğrulama:** izole PostgreSQL üzerinde hedefli Game testleri (koordinasyon 21, katılımcı istemcisi 7, migration) geçti; tam `-Pci verify` sonucu için son rapor mesajına bakın. Gerçek Auth + Game + katılımcılar ortak kabulü ve DEV dağıtımı NOT VERIFIED.
- **Dağıtım notu:** V177 yalnız yeni tablolar ekler; geri alma, Game imajını önceki etikete almak ve tabloları bırakmaktır (bayrak kapalıyken tablolar boştur).

### GAME-26 DEV durumu (12 Aralık 2026)

Sekiz servis DEV'e dağıtıldı; `GAME_IDENTITY_COORDINATION_ENABLED=true` yalnız DEV `.env.dev`'de. Kaynak varsayılanı `false`. Gerçek DEV kabulü 17/17 PASS; sahip incelemeleri bekliyor. Ayrıntı: `docs/service-docs/docs-Game Service/GAME-26-Final-Denetim-ve-Devir.md` §8.

- 2026-12-12: Koordinatör kilit zaman aşımı artık 503 `GAME_IDENTITY_COORDINATION_UNAVAILABLE` verir. PostgreSQL `55P03`, Spring JDBC'de `CannotAcquireLockException` değil
  `UncategorizedSQLException` olarak gelir; `GameIdentityOperationRepository` bunu dönüştürür. Performance katılımcı değildir (Alper kararı, ADR 0002).
