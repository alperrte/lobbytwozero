package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Auth'un hesap silme çağrısı (D4): hesabın bildirimleri tek transaction'da silinir; tekrar çağrı zararsızdır. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountErasureService {

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void erase(UUID accountId) {
        notifications.lockForErasure();
        notifications.erase(accountId, Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        log.info("Notification data erased for account {}", accountId);
    }
}
