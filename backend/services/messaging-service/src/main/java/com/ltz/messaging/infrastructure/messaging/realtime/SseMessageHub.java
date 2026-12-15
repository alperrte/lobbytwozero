package com.ltz.messaging.infrastructure.messaging.realtime;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ltz.messaging.api.dto.response.MessageResponse;
import com.ltz.messaging.application.port.MessageStreamPort;
import com.ltz.messaging.application.service.MessageView;
import com.ltz.messaging.application.service.ReadReceiptView;
import com.ltz.messaging.domain.enums.ReadStatus;
import com.ltz.messaging.domain.exception.MessagingErrorCode;
import com.ltz.messaging.domain.exception.MessagingException;
import com.ltz.messaging.infrastructure.config.StreamProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * SSE akışlarının bu örnekteki kaydı (docs/decisions/0001-gercek-zamanli-mesajlasma.md). Her kullanıcının en fazla
 * {@code maxPerUser} akışı olur. İletim ayrı bir yürütücüde yapılır (yavaş istemci gönderim isteğini bekletmez);
 * yürütücü doluysa ya da yazma başarısızsa akış kapatılır, istemci yeniden bağlanıp geçmişten eşitlenir. Kalp atışı
 * ({@code heartbeat}) bağlantıyı aradaki proxy'lerin zaman aşımına karşı canlı tutar. Kayıt bu örneğin belleğindedir;
 * birden çok örnekte olaylar {@link PostgresStreamRelay} ile tüm örneklere aktarılır ve her örnek
 * {@link #deliver(List)} ile yalnız kendi akışlarına yazar. Tek örnekte ({@code ltz.messaging.stream.relay=local}) bu
 * sınıf doğrudan {@link MessageStreamPort}'tur. Mesaj içeriği loglanmaz.
 */
@Slf4j
public class SseMessageHub implements MessageStreamPort, LocalStreamDelivery {

    static final String MESSAGE_EVENT = "message";
    static final String READY_EVENT = "ready";
    static final String READ_EVENT = "read";
    /** Token bitişine çok yakın açılan akış hemen kapanmasın diye en kısa ömür. */
    static final Duration MIN_LIFETIME = Duration.ofSeconds(5);

    private final Map<UUID, Set<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final StreamProperties properties;
    private final Executor executor;
    private final Clock clock;

    public SseMessageHub(StreamProperties properties, Executor executor, Clock clock) {
        this.properties = properties;
        this.executor = executor;
        this.clock = clock;
    }

    @Override
    public SseEmitter open(UUID userId, Instant closeBy) {
        Duration untilExpiry = Duration.between(clock.instant(), closeBy);
        Duration lifetime = untilExpiry.compareTo(properties.maxDuration()) < 0
                ? untilExpiry
                : properties.maxDuration();
        SseEmitter emitter = new SseEmitter(Math.max(lifetime.toMillis(), MIN_LIFETIME.toMillis()));
        streams.compute(userId, (key, current) -> {
            Set<SseEmitter> open = current == null ? ConcurrentHashMap.newKeySet() : current;
            if (open.size() >= properties.maxPerUser()) {
                throw new MessagingException(MessagingErrorCode.TOO_MANY_STREAMS);
            }
            open.add(emitter);
            return open;
        });
        Runnable remove = () -> remove(userId, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(emitter::complete);
        emitter.onError(failure -> remove.run());
        // İlk olay yanıt başlıklarını hemen gönderir; istemci bağlantının kurulduğunu bilir.
        send(userId, emitter, SseEmitter.event().name(READY_EVENT)
                .data("{\"heartbeatSeconds\":" + properties.heartbeat().toSeconds() + "}", MediaType.APPLICATION_JSON));
        return emitter;
    }

    @Override
    public void publish(Map<UUID, MessageView> perRecipient) {
        Map<UUID, MessageView> payloads = Map.copyOf(perRecipient);
        dispatch(payloads.keySet(), () -> deliver(payloads));
    }

    @Override
    public void publishEvent(String eventName, Map<UUID, ?> payloadByRecipient) {
        Map<UUID, ?> payloads = Map.copyOf(payloadByRecipient);
        dispatch(payloads.keySet(), () -> payloads.forEach((recipient, payload) -> {
            Set<SseEmitter> open = streams.get(recipient);
            if (open != null) {
                for (SseEmitter emitter : open) {
                    send(recipient, emitter, SseEmitter.event().name(eventName)
                            .data(payload, MediaType.APPLICATION_JSON));
                }
            }
        }));
    }

    @Override
    public void publishReadReceipt(UUID recipient, ReadReceiptView receipt) {
        dispatch(List.of(recipient), () -> deliverReadReceipt(recipient, receipt));
    }

    @Override
    public void closeStreams(UUID userId) {
        closeAll(userId);
    }

    @Override
    public void deliver(List<StreamEnvelope> envelopes) {
        List<StreamEnvelope> local = envelopes.stream().filter(envelope -> streams.containsKey(envelope.recipient()))
                .toList();
        if (local.isEmpty()) {
            return;
        }
        dispatch(local.stream().map(StreamEnvelope::recipient).distinct().toList(),
                () -> local.forEach(this::deliverEnvelope));
    }

    @Override
    public void closeAllLocal() {
        List.copyOf(streams.keySet()).forEach(this::closeAll);
    }

    /** Alıcıya göre kurulmuş {@code message} olayı yükü: göndericinin kendi akışında okundu durumu {@code SENT}. */
    static MessageResponse messagePayload(UUID recipient, MessageView message) {
        return MessageResponse.from(recipient.equals(message.senderId())
                ? message.withReadStatus(ReadStatus.SENT) : message);
    }

    static String messageEventId(MessageView message) {
        return message.conversationId() + ":" + message.seq();
    }

    /** Aradaki proxy'lerin okuma zaman aşımına karşı boş yorum satırı gönderir. */
    @Scheduled(fixedDelayString = "${ltz.messaging.stream.heartbeat}")
    public void heartbeat() {
        streams.forEach((userId, emitters) -> emitters.forEach(emitter -> send(userId, emitter,
                SseEmitter.event().comment("hb"))));
    }

    /** Bu örnekteki açık akış sayısı (testler ve izleme için). */
    public int openStreams(UUID userId) {
        Set<SseEmitter> open = streams.get(userId);
        return open == null ? 0 : open.size();
    }

    private void dispatch(Collection<UUID> recipients, Runnable delivery) {
        try {
            executor.execute(delivery);
        } catch (RejectedExecutionException _) {
            // Kuyruk dolu: alıcıların akışları kapanır, istemciler yeniden bağlanıp geçmişten eşitlenir (mesaj
            // kaybolmaz).
            log.warn("Realtime dispatch queue is full; closing affected streams");
            recipients.forEach(this::closeAll);
        }
    }

    private void deliver(Map<UUID, MessageView> payloads) {
        for (Map.Entry<UUID, MessageView> entry : payloads.entrySet()) {
            UUID recipient = entry.getKey();
            MessageView message = entry.getValue();
            Set<SseEmitter> open = streams.get(recipient);
            if (open == null) {
                continue;
            }
            // Okundu durumu yalnız göndericinin kendi akışlarına gider (MSG-11); diğerlerinde alan null kalır.
            // Yük, geçmiş ve gönderim uçlarındaki MessageResponse ile aynı yapıdadır.
            MessageResponse payload = messagePayload(recipient, message);
            for (SseEmitter emitter : open) {
                send(recipient, emitter, SseEmitter.event().name(MESSAGE_EVENT)
                        .id(messageEventId(message))
                        .data(payload, MediaType.APPLICATION_JSON));
            }
        }
    }

    /** Okundu olayı {@code id} taşımaz: tekilleştirme gerekmez, istemci gelen en büyük değeri uygular. */
    private void deliverReadReceipt(UUID recipient, ReadReceiptView receipt) {
        Set<SseEmitter> open = streams.get(recipient);
        if (open == null) {
            return;
        }
        for (SseEmitter emitter : open) {
            send(recipient, emitter, SseEmitter.event().name(READ_EVENT).data(receipt, MediaType.APPLICATION_JSON));
        }
    }

    /** Aktarılmış zarf: yük zaten JSON metnidir ve olduğu gibi yazılır. */
    private void deliverEnvelope(StreamEnvelope envelope) {
        Set<SseEmitter> open = streams.get(envelope.recipient());
        if (open == null) {
            return;
        }
        for (SseEmitter emitter : open) {
            SseEmitter.SseEventBuilder event = SseEmitter.event().name(envelope.event());
            if (envelope.id() != null) {
                event.id(envelope.id());
            }
            send(envelope.recipient(), emitter, event.data(envelope.data(), MediaType.APPLICATION_JSON));
        }
    }

    private void send(UUID userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | RuntimeException exception) {
            // İstemci gitmiş, akış kapanmış ya da olay yazılamadı: yalnız bu akış kayıttan çıkar, diğer alıcılara
            // iletim sürer; istemci yeniden bağlanınca geçmişten eşitlenir.
            remove(userId, emitter);
            emitter.completeWithError(exception);
        }
    }

    private void closeAll(UUID userId) {
        Set<SseEmitter> open = streams.remove(userId);
        if (open != null) {
            open.forEach(SseEmitter::complete);
        }
    }

    private void remove(UUID userId, SseEmitter emitter) {
        streams.computeIfPresent(userId, (key, open) -> {
            open.remove(emitter);
            return open.isEmpty() ? null : open;
        });
    }
}
