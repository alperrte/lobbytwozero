package com.ltz.social.infrastructure.messaging.outbox;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ltz.social.application.service.OutboxCleanup;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Saklama süresi dolan outbox kayıtlarını periyodik siler; relay kapalıyken de çalışır. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxCleanupJob {

    private final OutboxCleanup cleanup;

    @Scheduled(initialDelayString = "${ltz.social.outbox.cleanup-interval}",
            fixedDelayString = "${ltz.social.outbox.cleanup-interval}")
    void run() {
        int deleted = cleanup.deleteExpired();
        if (deleted > 0) {
            log.info("Deleted {} expired outbox events", deleted);
        }
    }
}
