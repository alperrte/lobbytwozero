-- Review artık 0,5 adımlı puan tutar (en düşük 0,5). Ortalama projeksiyonunun alt sınırı 1'den 0,5'e iner.
-- V172 dosyası değişmez; satır içi CHECK'in PostgreSQL varsayılan adı kaldırılıp adlandırılmış kısıt eklenir.
alter table game_rating_projection drop constraint game_rating_projection_average_rating_check;
alter table game_rating_projection add constraint ck_game_rating_projection_average_rating
    check (average_rating between 0.5 and 10);
