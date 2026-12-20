package com.ltz.auth.application.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Kuyrukta bekleyen güvenlik bildirimlerini belirli aralıklarla {@link SecurityNotificationRelay} ile gönderir. */
@Component
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ltz.auth.notifications", name = "worker-enabled", havingValue = "true",
        matchIfMissing = true)
public class SecurityNotificationWorker {

    private final SecurityNotificationRelay relay;

    /** Vadesi gelen bildirimleri teslim eder. */
    @Scheduled(fixedDelayString = "${ltz.auth.notifications.poll-interval}")
    void run() {
        relay.processDue();
    }
}
