-- COM-19 revizyonu: bir oyunun en fazla bir forumu olur (gizli forum da sayılır; yeni forum yerine yeniden açılır).
-- Oyunsuz (genel) forumlar etkilenmez. Mevcut slug kayıtları ve forum adresleri değişmez.
-- Aynı oyuna bağlı birden fazla forum varsa migration bilerek durur: hangi forumun kalacağı bir moderasyon kararıdır ve
-- veri otomatik silinmez/birleştirilmez.

do $$
begin
    if exists (select 1 from forums where game_id is not null group by game_id having count(*) > 1) then
        raise exception 'V187: ayni oyuna bagli birden fazla forum var; once tekillestirin (forums.game_id).';
    end if;
end
$$;

create unique index uq_forums_game_id on forums (game_id) where game_id is not null;
