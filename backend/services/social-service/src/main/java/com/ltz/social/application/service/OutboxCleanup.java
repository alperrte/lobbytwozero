package com.ltz.social.application.service;

import java.time.Clock;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.social.infrastructure.config.OutboxProperties;
import com.ltz.social.infrastructure.persistence.repository.OutboxEventRepository;

import lombok.RequiredArgsConstructor;

/** Outbox tablosunun sınırsız büyümesini önler. */
@Service
@RequiredArgsConstructor
public class OutboxCleanup {

    /** Yalnız bildirim amaçlı türler: eskidiklerinde değerleri kalmaz. */
    private static final Set<String> NOTIFICATION_TYPES = Set.of("FriendRequestSent", "FriendRequestAccepted");

    private final OutboxEventRepository outbox;
    private final OutboxProperties properties;
    private final Clock clock;

    /** Silinen kayıt sayısını döner. */
    @Transactional
    public int deleteExpired() {
        return outbox.deleteExpired(clock.instant().minus(properties.retention()), NOTIFICATION_TYPES);
    }
}
