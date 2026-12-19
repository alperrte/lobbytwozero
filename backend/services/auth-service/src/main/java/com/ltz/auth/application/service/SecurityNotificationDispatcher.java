package com.ltz.auth.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ltz.auth.application.port.RequestLocaleContext;
import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.domain.entity.AuthNotification;
import com.ltz.auth.infrastructure.persistence.repository.AuthNotificationRepository;
import com.ltz.auth.infrastructure.security.SecretCipher;
import com.ltz.auth.infrastructure.security.SecretCipher.EncryptedSecret;

/**
 * Güvenlik ve hesap durumu bildirimlerini, değişikliği yapan <b>işlemin içinde</b> kalıcı kuyruğa yazar; commit sonrası
 * istek iş parçacığı dışında ilk teslim denenir. Geri alınan bir değişiklik için e-posta gitmez, yanıt süresi teslimden
 * bağımsızdır ve süreç çökse ya da Mail Service erişilemese de bildirim kaybolmaz ({@link SecurityNotificationRelay}).
 */
@Service
public class SecurityNotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(SecurityNotificationDispatcher.class);

    private final AuthNotificationRepository repository;
    private final SecurityNotificationRelay relay;
    private final SecretCipher secretCipher;
    private final TaskExecutor taskExecutor;
    private final Clock clock;
    private final RequestLocaleContext requestLocale;

    /** Kuyruk, teslimci, şifreleme ve arka plan yürütücüsünü bağlar. */
    public SecurityNotificationDispatcher(AuthNotificationRepository repository, SecurityNotificationRelay relay,
                                          SecretCipher secretCipher,
                                          @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor, Clock clock,
                                          RequestLocaleContext requestLocale) {
        this.repository = repository;
        this.relay = relay;
        this.secretCipher = secretCipher;
        this.taskExecutor = taskExecutor;
        this.clock = clock;
        this.requestLocale = requestLocale;
    }

    /** Bildirimi kuyruğa yazar ve commit sonrası teslimi dener. */
    public void notifyAfterCommit(UUID accountId, String recipientEmail, SecurityNotificationType type) {
        notifyAfterCommit(accountId, recipientEmail, type, UUID.randomUUID());
    }

    /**
     * Tek seferlik bildirim ({@link SecurityNotificationType#WELCOME}): anahtar hesap başına sabittir, tekrar doğrulama
     * ya da bağlama Mail'de ikinci e-posta üretmez.
     */
    public void notifyOnceAfterCommit(UUID accountId, String recipientEmail, SecurityNotificationType type) {
        notifyAfterCommit(accountId, recipientEmail, type,
                UUID.nameUUIDFromBytes((type.name() + ":" + accountId).getBytes(StandardCharsets.UTF_8)));
    }

    /** Alıcıyı şifreleyip bildirim satırını yazar; adres yoksa hiçbir şey yapmaz. */
    private void notifyAfterCommit(UUID accountId, String recipientEmail, SecurityNotificationType type,
                                   UUID idempotencyKey) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return; // E-postasız hesap (yalnız SteamID): bildirim kanalı yok, sahte adres üretilmez.
        }
        EncryptedSecret recipient = secretCipher.encrypt(recipientEmail.getBytes(StandardCharsets.UTF_8), accountId);
        // Çağıranın işlemine katılır: değişiklik geri alınırsa bildirim de yazılmaz. Sonraki toplu güncellemeler
        // persistence context'i temizleyebildiği için hemen flush edilir.
        UUID notificationId = repository.saveAndFlush(AuthNotification.builder()
                .accountId(accountId)
                .idempotencyKey(idempotencyKey)
                .type(type.name())
                .recipientCiphertext(recipient.ciphertext())
                .recipientNonce(recipient.nonce())
                .keyVersion(recipient.keyVersion())
                .requestLocale(requestLocale.locale().orElse(null))
                .now(clock.instant())
                .build()).getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** İşlem commit edilince ilk teslimi başlatır. */
                @Override
                public void afterCommit() {
                    dispatch(notificationId, type);
                }
            });
        } else {
            dispatch(notificationId, type);
        }
    }

    /** İlk deneme beklemeden yapılır; reddedilir ya da yarıda kalırsa satır kuyrukta kalır. */
    private void dispatch(UUID notificationId, SecurityNotificationType type) {
        try {
            taskExecutor.execute(() -> relay.deliver(notificationId));
        } catch (TaskRejectedException _) {
            log.warn("Security notification deferred to worker type={}", type);
        }
    }
}
