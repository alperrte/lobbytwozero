package com.ltz.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ltz.auth.IntegrationTestSupport;
import com.ltz.auth.RecordingMailPortConfiguration;
import com.ltz.auth.RecordingMailPortConfiguration.RecordingMailPort;
import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.domain.enums.AccountStatus;
import com.ltz.auth.infrastructure.persistence.repository.AuthDataEraser;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** B12: güvenlik bildirimi kalıcı kuyruğa yazılır, teslim edilene kadar yeniden denenir. */
@Import(RecordingMailPortConfiguration.class)
@TestPropertySource(properties = "ltz.auth.notifications.initial-backoff=PT1S")
class SecurityNotificationRetryTest extends IntegrationTestSupport {

    private static final int ALWAYS = 1_000;
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    @Autowired
    private RecordingMailPort mailPort;

    @Autowired
    private AccountAdministrationService administration;

    @Autowired
    private SecurityNotificationDispatcher dispatcher;

    @Autowired
    private SecurityNotificationRelay relay;

    @Autowired
    private AuthDataEraser eraser;

    @Autowired
    private TransactionTemplate transactionTemplate;

    /** Başarısız bildirim kaybolmaz, yeniden denenip teslim edilir. */
    @Test
    void gonderimBasarisizOlursaBildirimKaybolmazYenidenDenenir() throws Exception {
        UUID account = newActive();
        String email = emailOf(account);
        mailPort.failNotifications(email, 1);

        suspend(account);

        await().atMost(TIMEOUT).untilAsserted(() -> {
            relay.processDue();
            assertThat(mailPort.notificationsTo(email)).extracting(mail -> mail.type())
                    .containsExactly(SecurityNotificationType.ACCOUNT_SUSPENDED);
            assertThat(pending(account)).isZero();
        });
    }

    /** Bekleyen satırda alıcı adresi açık yazılmaz. */
    @Test
    void bekleyenSatirdaAliciAdresiAcikYazilmaz() throws Exception {
        UUID account = newActive();
        String email = emailOf(account);
        mailPort.failNotifications(email, ALWAYS);

        suspend(account);

        List<byte[]> stored = jdbc.queryForList(
                "select recipient_ciphertext from auth_notification_outbox where account_id = ?", byte[].class, account);
        assertThat(stored).singleElement().satisfies(
                bytes -> assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain(email));
    }

    /** Geri alınan işlem bildirim yazmaz. */
    @Test
    void geriAlinanIslemBildirimYazmaz() throws Exception {
        UUID account = newActive();
        String email = emailOf(account);

        transactionTemplate.executeWithoutResult(status -> {
            dispatcher.notifyAfterCommit(account, email, SecurityNotificationType.PASSWORD_CHANGED);
            status.setRollbackOnly();
        });

        assertThat(pending(account)).isZero();
        assertThat(mailPort.notificationsTo(email)).isEmpty();
    }

    /** Süresi dolan teslim edilmemiş bildirim silinir. */
    @Test
    void suresiDolanTeslimEdilmemisBildirimSilinir() throws Exception {
        UUID account = newActive();
        mailPort.failNotifications(emailOf(account), ALWAYS);
        suspend(account);
        jdbc.update("update auth_notification_outbox set created_at = now() - interval '8 days' where account_id = ?",
                account);

        relay.processDue();

        assertThat(pending(account)).isZero();
    }

    /** Kimlik silinince bekleyen bildirim de silinir. */
    @Test
    void kimlikSilininceBekleyenBildirimDeSilinir() throws Exception {
        UUID account = newActive();
        mailPort.failNotifications(emailOf(account), ALWAYS);
        suspend(account);

        transactionTemplate.executeWithoutResult(status -> eraser.erase(account));

        assertThat(pending(account)).isZero();
    }

    /** Kirası dolan eski denemenin hatası yeni kirayı ezmez. */
    @Test
    void kirasiDolanEskiDenemeninHatasiYeniKirayiEzmez() throws Exception {
        UUID account = newActive();
        String email = emailOf(account);
        mailPort.failNotifications(email, ALWAYS);
        suspend(account);
        await().atMost(TIMEOUT).until(() -> "IllegalStateException".equals(lastError(account)));
        // Gönderim sürerken kira dolup satırı başka bir kopya almış gibi davranılır.
        mailPort.duringNextNotification(email, () -> jdbc.update("update auth_notification_outbox set "
                + "attempts = attempts + 1, last_error = 'NEWER' where account_id = ?", account));
        jdbc.update("update auth_notification_outbox set next_attempt_at = now() - interval '1 second' "
                + "where account_id = ?", account);

        relay.processDue();

        assertThat(lastError(account)).isEqualTo("NEWER");
    }

    /** Bekleyen bildirimin son hatasını okur. */
    private String lastError(UUID account) {
        return jdbc.queryForObject("select last_error from auth_notification_outbox where account_id = ?", String.class,
                account);
    }

    /** Hesabı askıya alır. */
    private void suspend(UUID account) throws Exception {
        administration.changeStatus(newActive(), account, AccountStatus.SUSPENDED, "test");
    }

    /** Hesabın bekleyen bildirim sayısını döner. */
    private int pending(UUID account) {
        return jdbc.queryForObject("select count(*) from auth_notification_outbox where account_id = ?", Integer.class,
                account);
    }

    /** Hesabın e-posta adresini okur. */
    private String emailOf(UUID account) {
        return jdbc.queryForObject("select email from accounts where id = ?", String.class, account);
    }

    /** Aktif bir test hesabı oluşturur. */
    private UUID newActive() throws Exception {
        return accountId(registerActiveAccount(uniqueEmail(), uniqueUsername()));
    }
}
