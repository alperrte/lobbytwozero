# event-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Nisa.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- **Kilit sırası (2026-12-01):** katılımı değiştiren akışlar önce etkinlik satırını, sonra katılım/oy satırını kilitler (ayrılma, güncelleme, iptal, hesap silme). Sıra bozulursa karşılıklı kilitlenme oluşur (`EventConcurrencyIntegrationTest`).
- **Test ortamı:** gerçek veritabanı testleri aynı geçici veritabanını paylaşır; commit eden testler sonrasında `truncate table events cascade` yapmalıdır.
- **Ertelenen:** oluşturma, katılım ve oy uçlarında servis düzeyinde oran sınırı ve denetim kaydı yok.
