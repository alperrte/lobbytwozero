package com.ltz.hardware.application.port;

import java.util.UUID;

/** Hesap silme temizliğinin portu; sınırlı bir turda bitmediyse false döner ve çağıran yeniden dener. */
public interface HardwareAccountErasure {
    boolean erase(UUID accountId);
}
