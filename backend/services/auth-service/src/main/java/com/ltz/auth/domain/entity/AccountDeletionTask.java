package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.UUID;

import com.ltz.auth.domain.enums.DeletionTaskStatus;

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
 * Bir servisteki verinin silinmesi görevi. Çalışan görevi "kiralar" (nextAttemptAt'i ileri alır); böylece çöken
 * bir işlemci görevi kaybetmez, yalnız kira süresi dolunca tekrar denenir. Hata sonrası üstel geri çekilme uygulanır.
 */
@Entity
@Table(name = "account_deletion_tasks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountDeletionTask extends LeasedDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(nullable = false, updatable = false, length = 32)
    private String service;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DeletionTaskStatus status;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    private AccountDeletionTask(Instant now, Instant dueAt) {
        super(dueAt, now);
    }

    /** {@code dueAt}: bekleme süresi bitene kadar görev işlenmez (ilk deneme zamanı). */
    public static AccountDeletionTask create(UUID requestId, UUID accountId, String service, Instant now,
                                             Instant dueAt) {
        AccountDeletionTask task = new AccountDeletionTask(now, dueAt);
        task.requestId = requestId;
        task.accountId = accountId;
        task.service = service;
        task.status = DeletionTaskStatus.PENDING;
        return task;
    }

    /** Görev henüz onaylanmadı mı. */
    public boolean isPending() {
        return status == DeletionTaskStatus.PENDING;
    }

    /** Servis silmeyi onayladı; görev kapanır. */
    public void confirm(Instant now) {
        status = DeletionTaskStatus.CONFIRMED;
        confirmedAt = now;
        clearLastError();
    }
}
