-- Buçuk puan: LTZ puanı 1–10 tam sayıdan 0,5–10 arası 0,5 adımlı değere genişler (10 yıldız, yarım yıldız dahil).
-- Mevcut tam sayı puanlar aynen geçerlidir (7 -> 7.0). V51 dosyası değişmez.
ALTER TABLE game_ratings DROP CONSTRAINT ck_game_ratings_rating;
ALTER TABLE game_ratings ALTER COLUMN rating TYPE numeric(3,1);
ALTER TABLE game_ratings ADD CONSTRAINT ck_game_ratings_rating
    CHECK (rating BETWEEN 0.5 AND 10 AND rating * 2 = trunc(rating * 2));
