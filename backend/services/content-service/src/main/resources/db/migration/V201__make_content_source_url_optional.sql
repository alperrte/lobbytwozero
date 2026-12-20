-- Haber kaynağında bağlantı isteğe bağlıdır (2026-12-20, kullanıcı onayı: "V201 kullan"). Kaynak adı zorunlu kalır;
-- bağlantı girilmişse yine yalnız https kabul edilir. Mevcut `ck_content_sources_url` CHECK'i NULL değeri zaten geçirir
-- (CHECK NULL için "bilinmiyor" döner), bu yüzden yalnız NOT NULL kaldırılır. Mevcut satırlar değişmez; veri silinmez.
alter table content_sources alter column url drop not null;
