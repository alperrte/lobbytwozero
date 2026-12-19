package com.ltz.auth.application.service;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.auth.application.port.AccountDeletionMail;
import com.ltz.auth.application.port.AccountDeletionMailPort;
import com.ltz.auth.application.port.RequestLocaleContext;
import com.ltz.auth.domain.entity.AccountDeletionToken;
import com.ltz.auth.domain.enums.CodeInvalidationReason;
import com.ltz.auth.domain.enums.SecurityEventType;
import com.ltz.auth.infrastructure.persistence.repository.AccountDeletionTokenRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Onay bağlantısını işlem commit edildikten sonra, istek iş parçacığı dışında Mail portuna iletir. Teslim kabul
 * edilmezse token DELIVERY_FAILED olarak geçersiz kılınır; kullanıcı yeni istekle yeni token alır.
 */
@Slf4j
@Service
public class AccountDeletionDispatcher {

    private final AccountDeletionMailPort mailPort;
    private final TaskExecutor taskExecutor;
    private final TransactionTemplate transactionTemplate;
    private final AccountDeletionTokenRepository tokenRepository;
    private final SecurityEventRecorder securityEventRecorder;
    private final Clock clock;
    private final RequestLocaleContext requestLocale;

    /** Mail portunu, arka plan yürütücüsünü ve token kayıtlarını bağlar. */
    public AccountDeletionDispatcher(AccountDeletionMailPort mailPort,
                                     @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                                     TransactionTemplate transactionTemplate,
                                     AccountDeletionTokenRepository tokenRepository,
                                     SecurityEventRecorder securityEventRecorder, Clock clock,
            RequestLocaleContext requestLocale) {
        this.mailPort = mailPort;
        this.taskExecutor = taskExecutor;
        this.transactionTemplate = transactionTemplate;
        this.tokenRepository = tokenRepository;
        this.securityEventRecorder = securityEventRecorder;
        this.clock = clock;
        this.requestLocale = requestLocale;
    }

    /** Onay e-postasını arka planda göndermeye verir; kuyruk doluysa token'ı geçersiz kılar. */
    public void dispatch(AccountDeletionMail mail) {
        // Arayüz dili istek iş parçacığında yakalanır; teslim ayrı iş parçacığında çalışır.
        AccountDeletionMail localized = mail.withRequestLocale(requestLocale.locale().orElse(null));
        try {
            taskExecutor.execute(() -> deliver(localized));
        } catch (TaskRejectedException _) {
            log.warn("Account deletion mail rejected by executor tokenId={}", mail.idempotencyKey());
            markDeliveryFailed(mail);
        }
    }

    /** E-postayı Mail portuna teslim eder; hata olursa token'ı geçersiz kılar. */
    private void deliver(AccountDeletionMail mail) {
        try {
            mailPort.sendAccountDeletionConfirmation(mail);
        } catch (RuntimeException exception) {
            // Mesaj gövdesi değil yalnız tür loglanır; adaptör hataları alıcı adresini içerebilir.
            log.warn("Account deletion mail failed tokenId={} cause={}", mail.idempotencyKey(),
                    exception.getClass().getSimpleName());
            markDeliveryFailed(mail);
        }
    }

    /** Teslim edilemeyen onay token'ını geçersiz kılar ve olay yazar. */
    private void markDeliveryFailed(AccountDeletionMail mail) {
        transactionTemplate.executeWithoutResult(status -> tokenRepository
                .findByIdForUpdate(mail.idempotencyKey())
                .filter(AccountDeletionToken::isActive)
                .ifPresent(token -> {
                    token.invalidate(CodeInvalidationReason.DELIVERY_FAILED, clock.instant());
                    securityEventRecorder.recordEvent(SecurityEventType.ACCOUNT_DELETION_MAIL_FAILED, mail.accountId());
                }));
    }
}
