package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.ltz.auth.domain.enums.AuthEventStatus;
import com.ltz.auth.domain.enums.AuthEventType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Bir olayın bir hedef servise teslimi (transactional outbox). Çalışan satırı "kiralar" (nextAttemptAt'i ileri alır);
 * böylece çöken bir işlemci olayı kaybetmez, yalnız kira süresi dolunca tekrar denenir. Hata sonrası üstel geri çekilme
 * uygulanır. Aynı {@code eventId} bütün hedeflerde ortaktır; alıcı bunu tekilleştirme anahtarı olarak kullanır.
 */
@Entity
@Table(name = "auth_event_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthEvent extends LeasedDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 32)
    private AuthEventType type;

    @Column(name = "payload_value", updatable = false, length = 64)
    private String value;

    @Column(nullable = false, updatable = false, length = 32)
    private String target;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AuthEventStatus status;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    private AuthEvent(Instant now) {
        super(now, now);
    }

    /** Hemen teslim edilecek olay satırı oluşturur. */
    public static AuthEvent pending(UUID eventId, UUID accountId, AuthEventType type, String value, String target,
                                    Instant now) {
        return pending(eventId, accountId, type, value, target, now, now);
    }

    /** {@code occurredAt}: olayın gerçekte olduğu an (yeniden gönderimde ilk değişim zamanı); {@code now}: yazım anı. */
    public static AuthEvent pending(UUID eventId, UUID accountId, AuthEventType type, String value, String target,
                                    Instant occurredAt, Instant now) {
        if (type.carriesValue()) {
            Objects.requireNonNull(value, "event value");
        }
        AuthEvent event = new AuthEvent(now);
        event.eventId = eventId;
        event.accountId = accountId;
        event.type = type;
        event.value = type.carriesValue() ? value : null;
        event.target = target;
        event.status = AuthEventStatus.PENDING;
        event.occurredAt = occurredAt;
        return event;
    }

    /** Olay henüz teslim edilmedi mi. */
    public boolean isPending() {
        return status == AuthEventStatus.PENDING;
    }

    /** Olayı teslim edildi olarak işaretler. */
    public void deliver(Instant now) {
        status = AuthEventStatus.DELIVERED;
        deliveredAt = now;
        clearLastError();
    }
}
