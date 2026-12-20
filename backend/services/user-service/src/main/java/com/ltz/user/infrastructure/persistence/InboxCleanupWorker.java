package com.ltz.user.infrastructure.persistence;

import com.ltz.user.application.service.InboxCleanupService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Zamanlanmış olay kaydı temizleyici. {@code ltz.user.inbox.cleanup-enabled=false} kapatır. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ltz.user.inbox.cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class InboxCleanupWorker {

    private final InboxCleanupService cleanup;

    /** Belirli aralıklarla eski olay kayıtlarını siler; hata olursa sonraki turda yeniden dener. */
    @Scheduled(fixedDelayString = "${ltz.user.inbox.cleanup-interval:PT6H}",
            initialDelayString = "${ltz.user.inbox.cleanup-initial-delay:PT10M}")
    void run() {
        try {
            int removed = cleanup.purge();
            if (removed > 0) {
                log.info("Inbox cleanup finished: removedRows={}", removed);
            }
        } catch (RuntimeException exception) {
            log.warn("Inbox cleanup failed; it will be retried", exception);
        }
    }
}
