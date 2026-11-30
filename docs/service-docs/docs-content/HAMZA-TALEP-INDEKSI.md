# Content'ten Hamza'ya — talep indeksi

> Tarih: 2026-11-30 · Gönderen: Nisa (content-service) · Alıcı: Hamza (game-service)
> **Çalışan Game entegrasyonu için bir engel ya da eksik yoktur.** content, `POST /api/v1/game/games/batch` ile oyun doğrular; gerçek servislerle denendi. Aşağıdaki tek madde ayrı bir kapsam genişletmesinin (GAME-26) kararıdır.

## H1 — GAME-26 katılımcı sözleşmesi · **teyit / karar** (kod değişikliği istenmiyor)
- **İstenen:** (1) genişletme devam edecek mi; (2) devam edecekse güncel sözleşme sürümü ve durumunun “öneri”den “kabul”e geçme koşulu; (3) güncel katılımcı listesi; (4) Game koordinatörü ve karar sorgusu ucunun teslim planı; (5) açık operasyon sırasında hesap silmenin davranışı.
- **Neden:** taslak kendi metnine göre ÖNERİ/PLANNED. Envanteri eskimiş: Event, LFP ve Recommendation artık `game_id` tutuyor; Performance katılmayacağını bildirdi.
- **Bizim hazırlık:** content envanteri yazıldı (yalnız `contents.game_id`; tek yazma yolu `PUT .../game`). Protokol uygulanmadı. Karar gelmeden content bir şey yazmayacak; mevcut `409` koruması sürer.
- **Beklenen sözleşme:** taslak §5; ek öneri yok.
- **Kabul:** “devam / durduruldu” kararı yazılı; devamda güncel envanter, katılımcılar, sürüm ve koordinatör planı belgede.
- **Ayrıntı:** [game-service/talep/req-01.md](game-service/talep/req-01.md)

2026-11-30 incelemesinde Game'den istenecek başka bir ihtiyaç çıkmadı.
