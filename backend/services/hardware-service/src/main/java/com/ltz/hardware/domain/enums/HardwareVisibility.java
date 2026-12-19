package com.ltz.hardware.domain.enums;

/** Alan/profil görünürlüğü: PRIVATE yalnız sahibi, FRIENDS arkadaşlar, PUBLIC herkes. */
public enum HardwareVisibility {
    PRIVATE, FRIENDS, PUBLIC;

    /** İzleyici arkadaşsa FRIENDS, herkese PUBLIC izin verir; PRIVATE hiç kimseye açık değildir. */
    public boolean permits(boolean friends) {
        return this == PUBLIC || (this == FRIENDS && friends);
    }
}
