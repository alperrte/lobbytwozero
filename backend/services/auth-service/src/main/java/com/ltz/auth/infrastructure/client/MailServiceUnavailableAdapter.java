package com.ltz.auth.infrastructure.client;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.ltz.auth.application.port.AccountDeletionMail;
import com.ltz.auth.application.port.AccountDeletionMailPort;
import com.ltz.auth.application.port.PasswordResetMail;
import com.ltz.auth.application.port.PasswordResetMailPort;
import com.ltz.auth.application.port.SecurityNotificationMail;
import com.ltz.auth.application.port.SecurityNotificationMailPort;
import com.ltz.auth.application.port.VerificationCodeDeliveryException;
import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.application.port.VerificationCodeMailPort;

/**
 * Varsayılan adaptör ({@code ltz.auth.mail.adapter} verilmediğinde): teslimi açıkça reddeder, böylece kod
 * DELIVERY_FAILED olarak geçersiz kılınır ve hiçbir yerde "gönderildi" denmez. Gerçek teslim için Mail Service
 * adaptörü, development'ta ise Mailpit adaptörü ({@code dev-smtp}) seçilir.
 */
@Component
@ConditionalOnProperty(name = "ltz.auth.mail.adapter", havingValue = "unavailable", matchIfMissing = true)
public class MailServiceUnavailableAdapter implements VerificationCodeMailPort, PasswordResetMailPort,
        AccountDeletionMailPort, SecurityNotificationMailPort {

    /** Doğrulama kodu teslimini reddeder. */
    @Override
    public void sendVerificationCode(VerificationCodeMail mail) {
        throw new VerificationCodeDeliveryException("Mail Service verification delivery is not available");
    }

    /** Parola sıfırlama teslimini reddeder. */
    @Override
    public void sendPasswordReset(PasswordResetMail mail) {
        throw new VerificationCodeDeliveryException("Mail Service password reset delivery is not available");
    }

    /** Hesap silme onayı teslimini reddeder. */
    @Override
    public void sendAccountDeletionConfirmation(AccountDeletionMail mail) {
        throw new VerificationCodeDeliveryException("Mail Service account deletion delivery is not available");
    }

    /** Güvenlik bildirimi teslimini reddeder. */
    @Override
    public void sendSecurityNotification(SecurityNotificationMail mail) {
        throw new VerificationCodeDeliveryException("Mail Service security notification delivery is not available");
    }
}
