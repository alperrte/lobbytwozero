package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.event.HardwareModerationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Açılışta, henüz yönetim kuyruğuna alınmamış bekleyen raporları olaya dönüştürür (yorum raporları hariç).
 * Olay kimliği rapordan türetildiği için yinelenen çalışma ikinci olay üretmez.
 */
@Component
@RequiredArgsConstructor
public class HardwareModerationBackfill {
    private final HardwareOutboxDeliveryStore store;
    private final HardwareModerationOutbox outbox;

    /** Outbox kotası kadar rapor aktarılır; kalanlar sonraki açılışa kalır. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void queuePendingReports() {
        for (var report : store.unqueuedReviewReports(outbox.remainingCapacity())) {
            var event = HardwareModerationEvent.reported(report);
            outbox.append(event);
            store.linkReviewReport(report.reportId(), event.eventId());
        }
        for (var report : store.unqueuedDealReports(outbox.remainingCapacity())) {
            outbox.append(HardwareModerationEvent.reported(report));
            store.markDealReportQueued(report.reportId());
        }
    }
}
