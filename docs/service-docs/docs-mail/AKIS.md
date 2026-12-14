# Mail Service — Akış Özeti

Kodu ilk kez okuyanlar için: servis ne yapar, istek nereden girer, hangi sınıflardan geçer.
Uç sözleşmeleri [docs/api.md](../../api.md) `## MAIL` başlığındadır; bağlanmak isteyen servisler [entegrasyon-rehberi.md](entegrasyon-rehberi.md) dosyasını okur.

## 1. Servis ne yapar?

Platformun e-postalarını kuyruğa alır ve SMTP ile gönderir: doğrulama kodu, parola sıfırlama, hesap silme, güvenlik bildirimi ve diğer servislerin kısa duyuruları.
Kullanıcıya açık uç noktası yoktur. Kod ya da token üretmez; verileni teslim eder.

Kod: `backend/services/mail-service/src/main/java/com/ltz/mail`

## 2. Giriş noktaları

Tümü `/internal/v1` altındadır ve Auth'un imzaladığı servis token'ını ister.

| Uç | Yetki (scope) | Controller |
| --- | --- | --- |
| `POST /mail/verification-codes`, `/password-resets`, `/account-deletions`, `/security-notifications` | `mail:send` (yalnız Auth, token'daki hesap gövdedekiyle aynı olmalı) | `MailDeliveryController` |
| `POST /mail/notices` | `mail:notify` (kayıtlı servisler) | `NoticeController` |
| `DELETE /accounts/{accountId}` | `account:erase` | `AccountErasureController` |

## 3. Ana akışlar

### 3.1 Kuyruğa alma (istek anı)

`MailDeliveryController` → `ServiceCallerGuard` → `MailEnqueueService.enqueue`:

1. Silinmiş hesaba mail alınmaz.
2. İçerik (kod, bağlantı) AES-GCM ile şifrelenerek saklanır.
3. Aynı istek anahtarı aynı içerikle tekrar gelirse sessizce kabul edilir; farklı içerikle gelirse 409 (mükerrer mail engeli).
4. Yanıt `202`: "kuyruğa alındı" demektir, "gönderildi" değil.

Böylece SMTP yavaşsa ya da kapalıysa kayıt ve parola sıfırlama beklemez.

### 3.2 Gönderme (arka plan)

`MailDispatchWorker` (varsayılan 5 saniyede bir) → `MailDispatchService.dispatchDue`:

1. Vadesi gelen mesajlar `FOR UPDATE SKIP LOCKED` ile kiralanır; birden fazla kopya çalışsa aynı mesajı iki kopya almaz.
2. Veritabanı işlemi dışında: süresi geçmişse gönderilmez, içerik çözülür, alıcı belirlenir, `TemplateRenderer` şablonu doldurur, `SmtpMailSender` gönderir.
3. Sonuç ve deneme kaydı (`MailDeliveryAttempt`) yazılır.
4. Geçici hata `MailRetryPolicy` ile artan aralıklarla yeniden denenir; deneme hakkı ya da geçerlilik süresi dolunca bırakılır.

Teslim "en az bir kez"dir: gönderim ile sonucun yazılması arasında servis çökerse aynı mail ikinci kez gidebilir.

### 3.3 Duyuru (notice) akışı

Diğer servisler e-posta adresi bilmeden mail gönderebilir: yalnız hesap kimliğini verir.

- `NoticeEnqueueService` içeriği doğrular (kontrol karakteri yok; buton bağlantısı yalnız izinli adres ve `https`).
- Saatlik sınır hem çağıran servis hem hesap başınadır (429).
- Adres saklanmaz; gönderim anında Auth'tan sorulur (`AuthRecipientResolver`). E-postası yoksa, doğrulanmamışsa ya da hesap aktif değilse mail atlanır.

### 3.4 Hesap silme ve saklama

- `AccountErasureController` hesabın mail kayıtlarını siler; tekrar çağrılabilir (204).
- `MailRetentionWorker` eski kayıtları süre dolunca temizler.

## 4. Şablonlar ve güvenlik

- Metinler koddan ayrıdır: `mail/texts.tr.properties`, `mail/texts.en.properties` (`MailTexts`). Şablon ayrıntısı [sablon-rehberi.md](sablon-rehberi.md) içindedir.
- `LinkPolicy` yalnız izinli bağlantılara izin verir (oltalama engeli).
- Loglarda adres maskelenir (`EmailMasking`).
- `MailStartupGuard` eksik ya da güvensiz ayarla servisin açılmasını engeller.

## 5. Sorulabilecek sorular

**Neden doğrudan göndermiyorsunuz?** SMTP yavaş ve kırılgandır; kuyruk hem isteği bekletmez hem hata olunca yeniden denemeyi sağlar.

**Neden `202`?** İstek kabul edildi ama iş henüz yapılmadı anlamına gelir; dürüst cevap budur.

**İki kopya aynı maili gönderir mi?** `SKIP LOCKED` kilidiyle aynı mesajı aynı anda almazlar.

**İçerik neden şifreli?** İçinde doğrulama kodu ve sıfırlama bağlantısı var; veritabanı sızarsa okunmasın.

**Neden mesaj kuyruğu (Kafka, RabbitMQ) yok?** Bu ölçekte veritabanı tablosu yeterli; broker kararı takım genelinde beklemededir.

## 6. Veritabanı ve testler

- Kendi veritabanı `mail_db`, migration aralığı V81–V90.
- Testler Testcontainers kullanır, Docker açık olmalıdır:
  `mvn -B -f backend/pom.xml -pl services/mail-service clean verify`
