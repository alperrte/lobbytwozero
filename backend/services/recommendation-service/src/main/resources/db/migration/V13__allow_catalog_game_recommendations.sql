ALTER TABLE recommendation_items
    DROP CONSTRAINT recommendation_items_matched_genres_check,
    ADD CONSTRAINT ck_recommendation_items_matched_genres CHECK (cardinality(matched_genres) BETWEEN 0 AND 10);
