-- Sohbet ayarlari (kisiye ozel): sessize alma ve sohbeti kendi listesinden silme.

-- muted_at: dolu ise sohbet toplam okunmamisa sayilmaz ve uyeye bildirim olayi uretilmez.
-- cleared_at: uye sohbeti sildi; visible_from_seq ileri alinir, yeni mesaj gelene kadar listede gorunmez.
alter table conversation_members
    add column muted_at timestamptz,
    add column cleared_at timestamptz;
