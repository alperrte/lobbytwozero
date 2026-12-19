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

    // Metinler mail/dev-texts.properties dosyasındadır. SUBJECT paket görünürlüğünde: Mailpit testi kullanır.
    static final String SUBJECT = DevMailTexts.get("verification.subject");
    static final String RESET_SUBJECT = DevMailTexts.get("password-reset.subject");
    static final String DELETION_SUBJECT = DevMailTexts.get("account-deletion.subject");
    private static final String BODY_TEMPLATE = DevMailTexts.get("verification.body");
    private static final String RESET_BODY_TEMPLATE = DevMailTexts.get("password-reset.body");
    private static final String DELETION_BODY_TEMPLATE = DevMailTexts.get("account-deletion.body");

    private final JavaMailSenderImpl mailSender;
    private final String from;

    /** Mailpit'e gönderecek SMTP istemcisini kurar. */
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

    /** Doğrulama kodu e-postasını gönderir. */
    @Override
    public void sendVerificationCode(VerificationCodeMail mail) {
        send(mail.recipientEmail(), SUBJECT, BODY_TEMPLATE.formatted(mail.code(), mail.validity().toMinutes()));
    }

    /** Parola sıfırlama bağlantısını gönderir. */
    @Override
    public void sendPasswordReset(PasswordResetMail mail) {
        send(mail.recipientEmail(), RESET_SUBJECT,
                RESET_BODY_TEMPLATE.formatted(mail.resetLink(), mail.validity().toMinutes()));
    }

    /** Hesap silme onay bağlantısını gönderir. */
    @Override
    public void sendAccountDeletionConfirmation(AccountDeletionMail mail) {
        send(mail.recipientEmail(), DELETION_SUBJECT,
                DELETION_BODY_TEMPLATE.formatted(mail.confirmationLink(), mail.validity().toMinutes()));
    }

    /** Güvenlik bildirimi e-postasını gönderir. */
    @Override
    public void sendSecurityNotification(SecurityNotificationMail mail) {
        send(mail.recipientEmail(), SecurityNotificationTexts.subject(mail.type()),
                SecurityNotificationTexts.body(mail.type(), mail.occurredAt()));
    }

    /** Düz metin e-postayı gönderir; SMTP hatasını teslim hatasına çevirir. */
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
