package com.ltz.auth;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.ltz.auth.application.port.AccountDeletionMail;
import com.ltz.auth.application.port.AccountDeletionMailPort;
import com.ltz.auth.application.port.PasswordResetMail;
import com.ltz.auth.application.port.PasswordResetMailPort;
import com.ltz.auth.application.port.SecurityNotificationMail;
import com.ltz.auth.application.port.SecurityNotificationMailPort;
import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.application.port.VerificationCodeMailPort;

/**
 * Yalnız test kapsamında: Mail Service'in teslimi kabul ettiği durumu temsil eden test adaptörü.
 * Üretimdeki fail-closed adaptörün yerini sadece bu konfigürasyonu içe aktaran testlerde alır.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RecordingMailPortConfiguration {

    /** Gerçek mail portlarının yerine geçen kayıt tutan adaptör. */
    @Bean
    @Primary
    RecordingMailPort recordingMailPort() {
        return new RecordingMailPort();
    }

    /** Gönderilen mailleri bellekte tutan ve bildirim arızası taklit edebilen test adaptörü. */
    public static class RecordingMailPort implements VerificationCodeMailPort, PasswordResetMailPort,
            AccountDeletionMailPort, SecurityNotificationMailPort {

        private static final Duration DELIVERY_TIMEOUT = Duration.ofSeconds(10);
        private static final String TOKEN_MARKER = "#token=";

        private final Queue<VerificationCodeMail> delivered = new ConcurrentLinkedQueue<>();
        private final Queue<PasswordResetMail> resets = new ConcurrentLinkedQueue<>();
        private final Queue<AccountDeletionMail> deletions = new ConcurrentLinkedQueue<>();
        private final Queue<SecurityNotificationMail> notifications = new ConcurrentLinkedQueue<>();

        private final Map<String, AtomicInteger> failures = new ConcurrentHashMap<>();

        private final Map<String, Runnable> hooks = new ConcurrentHashMap<>();

        /** Bu adrese giden sonraki güvenlik bildirimi gönderilirken {@code action} bir kez çalışır. */
        public void duringNextNotification(String email, Runnable action) {
            hooks.put(email.toLowerCase(Locale.ROOT), action);
        }

        /** Bu adrese giden sonraki {@code times} güvenlik bildirimi teslim hatası verir. */
        public void failNotifications(String email, int times) {
            failures.put(email.toLowerCase(Locale.ROOT), new AtomicInteger(times));
        }

        /** Kancayı çalıştırır, arıza ayarlıysa hata fırlatır, değilse bildirimi kaydeder. */
        @Override
        public void sendSecurityNotification(SecurityNotificationMail mail) {
            Runnable hook = hooks.remove(mail.recipientEmail().toLowerCase(Locale.ROOT));
            if (hook != null) {
                hook.run();
            }
            AtomicInteger remaining = failures.get(mail.recipientEmail().toLowerCase(Locale.ROOT));
            if (remaining != null && remaining.getAndDecrement() > 0) {
                throw new IllegalStateException("Simulated mail outage");
            }
            notifications.add(mail);
        }

        /** Adrese gönderilen güvenlik bildirimleri. */
        public List<SecurityNotificationMail> notificationsTo(String email) {
            return notifications.stream().filter(mail -> mail.recipientEmail().equalsIgnoreCase(email)).toList();
        }

        /** Beklenen türde bildirim gelene kadar bekler (teslim istek iş parçacığı dışında, commit sonrası yapılır). */
        public SecurityNotificationMail awaitNotification(String email, SecurityNotificationType type) {
            await().atMost(DELIVERY_TIMEOUT).until(() -> notificationsTo(email).stream()
                    .anyMatch(mail -> mail.type() == type));
            return notificationsTo(email).stream().filter(mail -> mail.type() == type).findFirst().orElseThrow();
        }

        /** Doğrulama kodu mailini kaydeder. */
        @Override
        public void sendVerificationCode(VerificationCodeMail mail) {
            delivered.add(mail);
        }

        /** Parola sıfırlama mailini kaydeder. */
        @Override
        public void sendPasswordReset(PasswordResetMail mail) {
            resets.add(mail);
        }

        /** Hesap silme onay mailini kaydeder. */
        @Override
        public void sendAccountDeletionConfirmation(AccountDeletionMail mail) {
            deletions.add(mail);
        }

        /** Adrese gönderilen silme onay mailleri. */
        public List<AccountDeletionMail> deletionsTo(String email) {
            return deletions.stream().filter(mail -> mail.recipientEmail().equalsIgnoreCase(email)).toList();
        }

        /** Beklenen sayıda silme maili gelene kadar bekler ve son bağlantıdaki token'ı döner. */
        public String awaitLatestDeletionToken(String email, int expectedDeliveries) {
            await().atMost(DELIVERY_TIMEOUT).until(() -> deletionsTo(email).size() >= expectedDeliveries);
            String link = deletionsTo(email).getLast().confirmationLink();
            return link.substring(link.indexOf(TOKEN_MARKER) + TOKEN_MARKER.length());
        }

        /** Adrese gönderilen doğrulama kodu mailleri. */
        public List<VerificationCodeMail> deliveredTo(String email) {
            return delivered.stream().filter(mail -> mail.recipientEmail().equalsIgnoreCase(email)).toList();
        }

        /** Adrese gönderilen parola sıfırlama mailleri. */
        public List<PasswordResetMail> resetsTo(String email) {
            return resets.stream().filter(mail -> mail.recipientEmail().equalsIgnoreCase(email)).toList();
        }

        /** Beklenen sayıda kod maili gelene kadar bekler ve son kodu döner. */
        public String awaitLatestCode(String email, int expectedDeliveries) {
            await().atMost(DELIVERY_TIMEOUT).until(() -> deliveredTo(email).size() >= expectedDeliveries);
            return deliveredTo(email).getLast().code();
        }

        /** E-postadaki bağlantının fragment'inden token'ı çıkarır. */
        public String awaitLatestResetToken(String email, int expectedDeliveries) {
            await().atMost(DELIVERY_TIMEOUT).until(() -> resetsTo(email).size() >= expectedDeliveries);
            String link = resetsTo(email).getLast().resetLink();
            return link.substring(link.indexOf(TOKEN_MARKER) + TOKEN_MARKER.length());
        }
    }
}
