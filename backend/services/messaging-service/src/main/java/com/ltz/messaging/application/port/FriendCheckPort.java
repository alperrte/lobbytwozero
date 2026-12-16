package com.ltz.messaging.application.port;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Arkadaşlık social-service'in verisidir; yalnız çevrimiçi durumunun kime gösterileceği için sorulur. */
public interface FriendCheckPort {

    /**
     * {@code others} içinden {@code userId}'nin arkadaşı olanlar.
     *
     * @throws FriendCheckUnavailableException cevap alınamıyorsa (çağıran hiçbir durum göstermez)
     */
    Set<UUID> friendsAmong(UUID userId, Collection<UUID> others);
}
