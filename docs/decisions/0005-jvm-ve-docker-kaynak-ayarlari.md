# ADR 0005 — JVM ve Docker kaynak ayarları

Durum: **UYGULANDI (yerel geliştirme).** Üretim ayarı öneridir; sunucu seçimi ekip kararıdır.
Tarih: 2026-12-20 · Öneren: Alper · Etkilenen sahipler: tüm servis sahipleri (Alper, Hamza, Kerem, Nisa, Umut).
İlgili: `docker-compose.yml` (`x-java*` anchor'ları), `docker-compose.small-server.yml`, `docker-compose.profiles.yml`, `ops/ops.md`.

## 1. Sorun

17 servis + gateway + PostgreSQL boşta 9-12 GiB bellek kullanıyordu. Konteynerlerde sınır yoktu; her JVM makinenin
16 CPU'sunu ve belleğin dörtte birini (~3,9 GiB) kendi heap tavanı sayıyordu. 8 GB'lık bir sunucuda sistem açılamıyordu.

## 2. Analiz

- Belleğin çoğu canlı nesne değil, JVM'in makine boyuna göre kurduğu yapılardı: NMT ile 464 MB ayrılmışken süreç
  821 MB tutuyordu; aradaki ~340 MB glibc'nin geri vermediği boş bellekti.
- Game, çevrilecek açıklama kalmadığında da 800 ms'de bir ~770 ms süren aday sorgusunu çalıştırıyor, PostgreSQL'i
  %50-100 CPU'da tutuyordu. Katalog araması da her istekte bütün kataloğu sayıyordu.

## 3. Seçenekler

| Seçenek | Sonuç | Karar |
| --- | --- | --- |
| Serial GC + 2 CPU görünürlüğü + heap tavanı + yerel bellek iadesi | Servis başına boşta %41-53 daha az bellek, p95 aynı | **Alındı** |
| Yalnız C1 derleyici | %10 daha az bellek; gateway p95 +%33, hardware +%12 | Yalnız küçük sunucu katmanında, gateway/auth/game hariç |
| Shenandoah | Yük sonrası en iyi iade; boşta %16 daha çok bellek, açılış +%17 | Ret |
| G1 + periyodik toplama | Boşta Serial'dan ağır; görsel patlaması sonrası 270-480 MB'a iner | Ret |
| `UseCompactObjectHeaders`, `MALLOC_ARENA_MAX=2` | ~10 MB, ölçüm gürültüsü içinde | Alınmadı |
| Konteyner başına 1 CPU | Açılış +%94 | Ret |
| gateway ve postgres'e 2 CPU sınırı | Tam yükte istek/sn yarıya indi | Ret, sınır kaldırıldı |
| Bütün servislere aynı heap (192 MB) | 12 MP görsel "geçersiz" diye reddedildi | Ret, servis sınıfları kullanıldı |
| `ExitOnOutOfMemoryError` | Tek bozuk yükleme servisi düşürebilir | Alınmadı |
| Ayarları Dockerfile ENTRYPOINT'e gömmek | 18 dosyada tekrar; ortam başına yeni imaj | Ret |
| `JAVA_TOOL_OPTIONS` | Yeni ENV değişkeni; konteynerdeki her java sürecine uygulanır | Ret |

## 4. Karar

1. JVM bayrakları ve sınırlar ana `docker-compose.yml` içinde, YAML anchor'larıyla (`x-java`, `x-java-standard`,
   `x-java-image`) tek yerde tanımlıdır; düz `docker compose up --build -d` bu ayarlarla açılır. İmajlar ve Dockerfile'lar
   değişmez. (İlk uygulamada ayrı `docker-compose.resources.yml` dosyasıydı; ek `-f` veya `COMPOSE_FILE` gerektirdiği
   için 2026-12-20'de ana dosyaya taşındı.)
2. Heap tavanı servis sınıfına göre verilir:

| Sınıf | Servisler | Xms/Xmx | Konteyner sınırı |
| --- | --- | --- | --- |
| standart | mail, library, review, social, lfp, event, performance, admin, notification | 64/192 MB | 512 MB |
| standart + Python yardımcısı | recommendation | 64/192 MB | 640 MB |
| görsel | user, messaging, community, content, hardware | 64/512 MB | 896 MB |
| gateway | api-gateway | 32/128 MB | 448 MB |
| auth (Argon2) | auth | 64/256 MB | 640 MB |
| game (büyük sağlayıcı yanıtları) | game | 96/512 MB | 1 GB |
| PostgreSQL | postgres | - | 1 GB |

3. 8 GB'lık sunucu için `docker-compose.small-server.yml` üste eklenir: C1 ve tek seferde bir görsel.
4. Sistemin bir bölümünü başlatmak için `docker-compose.profiles.yml` isteğe bağlıdır; varsayılan başlatma değişmez.

## 5. Ölçüm

İzole yığın: 18 Java + PostgreSQL, 209 bin sentetik oyun, gateway üzerinden oturumlu karışık okuma ve 12 MP görsel yükleme.
Yük üreteci aynı makinededir; sayılar karşılaştırma içindir, üretim kapasitesi değildir.

| Tüm sistem | Önce | Sonra |
| --- | --- | --- |
| Boşta bellek (anon) | 9362 MiB | 4685 MiB |
| 180 istek/sn altında en yüksek bellek (anon) | 11057 MiB | 6226 MiB |
| 180 istek/sn'de p50 / p95 / p99 | 3,9 / 132,9 / 337,1 ms | 3,9 / 11,4 / 18,8 ms |
| 180 istek/sn'de CPU | 4,37 çekirdek | 1,99 çekirdek |
| 18 servisin birlikte açılışı | 34,5 sn | 24,4 sn |

Gecikme ve CPU kazancının kaynağı Game sorgu düzeltmeleri, bellek kazancınınki JVM ayarlarıdır.

8 GB sunucu benzetimi (uygulama grubuna 6,4 GiB, 4 CPU, takas yok):

| Ayar | Sonuç |
| --- | --- |
| Önceki | Açılamadı; 6 servis bellek yetersizliğinden öldü |
| Varsayılan ayar | 180 istek/sn'de çalıştı; tam yük + yüklemede user-service öldü |
| Varsayılan + `small-server.yml` | Açılış 55-57 sn. Fazları 5 dakikalık koşuda 180 istek/sn p95 11 ms; tam yük + 3 yükleyicide 1.045 istek/sn, p95 79 ms. Bellek tepesi 5,6 GiB / 6,4 GiB, OOM ve yeniden başlama yok |

Yeniden ölçüm (2026-12-20, ayarlar ana `docker-compose.yml`'ye taşındıktan ve Sonar/Social düzeltmelerinden sonra, aynı
parametrelerle iki koşu): boşta 4767 / 4770 MiB, 180 istek/sn'de tepe 6274 / 6243 MiB, p95 12,6 / 12,4 ms, açılış
28,4 / 29,3 sn, OOM ve yeniden başlama yok. Bellek korunmuştur. Gecikme ve açılıştaki ~%10-20 fark kod kaynaklı değildir:
bu çalışmada koduna dokunulmayan servislerin p50'si ortalama %10,4, değişen servislerinki %8,2 arttı; fark makinedeki
eşzamanlı yükle (açık frontend ve canlı yığın) açıklanır.

## 6. Java 25 AOT Cache

Yalnız performance-service'te denendi; yaygınlaştırılmadı. Aynı JVM ayarları, 3 tekrar, ortanca:

| Ölçüm | Cache yok | AOT cache |
| --- | --- | --- |
| Hazır olma | 4.416 ms | 2.505 ms (%43 kısa) |
| Bellek boşta / yük / tepe (MiB) | 288 / 352 / 375 | 310 / 350 / 371 |
| p95 / istek/sn | 13,3 ms / 948 | 13,4 ms / 961 |
| İmaj içindeki cache | - | +152 MB |
| Derlemeye ek süre | - | eğitim 48 sn + katman 14 sn |

Flyway boş ve dolu veritabanında çalıştı; geçerli belirteç 200, belirteçsiz ve bozuk imzalı istek 401 döndü.

Gerekçe: bellek kazancı yok. Cache aynı JVM sürümü, ayarı ve jar ile üretilmek zorundadır; eğitim koşusu PostgreSQL ve komşu
servis ister. Bu, her servisin imaj derlemesine bir çalışma ortamı ekler. Açılış süresi sorun olursa (ör. sık ölçekleme)
yeniden değerlendirilir.

Ara seçenek: jar'ı `-Djarmode=tools extract` ile açmak açılışı cache olmadan %16 kısalttı (6 çift ölçüm, ortanca 5,6 → 4,7 sn).
Ayrı serilerde 10-25 MiB fazla bellek görüldüğü ve öncelik bellek olduğu için uygulanmadı.

## 7. Sonuçlar ve riskler

- Serial GC, görsel yüklemesiyle büyüyen heap'i geri vermez. Görsel servisleri ilk yoğun yüklemeden sonra ~550 MB'ta
  kalabilir; konteyner sınırı buna göredir.
- `DB_POOL_MAX_SIZE` veya görsel eşzamanlılığı yükseltilirse ilgili sınıfın `Xmx` değeri yeniden ölçülmelidir.
- En uzun GC duraklaması 5-15 ms'den 75-100 ms'ye çıkar; p95 etkilenmedi. GC günlüğüyle ayrıştırma (2026-12-20):
  Messaging, Game ve Community'deki uzun duraklamalar yalnız açılıştadır (sonra en fazla 10-12 ms). Auth'taki 100-150 ms
  tam toplamalar 24 eşzamanlı girişin Argon2 bellek ihtiyacından (hash başına 19 MiB) doğar; güvenlik parametresi
  olduğundan değiştirilmez. Gateway'de tam toplama yalnız ~4.000 istek/sn doygunlukta görülür (40-50 ms, ilki 191 ms);
  180 istek/sn'de p99 duraklaması 6,5 ms'dir. Bu yüzden GC ayarı değiştirilmedi.
- Yeni servis eklenince `docker-compose.yml` içinde bir `x-java*` sınıfına bağlanmalıdır; `ops/dev.test.mjs` sınıfsız Java servisini yakalar.

## 8. Geri alma

Bir servisin `<<: *java...` satırı ve `mem_limit` değeri `docker-compose.yml`'den çıkarılıp konteyner yeniden oluşturulur
(`docker compose up -d <servis>`); servis imajın varsayılan JVM ayarlarıyla açılır. İmaj veya veri değişmez.
