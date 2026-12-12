package com.ltz.auth.infrastructure.client;

import java.util.Properties;

import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.ltz.auth.application.port.AccountDeletionMail;
import com.ltz.auth.application.port.AccountDeletionMailPort;
import com.ltz.auth.application.port.PasswordResetMail;
import com.ltz.auth.application.port.PasswordResetMailPort;
import com.ltz.auth.application.port.SecurityNotificationMail;
import com.ltz.auth.application.port.SecurityNotificationMailPort;
import com.ltz.auth.application.port.VerificationCodeDeliveryException;
import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.application.port.VerificationCodeMailPort;
import com.ltz.auth.domain.exception.RedactedCause;
import com.ltz.auth.infrastructure.config.DevSmtpProperties;

/**
 * Yalnız development: e-postaları Mailpit'e SMTP ile iletir. Mailpit e-postayı dışarıya göndermez; buradaki
 * başarılı teslim production e-posta teslimi sayılmaz. Production SMTP mantığı Auth'ta yoktur ve olmayacak;
 * gerçek teslim Mail Service'in sorumluluğudur. Gönderen JavaMailSender bean değildir, böylece Boot'un mail
 * health göstergesi devreye girmez ve Mailpit kapalıyken servis sağlığı etkilenmez.
 */
public class DevSmtpVerificationMailAdapter implements VerificationCodeMailPort, PasswordResetMailPort,
        AccountDeletionMailPort, SecurityNotificationMailPort {

    static final String SUBJECT = "LTZ e-posta doğrulama kodu / email verification code";
    static final String RESET_SUBJECT = "LTZ parola sıfırlama / password reset";
    static final String DELETION_SUBJECT = "LTZ hesap silme onayı / account deletion confirmation";
    private static final String BODY_TEMPLATE = """
            LTZ doğrulama kodunuz: %1$s
            Kod %2$d dakika geçerlidir.

            Your LTZ verification code: %1$s
            The code is valid for %2$d minutes.
            """;
    private static final String RESET_BODY_TEMPLATE = """
            LTZ parolanızı sıfırlamak için bağlantıya tıklayın (%2$d dakika geçerli, tek kullanımlık):
            %1$s

            Bu isteği siz yapmadıysanız bu e-postayı yok sayın.

            To reset your LTZ password open this link (valid for %2$d minutes, single use):
            %1$s

            If you did not request this, ignore this email.
            """;

    private static final String DELETION_BODY_TEMPLATE = """
            LTZ hesabınızı kalıcı olarak silmek için bağlantıyı açın ve kullanıcı adınızı yazarak onaylayın
            (%2$d dakika geçerli, tek kullanımlık). Bu işlem geri alınamaz:
            %1$s

            Bu isteği siz yapmadıysanız bu e-postayı yok sayın ve parolanızı değiştirin.

            To permanently delete your LTZ account open this link and confirm by typing your username
            (valid for %2$d minutes, single use). This cannot be undone:
            %1$s

            If you did not request this, ignore this email and change your password.
            """;

    private final JavaMailSenderImpl mailSender;
    private final String from;

    public DevSmtpVerificationMailAdapter(DevSmtpProperties properties) {
        this.mailSender = new JavaMailSenderImpl();
        mailSender.setHost(properties.host());
        mailSender.setPort(properties.port());
        Properties smtp = mailSender.getJavaMailProperties();
        smtp.put("mail.smtp.connectiontimeout", String.valueOf(properties.connectTimeout().toMillis()));
        smtp.put("mail.smtp.timeout", String.valueOf(properties.readTimeout().toMillis()));
        smtp.put("mail.smtp.writetimeout", String.valueOf(properties.readTimeout().toMillis()));
        // Angus Mail aksi halde EHLO adı ve Message-ID için InetAddress.getCanonicalHostName() çağırır (ters DNS).
        // DNS'i yanıtsız makinelerde her çağrı birkaç saniye bloke olur ve teslimi geciktirir; ayrıca makine adını sızdırır.
        // Adlar doğrulanmış gönderen adresinden gelir, böylece hiçbir ağ sorgusu yapılmaz.
        smtp.put("mail.smtp.localhost", properties.from().substring(properties.from().lastIndexOf('@') + 1));
        smtp.put("mail.from", properties.from());
        this.from = properties.from();
    }

    @Override
    public void sendVerificationCode(VerificationCodeMail mail) {
        send(mail.recipientEmail(), SUBJECT, BODY_TEMPLATE.formatted(mail.code(), mail.validity().toMinutes()));
    }

    @Override
    public void sendPasswordReset(PasswordResetMail mail) {
        send(mail.recipientEmail(), RESET_SUBJECT,
                RESET_BODY_TEMPLATE.formatted(mail.resetLink(), mail.validity().toMinutes()));
    }

    @Override
    public void sendAccountDeletionConfirmation(AccountDeletionMail mail) {
        send(mail.recipientEmail(), DELETION_SUBJECT,
                DELETION_BODY_TEMPLATE.formatted(mail.confirmationLink(), mail.validity().toMinutes()));
    }

    @Override
    public void sendSecurityNotification(SecurityNotificationMail mail) {
        send(mail.recipientEmail(), SecurityNotificationTexts.subject(mail.type()),
                SecurityNotificationTexts.body(mail.type(), mail.occurredAt()));
    }

    private void send(String recipient, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            // Sağlayıcı hata mesajları alıcı adresini içerebilir; hata türü ve yığın izi taşınır, mesaj taşınmaz.
            throw new VerificationCodeDeliveryException(
                    "Development SMTP delivery failed: " + exception.getClass().getSimpleName(), RedactedCause.of(exception));
        }
    }
}
