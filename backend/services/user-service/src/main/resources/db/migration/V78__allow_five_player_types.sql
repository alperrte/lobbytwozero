-- Bir profil en çok 5 oyuncu türü seçebilir (önceden 2). Kayıtlı profiller zaten 2 ile sınırlı olduğu için yeni kısıtı bozmaz.
ALTER TABLE user_profiles DROP CONSTRAINT ck_user_profiles_player_types;
ALTER TABLE user_profiles
    ADD CONSTRAINT ck_user_profiles_player_types CHECK (cardinality(player_types) <= 5);
