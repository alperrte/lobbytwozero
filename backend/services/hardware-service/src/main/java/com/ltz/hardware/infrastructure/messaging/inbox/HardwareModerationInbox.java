package com.ltz.hardware.infrastructure.messaging.inbox;

import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** İşlenen servis olaylarının tekillik kaydı ({@code hardware_inbox_events}). */
@Repository
@RequiredArgsConstructor
public class HardwareModerationInbox {
    private final JdbcTemplate jdbc;

    /**
     * Olay ilk kez görülüyorsa kaydeder ve true döner. Kayıt çağıranın işlemine aittir: iş kuralı hata
     * verirse kayıt da geri alınır ve olay yeniden denenebilir.
     */
    public boolean register(UUID eventId, HardwareModerationEventType type, String producer) {
        return jdbc.update("INSERT INTO hardware_inbox_events(event_id,event_type,producer,processed_at) "
                + "VALUES (?,?,?,now()) ON CONFLICT (event_id) DO NOTHING", eventId, type.wireName(), producer) == 1;
    }
}
