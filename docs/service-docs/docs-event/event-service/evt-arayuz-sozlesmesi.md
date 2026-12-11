# Event arayüzü — sözleşme notu (ayrı frontend iş paketi)

> Sahip: Nisa · Güncelleme 2026-12-11. `frontend/src/features/event` boştur; bu belge ekranlar yazılırken uyulacak kuralları toplar. Uç sözleşmeleri: [docs/api.md](../../../api.md) → EVENT. Layout ve kontroller: `frontend/frontend-layout.md`.

## Genel

- Bütün uçlar oturum ister; misafire açık etkinlik sayfası bu backend ile yapılamaz.
- Yazma istekleri ortak CSRF davranışını kullanır.
- Hata kodu: `409` ve `422` yanıtlarında `code`; `409`'larda `reason` aynı değeri taşır. Zaman kuralı `400`'ünde yalnız `reason` vardır. Oyun araması `422`'si `code: GAME_SEARCH_TOO_BROAD`.
- `organizerId` null olabilir; o etkinliğin başlığı ve açıklaması sabit metindir.
- **`status` zamanla kendiliğinden değişmez.** "Sürüyor/bitti" gösterimi `startsAt` ve `endsAt` ile hesaplanır.

## Katılım

- `joinable` düğmenin tek kaynağıdır. Süren etkinliğe katılınabilir; ayrılan kullanıcı yeniden katılabilir. Ceza yoktur.
- Bitmiş etkinlikten ayrılma `409 EVENT_NOT_OPEN` döner; düğme `endsAt` geçince gösterilmez.

## Yönetim (yalnız organizatör)

- Güncelleme yalnız başlamadan; `PUT` tam yerine koymadır (gönderilmeyen oyun, platform ve kontenjan kaldırılır).
- İptal bitene kadar ve geri alınamaz. Bildirim gitmez; ekran bunu vaat etmemelidir.

## Katılımcılar ve geçmiş

- Liste yalnız organizatöre, kayıtlılara ve moderatörlere açıktır (`403`). Adlar User `POST /api/v1/user/profiles/batch` ile (≤100) çözülür; dönmeyen kimlik "bilinmeyen kullanıcı" gösterilir.
- Geçmişte "Kayıtlıydın" denir, "Katıldın" denmez (yoklama yoktur).

## Takvim ve oylama

- Takvim aralığı en çok 62 gün; gün gruplaması kullanıcının saat diliminde. `422 CALENDAR_TOO_BUSY` için aralık daraltılır.
- Oylama yalnız `POLL` türünde. `results` null iken sayı ya da yüzde gösterilmez.

## Olmayanlar

Hatırlatma ve bildirim, moderasyon iptali, katılım cezası, yetişkin içerik kısıtı.
