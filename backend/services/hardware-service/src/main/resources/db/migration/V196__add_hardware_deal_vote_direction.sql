-- Kampanya forumu: oylara yön (UP/DOWN) eklenir. Mevcut oyların tamamı upvote'tur; varsayılan değer onları korur.
-- Kullanıcı başına gönderide tek oy kuralı (uq_hardware_deal_votes_post_user) değişmez; yön aynı satırda güncellenir.

ALTER TABLE hardware_deal_votes ADD COLUMN direction varchar(4) NOT NULL DEFAULT 'UP';
ALTER TABLE hardware_deal_votes ADD CONSTRAINT ck_hardware_deal_votes_direction CHECK (direction IN ('UP','DOWN'));

ALTER TABLE hardware_deal_posts ADD COLUMN downvote_count integer NOT NULL DEFAULT 0;
ALTER TABLE hardware_deal_posts ADD CONSTRAINT ck_hardware_deal_posts_downvotes CHECK (downvote_count >= 0);

-- Popülerlik artık net oyu kullanır; downvote olmayan mevcut satırların puanı değişmez.
ALTER TABLE hardware_deal_posts ALTER COLUMN popularity_score
    SET EXPRESSION AS ((upvote_count - downvote_count) * 2 + comment_count);
