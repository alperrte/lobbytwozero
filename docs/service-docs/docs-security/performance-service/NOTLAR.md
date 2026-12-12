# performance-service: notlar (elle tutulur)

> Bu dosya **elle** yazılır ve otomatik üretilen `README.md` tarafından ezilmez. Sahip: Alper.
> Servise özgü bilinen durumlar, test/ortam notları, ertelenen güvenlik kararları buraya yazılır.

## Bilinen durumlar

- 2026-11-12: `HardwareServiceProfileDirectory` owner profil doğrulaması gerçek
  Auth/Hardware/Performance/Gateway kabulünde doğrulandı: seçim → oturum, foreign/missing
  profil reddi ve Hardware kesintisinde kayıtsız 503. Hardware özet tüketicisi de gerçek
  v2 ölçümlerle kabul edildi; runtime 28/28 PASS. Game yalnız dar katalog fixture'ıdır.
  [Güncel kanıt](../../docs-hardware/integration/performance-profile-summary.md).

- 2026-12-12: **GAME-26 katılımcısı (pasif).** `/internal/v1/game-identity/operations/**` (prepare/finalize/read) ve `V26__create_game_identity_operations.sql`
  eklendi. Hamza kararıyla (Alper onayı BEKLİYOR) Performance oyuna bağlı kayıtlarını (`performance_sessions.game_id`, `performance_experiences.game_id`)
  saymaz ve yazmayı engellemez; hazırlama hep PREPARED, sayılar sabit 0 ve Game bunu "referans yok" sayar (Performance verisi denetlenmeden taşıma onaylanır). Karar netleşmeden DEV'e dağıtılmamalıdır. Game'in bayrağı açık bir ortamda Game 7 katılımcı bekler,
  bu yüzden Auth ve Performance, Game'den önce/birlikte dağıtılmalıdır. Servis sahibi (Alper) incelemesi bekliyor; istisna için bkz.
  [ADR 0002](../../../decisions/0002-oyun-dis-kimlik-duzeltme.md). Yeni ENV/gizli değer yoktur.
