# admin-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- GAME-11 öncesinde Gateway rotası ve Community olay alıcısı hazırdı. Admin, Community raporuna ait giriş veya karar ucu sunmuyordu.
- V161, Community gönderi dosyalarını, olay tekilleştirmeyi, karar teslim durumunu ve yalnız eklemeli audit kaydını ekler. Admin, Community PostgreSQL'e bağlanmaz. Rapor Community'den `ContentReported` olarak gelir. Admin `HIDE` ve `RESTORE` kararlarını Auth tarafından verilmiş, Community hedefli servis token'ıyla teslim eder. Aynı karar kimliği tekrar kullanılır. Başarısız teslim beklemede kalır.
- Kullanıcı uçları `ADMIN` ve `MODERATOR` JWT rolleriyle korunur. Gerekçe zorunludur ve karar aktörü token'dan alınır. Yerel paket, V161 tabloları ve anonim 401 doğrulandı. Beş izole Admin testi, Checkstyle, PMD ve moderasyon frontend üretim derlemesi geçti. İzole teslim testinde HTTP 500 sonrasında aynı olay kimliğiyle tekrar gönderildi ve Community'nin `DUPLICATE` yanıtı kararın uygulanmış sayılmasını sağladı.
- Kalıcı yerel kabulde MODERATOR karar formu mevcut Community CSRF yardımcı işleviyle HIDE ve RESTORE gönderdi. Gateway iki kararı kabul etti ve eksik veya geçersiz CSRF başlıklarını reddetti. PostgreSQL ve audit kayıtları kararları doğruladı. Game ve Community görünürlüğü yenileme sonrasında da tutarlıydı.

## 17 Aralık 2026 — PR #232 inceleme düzeltmeleri

- Teslimat sırrı (`AUTH_ADMIN_SERVICE_CLIENT_SECRET`) boşken karar sessizce bekliyordu. Artık açılışta WARN yazılır, bekleyen karar varsa en çok 10 dakikada bir tekrarlanır ve `prod`/`production` profilinde servis açılmaz. DEV compose varsayılanı boştur; moderasyonun çalışması için DEV ENV'ine anahtar verilmelidir (ENV değişikliği kullanıcı onayı ister, burada yapılmadı).
- Yeniden deneme sınırsızdı. V162 ile `FAILED` durumu eklendi: deneme sayısı `ltz.admin.moderation.max-attempts` (varsayılan 20) değerini aşarsa karar `FAILED` olur, ERROR günlüğü yazılır ve `ux_moderation_pending_case` dizininden çıktığı için aynı vakaya yeni karar verilebilir. Vaka listesi `failedAction` alanıyla bunu gösterir.
- Vaka listesi `created_at` yerine `last_reported_at` (V162) ile sıralanır; yeni rapor alan eski vaka öne çıkar.
- Moderatör ve yönetici, yazarı kendisi olan gönderi için HIDE/RESTORE kararı veremez (403). Bu bilinçli bir çıkar çatışması kuralıdır; ekran bu vakada karar formunu göstermez.
- Açık mimari not: admin-service ilk gerçek kodunu bu PR'la aldı ve `application/service` katmanında `JdbcTemplate` ile ham SQL kullanır; controller servis kayıtlarını DTO olmadan döndürür. `docs/folder-structure.md` ile uyumu ekip onayına bırakılmıştır.
