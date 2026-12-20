package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.infrastructure.client.HardwareModerationEventClient;
import com.ltz.hardware.infrastructure.config.HardwareOutboxProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Bekleyen moderasyon olaylarını alıcı servise iletir. Teslim en az bir kezdir; alıcılar olay kimliğiyle
 * tekilleştirir. Geçici hata üstel bekleme ile yeniden denenir, deneme sınırında veya kalıcı redde satır
 * FAILED olur. Servis sırrı yoksa satırlara dokunulmaz.
 */
@Slf4j
@Component
@EnableConfigurationProperties(HardwareOutboxProperties.class)
public class HardwareOutboxRelay {
    /** İki deneme arasındaki en uzun bekleme. */
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);
    /** Üstel çarpanın taşmaması için üs sınırı. */
    private static final int MAX_EXPONENT = 20;
    private final HardwareOutboxDeliveryStore store;
    private final HardwareModerationEventClient client;
    private final HardwareOutboxProperties properties;
    private final ObjectMapper mapper;
    /** Eksik sır uyarısı her turda yinelenmesin diye. */
    private boolean missingCredentialsWarned;

    public HardwareOutboxRelay(HardwareOutboxDeliveryStore store, HardwareModerationEventClient client,
            HardwareOutboxProperties properties, ObjectMapper mapper) {
        this.store = store;
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Scheduled(fixedDelayString = "${ltz.hardware.outbox.delay:PT2S}")
    public void dispatch() {
        if (!client.configured()) {
            if (!missingCredentialsWarned && store.hasDue()) {
                log.warn("Hardware servis sırrı tanımlı değil; moderasyon olayları kuyrukta bekliyor");
                missingCredentialsWarned = true;
            }
            return;
        }
        store.claimDue(properties.batchSize(), properties.lease()).forEach(this::send);
    }

    /** Tek olayın hatası gruptaki diğerlerini durdurmaz. */
    private void send(HardwareOutboxDelivery delivery) {
        try {
            var body = body(delivery);
            if (body.isEmpty()) {
                store.markUnrouted(delivery.id());
                return;
            }
            switch (client.deliver(delivery.type(), body.get())) {
                case DELIVERED -> store.markSent(delivery.id());
                case IGNORED -> {
                    log.warn("Alıcı olayı yok saydı: {} ({})", delivery.id(), delivery.type().wireName());
                    store.markSent(delivery.id());
                }
                case REJECTED -> {
                    log.warn("Olay kalıcı olarak reddedildi: {} ({})", delivery.id(), delivery.type().wireName());
                    store.markFailed(delivery.id());
                }
                case RETRY -> retryOrFail(delivery);
                case DEFERRED -> store.defer(delivery.id(), Instant.now().plus(properties.backoff()));
            }
        } catch (RuntimeException exception) {
            // İleti olay içeriğini taşıyabileceğinden yalnız tür loglanır.
            log.warn("Olay gönderilemedi: {} ({})", delivery.id(), exception.getClass().getSimpleName());
            retryOrFail(delivery);
        }
    }

    private void retryOrFail(HardwareOutboxDelivery delivery) {
        if (delivery.attempts() + 1 >= properties.maxAttempts()) {
            log.warn("Olay deneme sınırına ulaştı: {} ({})", delivery.id(), delivery.type().wireName());
            store.markFailed(delivery.id());
            return;
        }
        var backoff = properties.backoff().multipliedBy(1L << Math.min(delivery.attempts(), MAX_EXPONENT));
        store.retry(delivery.id(), Instant.now().plus(backoff.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff));
    }

    /**
     * Gönderilecek gövde. Eski biçimli (hedef türü taşımayan) {@code ContentReported} satırı bağlı rapordan
     * sözleşme biçimine yeniden kurulur; rapor artık yoksa boş döner.
     */
    private Optional<String> body(HardwareOutboxDelivery delivery) {
        if (delivery.type() != HardwareModerationEventType.CONTENT_REPORTED
                || mapper.readTree(delivery.envelope()).path("payload").has("targetType")) {
            return Optional.of(delivery.envelope());
        }
        // Eski satırın kimliği rastgeledir; yeni zarf rapordan türetilen kimliği taşır, satır kimliği değişmez.
        return store.linkedReviewReport(delivery.id())
                .map(report -> mapper.writeValueAsString(HardwareModerationEvent.reported(report)));
    }
}
