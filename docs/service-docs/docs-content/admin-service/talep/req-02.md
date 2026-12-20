# Admin Talebi 02 — Haber yorumlarının raporlanması ve moderasyonu

> Tarih: 2026-12-19 · Gönderen: Nisa (content-service) → `admin-service`
> Sorumlu geliştirici: **atanmamış.** Admin ortak servistir (`AGENTS.md` §1). Değişiklikten önce sorumlu belirlenmelidir.
> Durum: **UYGULANDI (2026-12-20, Nisa; kullanıcının Admin değişikliği için açık izniyle).** Content: rapor uçları, `content_reports`, `ContentReported` olayı, `NEWS_COMMENT` moderasyon alıcısı. Admin: V164, Content kaynağının alımı ve karar teslimi. Güncel sözleşme: `docs/api.md` → CONTENT → "Haber ve Haber Yorumu Raporla", "İç Olay Girişi"; ADMIN → "Community gönderi ve yorum moderasyonu". Aşağıdaki metin talebin özgün halidir.
> İlgili: Haberler → Topluluk işi (2026-12-19). Haberlere yorum ve oy eklendi (`docs/api.md` → CONTENT → "Yorum Yaz", "Yorum Sil"). Community'nin aynı türden akışı bugün çalışır: `ContentReported` → Admin vaka → `ModerationActionTaken` (`HIDE`/`RESTORE`/`DISMISS`) → Community (bkz. `docs/api.md` → ADMIN → "Community gönderi ve yorum moderasyonu", Admin V163).

## İhtiyaç ve gerekçe

**İhtiyaç:** kullanıcıların haber yorumlarını (ve gerekirse haberin kendisini) raporlayabilmesi ve raporların moderatör/yönetici tarafından admin panelinde vaka olarak karara bağlanması.

**Gerekçe:** haberler artık Topluluk sayfasında gönderilerle aynı etkileşimi sunar. Topluluk yorumları raporlanabilirken haber yorumlarının raporlanamaması tutarsızdır ve kötüye kullanım için tek savunma moderatörün yorumu doğrudan görüp silmesidir.

## 1. Bugünkü durum (content-service)

- Yorum yazarı kendi yorumunu siler (`DELETED`); `MODERATOR`/`ADMIN` başkasının yorumunu doğrudan kaldırır (`REMOVED`): `DELETE /api/v1/content/contents/{contentId}/comments/{commentId}`.
- Bu doğrudan kaldırma **gerekçe ve karar kaydı tutmaz**; geri alma yoktur.
- Rapor ucu, rapor tablosu ve `ContentReported` olayı **yoktur**.
- Haberin kendisinin moderasyonu mevcut `ModerationActionTaken` (hedef `CONTENT`) alıcısıyla yapılabilir; göndericisi Admin talebi 01'dedir (`req-01.md`).

## 2. İstenen sözleşme (öneri; Community ile aynı desen)

1. **Content → Admin:** `ContentReported` v1 (`producer=content-service`). Yük önerisi: `{reportId, targetType: "NEWS_COMMENT" | "CONTENT", targetId, contentId, targetAuthorId, reporterId, reason, detail, reportedAt}`. Yalnız kimlik ve sabit gerekçe kodu taşır; yorum metni taşınmaz (Admin hedef görünümünü Content'ten ister ya da moderatör bağlantıyla açar).
2. **Admin → Content:** `ModerationActionTaken` v1 genişletmesi: hedef `NEWS_COMMENT` için `HIDE` / `RESTORE` / `DISMISS`; `moderatorId`, doğrulanmış `moderatorRole` ve `reason` zorunlu. Content kararı yorumda uygular ve değişmez kayda yazar (yeni Content migration'ı gerekir; numara ekip onayıyla).
3. **Auth çiftleri:** `content-service → admin-service: events:ingest` ve `admin-service → content-service: events:ingest` (ikincisi talep 01'de de istenmiştir). Bugün ikisi de tanımlı değildir.

## 3. Kabul kriterleri

- Kullanıcı başkasının haber yorumunu bir kez raporlayabilir; kendi yorumunu raporlayamaz; rapor oranı sınırlıdır.
- Rapor Admin panelinde vaka olarak görünür; moderatör gizler, geri alır ya da reddeder; karar gerekçesi ve karar veren kaydedilir.
- Gizlenen yorum Content'te `REMOVED` gibi yer tutucu olur ve sayaçtan düşer; geri alınca görünür olur.
- Olaylar `eventId` ile tekilleştirilir; 4xx kalıcı red sayılır.

## 4. Bilgi

- Bu talep kabul edilene kadar mevcut doğrudan moderatör kaldırması sürer.
- Content tarafının işi (rapor ucu, outbox olayı, karar alıcısı, migration) Nisa'dadır; Admin tarafı sahibi belirlenince birlikte planlanır.
