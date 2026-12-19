package com.ltz.auth.application.service;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.auth.application.port.RequestLocaleContext;
import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.application.port.VerificationCodeMailPort;
import com.ltz.auth.domain.entity.EmailVerificationCode;
import com.ltz.auth.domain.enums.CodeInvalidationReason;
import com.ltz.auth.domain.enums.SecurityEventType;
import com.ltz.auth.infrastructure.persistence.repository.EmailVerificationCodeRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Kodu işlem commit edildikten sonra, istek iş parçacığı dışında Mail portuna iletir. Böylece yanıt süresi
 * teslim süresinden bağımsızdır (hesap varlığı zamanlama ile sızmaz). Teslim kabul edilmezse kod
 * DELIVERY_FAILED olarak geçersiz kılınır; yeniden gönderme yeni bir kod üretir.
 */
@Slf4j
@Service
public class VerificationCodeDispatcher {

    private final VerificationCodeMailPort mailPort;
    private final TaskExecutor taskExecutor;
    private final TransactionTemplate transactionTemplate;
    private final EmailVerificationCodeRepository codeRepository;
    private final SecurityEventRecorder securityEventRecorder;
    private final Clock clock;
    private final RequestLocaleContext requestLocale;

    /** Bağımlılıkları alır; teslim için uygulamanın görev yürütücüsünü kullanır. */
    public VerificationCodeDispatcher(VerificationCodeMailPort mailPort,
                                      @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                                      TransactionTemplate transactionTemplate,
                                      EmailVerificationCodeRepository codeRepository,
                                      SecurityEventRecorder securityEventRecorder,
                                      Clock clock,
            RequestLocaleContext requestLocale) {
        this.mailPort = mailPort;
        this.taskExecutor = taskExecutor;
        this.transactionTemplate = transactionTemplate;
        this.codeRepository = codeRepository;
        this.securityEventRecorder = securityEventRecorder;
        this.clock = clock;
        this.requestLocale = requestLocale;
    }

    /** Kodu arayüz diliyle birlikte arka planda teslime verir. */
    public void dispatch(VerificationCodeMail mail) {
        // Arayüz dili istek iş parçacığında yakalanır; teslim ayrı iş parçacığında çalışır.
        VerificationCodeMail localized = mail.withRequestLocale(requestLocale.locale().orElse(null));
        try {
            taskExecutor.execute(() -> deliver(localized));
        } catch (TaskRejectedException _) {
            log.warn("Verification code delivery rejected by executor codeId={}", mail.idempotencyKey());
            markDeliveryFailed(mail);
        }
    }

    /** Kodu gönderir; hata olursa teslim edilemedi olarak işaretler. */
    private void deliver(VerificationCodeMail mail) {
        try {
            mailPort.sendVerificationCode(mail);
        } catch (RuntimeException exception) {
            // Mesaj gövdesi değil yalnız tür loglanır; adaptör hataları alıcı adresi içerebilir.
            log.warn("Verification code delivery failed codeId={} cause={}",
                    mail.idempotencyKey(), exception.getClass().getSimpleName());
            markDeliveryFailed(mail);
        }
    }

    /** Aktif kodu DELIVERY_FAILED ile geçersiz kılar ve olay yazar. */
    private void markDeliveryFailed(VerificationCodeMail mail) {
        transactionTemplate.executeWithoutResult(status -> codeRepository
                .findByIdForUpdate(mail.idempotencyKey())
                .filter(EmailVerificationCode::isActive)
                .ifPresent(code -> {
                    code.invalidate(CodeInvalidationReason.DELIVERY_FAILED, clock.instant());
                    securityEventRecorder.recordEvent(SecurityEventType.VERIFICATION_CODE_DELIVERY_FAILED,
                            mail.accountId());
                }));
    }
}
