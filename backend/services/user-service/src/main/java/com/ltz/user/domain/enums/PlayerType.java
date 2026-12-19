package com.ltz.user.domain.enums;

import java.util.Optional;

/**
 * Oyuncu türü (USER-02). Bir profil en çok {@link #MAX_PER_PROFILE} tür seçebilir. Değerler veritabanında düz metin olarak
 * tutulur (CHECK yalnız adet sınırlar); yeni tür eklemek migration gerektirmez, ama var olan bir değer yeniden adlandırılamaz
 * ya da silinemez (kayıtlı profiller bozulur).
 */
public enum PlayerType {
    CASUAL,
    COMPETITIVE,
    STORY,
    SOCIAL,
    COLLECTOR,
    EXPLORER,
    COMPLETIONIST,
    STRATEGIST,
    TEAM_PLAYER,
    CREATIVE,
    SPEEDRUNNER,
    HARDCORE;

    /** V78 migration'ındaki CHECK ve frontend'in {@code MAX_PLAYER_TYPES} değeri ile aynı olmalıdır. */
    public static final int MAX_PER_PROFILE = 5;

    /** Seçilen benzersiz tür sayısı profil sınırını aşıyor mu. */
    public static boolean exceedsLimit(int count) {
        return count > MAX_PER_PROFILE;
    }

    /** Adın karşılığı olan türü döner; bilinmiyorsa boş. */
    public static Optional<PlayerType> parse(String name) {
        for (PlayerType type : values()) {
            if (type.name().equals(name)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
