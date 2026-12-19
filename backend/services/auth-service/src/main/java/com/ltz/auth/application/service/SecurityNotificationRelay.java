package com.ltz.auth.application.service;

import com.ltz.auth.application.port.SecurityNotificationMail;
import com.ltz.auth.application.port.SecurityNotificationMailPort;
import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.domain.entity.AuthNotification;
import com.ltz.auth.infrastructure.config.NotificationProperties;
import com.ltz.auth.infrastructure.persistence.repository.AuthNotificationRepository;
import com.ltz.auth.infrastructure.security.SecretCipher;
import com.ltz.auth.infrastructure.security.SecretCipher.EncryptedSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Kuyruktaki güvenlik bildirimlerini Mail Service'e teslim eder: satır kısa bir işlemde kiralanır, gönderim işlem
 * dışında yapılır. Teslim edilen satır silinir; başarısız olan artan beklemeyle yeniden denenir. Teslim en az bir
 * kezdir, yinelenen gönderimi Mail Service idempotency anahtarıyla eler.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SecurityNotificationRelay {

    private final AuthNotificationRepository repository;
    private final SecurityNotificationMailPort mailPort;
    private final SecretCipher secretCipher;
    private final NotificationProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /** Commit sonrası ilk deneme. Satır başka bir kopyada kiralıysa hiçbir şey yapmaz. */
    public void deliver(UUID notificationId) {
        transactionTemplate.execute(status -> claim(notificationId)).ifPresent(this::send);
    }

    /** Vadesi gelen satırları teslim eder; teslim edilen sayıyı döner. */
    public int processDue() {
        int expired = transactionTemplate.execute(status ->
                repository.deleteCreatedBefore(clock.instant().minus(properties.maxAge())));
        if (expired > 0) {
            log.warn("Undelivered security notifications expired count={}", expired);
        }
        int delivered = 0;
        for (AuthNotification notification : transactionTemplate.execute(status -> claimDue())) {
            if (send(notification)) {
                delivered++;
            }
        }
        return delivered;
    }

    /** Tek bildirimi vadesi geldiyse kiralar. */
    private Optional<AuthNotification> claim(UUID notificationId) {
        Instant now = clock.instant();
        Optional<AuthNotification> due = repository.findDueById(notificationId, now);
        due.ifPresent(notification -> notification.claim(now, properties.lease()));
        return due;
    }

    /** Vadesi gelen bir parti bildirimi kiralar. */
    private List<AuthNotification> claimDue() {
        Instant now = clock.instant();
        List<AuthNotification> due = repository.findDue(now, PageRequest.of(0, properties.batchSize()));
        due.forEach(notification -> notification.claim(now, properties.lease()));
        return due;
    }

    /** Bildirimi gönderir; başarıda satırı siler, hatada yeniden denemeye bırakır. */
    private boolean send(AuthNotification notification) {
        try {
            mailPort.sendSecurityNotification(toMail(notification));
        } catch (RuntimeException exception) {
            // Adaptör hataları alıcı adresini içerebilir; yalnız tür loglanır ve saklanır.
            recordFailure(notification, exception.getClass().getSimpleName());
            return false;
        }
        transactionTemplate.executeWithoutResult(status -> repository.deleteById(notification.getId()));
        return true;
    }

    /** Şifreli alıcıyı çözüp e-posta isteğini kurar. */
    private SecurityNotificationMail toMail(AuthNotification notification) {
        byte[] recipient = secretCipher.decrypt(new EncryptedSecret(notification.getRecipientCiphertext(),
                notification.getRecipientNonce(), notification.getKeyVersion()), notification.getAccountId());
        return new SecurityNotificationMail(notification.getIdempotencyKey(), notification.getAccountId(),
                new String(recipient, StandardCharsets.UTF_8),
                SecurityNotificationType.valueOf(notification.getType()), notification.getOccurredAt(),
                notification.getRequestLocale());
    }

    /** Başarısız denemeyi geri çekilme süresiyle kaydeder. */
    private void recordFailure(AuthNotification claimed, String errorCode) {
        String code = errorCode.substring(0, Math.min(errorCode.length(), 64));
        // Kira dolup satırı başka bir deneme aldıysa (deneme sayısı değiştiyse) onun kirası ezilmez.
        transactionTemplate.executeWithoutResult(status -> repository.findByIdForUpdate(claimed.getId())
                .filter(notification -> notification.getAttempts() == claimed.getAttempts())
                .ifPresent(notification -> {
                    notification.fail(clock.instant(), code, properties.initialBackoff(), properties.maxBackoff());
                    log.warn("Security notification not delivered type={} attempts={} cause={}",
                            notification.getType(), notification.getAttempts(), code);
                }));
    }
}
