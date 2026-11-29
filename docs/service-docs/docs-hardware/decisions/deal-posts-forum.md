# Karar: Kampanyalar kullanıcı gönderili forum (HW V2 §F)

Durum: Uygulandı (backend + frontend), tarayıcı/Gateway kabulü bekliyor. Tarih: 2026-11-29. Sorumlu: Alper.

## Bağlam
Kampanyalar sayfası yalnız admin kataloğunu (`hardware_campaigns`) gösteriyordu; kullanıcı paylaşımı yoktu.

## Karar
- Yeni bounded context: `/api/v1/hardware/deal-posts`. Eski `/campaigns` uçları değişmedi.
- Yalnız upvote (kullanıcı başına gönderi başına bir oy, geri alınabilir). Yanıtlar tek seviye.
- Sıralama NEW / POPULAR (son 7 gün, `upvote*2 + yorum`) / COMMENTED; hepsinde `createdAt DESC, id DESC`.
- Düz metin, yalnız https bağlantı, sunucu bağlantıyı asla çağırmaz (SSRF yok). Fiyatlar kullanıcı beyanıdır ve arayüzde "doğrulanmamış" etiketlidir.
- `authorId` principal'dan gelir, yanıtta yalnız `mine`.
- Sayaçlar atomik SQL ile güncellenir; yazar düzenlemesi oy/yorum yüzünden 409 almaz.
- Ayrı `hardware_deal_audit` tablosu (append-only); outbox yok.

## Ekip dışı/yorum gerektiren seçimler (Alper onayına sunuldu)
- Okuma da oturum ister. Kendi gönderine oy ve kendi içeriğini raporlama 400.
- 24 saatte 10 gönderi sınırı (429); aynı başlık aktif gönderi tekrarı 409; kök yorum başına 100 yanıt.
- Moderasyon uçları yok (`HIDDEN` ileriye dönük); raporlar `PENDING` kaydedilir.
- user-service engel/kitle politikası yok (yazar nötr gösterilir).
- Migration V194 kullanıcı onayıyla Hardware'e tahsis edildi; V195+ tahsis edilmedi.
