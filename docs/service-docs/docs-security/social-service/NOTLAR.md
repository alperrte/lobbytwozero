# social-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Umut.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- Henüz kayıtlı bir not yok.

## User yansıması geçmiş aktarımı (REC-13, 2026-11-18)

- **Amaç:** user-service'in `social_blocks` / `social_friendships` yansıması yalnız olay iletimi başladıktan sonraki
  değişiklikleri bilir. Önceden var olan engel ve arkadaşlıklar aktarılmadan User `ltz.user.social.projection-enabled=true`
  yapılmamalıdır (eski engeller bilinmeden aday döner).
- **Nasıl çalışır:** `UserProjectionBackfill`, açılışta bir kez (`ltz.social.projection-backfill.enabled=true`, ortam değişkeni
  `SOCIAL_PROJECTION_BACKFILL_ENABLED`) tüm mevcut arkadaşlık ve engelleri user-service `POST /internal/events` ucuna
  doğrudan gönderir. Outbox'a yazılmaz; community yeniden engel olayı almaz. Varsayılan KAPALI.
- **Güvenli tekrar:** olay zamanı ilişkinin gerçek `created_at` değeri, kimliği ilişkiden türetilir. User yansıması yalnız
  daha yeni zamanlı olayı uyguladığı için sonradan gelen unblock/yeniden engel ezilmez; ikinci çalıştırma değişiklik yapmaz.
- **Hata ve yeniden deneme (2026-12-20):** aktarım açılışı bekletmeden arka planda başlar. Teslim ya da token hatasında
  (Auth veya User henüz hazır değil, 503 vb.) loga `stopped after friendships=N, blocks=M` yazılır ve
  `UserProjectionBackfillJob` aynı aktarımı baştan, artan aralıkla yeniden dener: 5 sn'den başlar, ikiye katlanır, en çok
  5 dk bekler; en fazla 20 deneme (~70 dk), sonra `gave up` hatası loglanır ve durur. Tamamlanınca ya da servis kimliği
  (gizli anahtar) hiç tanımlı değilse yeni deneme planlanmaz; sonsuz yoklama yoktur. Beklenmeyen hata (ör. veritabanı
  kesintisi) da loglanır ve aynı takvimle yeniden denenir; zamanlayıcı onu yutup aktarımı bırakmaz. Ayarlar:
  `ltz.social.projection-backfill.max-attempts`, `initial-backoff`, `max-backoff` (yeni ENV yok). Daha önce Social,
  Auth'tan önce açılınca aktarım tek denemede kalıyor ve elle yeniden başlatma gerekiyordu; gerileme testleri
  `UserProjectionBackfillJobTest` ve `UserProjectionBackfillStartupTest` (Auth, test onu hazır yapana kadar 503 döner).
- **Zamanlayıcı:** aktarım Spring'in ortak zamanlayıcısında, outbox teslimi ve temizliğiyle birlikte koşar.
  `spring.task.scheduling.pool.size=2` olduğu için uzun bir aktarım outbox işlerini bekletmez (varsayılan 1 iş parçacığıydı);
  `UserProjectionBackfillStartupTest` aktarım beklerken zamanlayıcıya verilen işin gecikmeden çalıştığını doğrular.
- **Kullanım sırası:** (1) Social'da bayrağı aç ve yeniden başlat, loga `finished` satırını doğrula; (2) bayrağı kapat;
  (3) User'da `projection-enabled=true` yap. Gerçek ortamda henüz çalıştırılmadı.
- **Olay teslimi (S3):** engel/arkadaşlık olayları outbox ile en az bir kez iletilir. Relay varsayılan KAPALIDIR
  (`SOCIAL_OUTBOX_RELAY_ENABLED`); açık olmadan olaylar teslim edilmez. Hata halinde 30 sn'den başlayıp en çok 1 saate
  çıkan üstel bekleyişle 10 denemeye kadar tekrar edilir; sonra `FAILED` olur ama terk edilmez: `ltz.social.outbox.failed-retry-interval`
  (varsayılan PT15M) ile yavaş kurtarma katmanında yeniden denenir (olay kimliği sabit, User tekilleştirir; migration gerekmedi).
  DEV'de relay ve aktarım `.env.example` ile açıktır (`SOCIAL_OUTBOX_RELAY_ENABLED`, `SOCIAL_PROJECTION_BACKFILL_ENABLED`).
  Kalıcı kesintide `FAILED` satırlar kesinti bitene kadar birikir ve 15 dk'da bir denenir; izleme yine önerilir.

## Outbox hedefsiz olaylar ve saklama

- Relay yalnız alıcısı olan olay türlerini alır; diğerleri `PENDING` bekler. `SENT` kayıtlar ve bildirim olayları 7 gün sonra silinir.
