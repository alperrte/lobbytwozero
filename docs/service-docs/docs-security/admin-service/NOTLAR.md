# admin-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Ortak (sahip atanmadı).
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- GAME-11 öncesinde Gateway rotası ve Community olay alıcısı hazırdı. Admin, Community raporuna ait giriş veya karar ucu sunmuyordu.
- V161, Community gönderi dosyalarını, olay tekilleştirmeyi, karar teslim durumunu ve yalnız eklemeli audit kaydını ekler. Admin, Community PostgreSQL'e bağlanmaz. Rapor Community'den `ContentReported` olarak gelir. Admin `HIDE` ve `RESTORE` kararlarını Auth tarafından verilmiş, Community hedefli servis token'ıyla teslim eder. Aynı karar kimliği tekrar kullanılır. Başarısız teslim beklemede kalır.
- Kullanıcı uçları `ADMIN` ve `MODERATOR` JWT rolleriyle korunur. Gerekçe zorunludur ve karar aktörü token'dan alınır. Yerel paket, V161 tabloları ve anonim 401 doğrulandı. Beş izole Admin testi, Checkstyle, PMD ve moderasyon frontend üretim derlemesi geçti. İzole teslim testinde HTTP 500 sonrasında aynı olay kimliğiyle tekrar gönderildi ve Community'nin `DUPLICATE` yanıtı kararın uygulanmış sayılmasını sağladı.
- Kalıcı yerel kabulde MODERATOR karar formu mevcut Community CSRF yardımcı işleviyle HIDE ve RESTORE gönderdi. Gateway iki kararı kabul etti ve eksik veya geçersiz CSRF başlıklarını reddetti. PostgreSQL ve audit kayıtları kararları doğruladı. Game ve Community görünürlüğü yenileme sonrasında da tutarlıydı.
