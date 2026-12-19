package com.ltz.mail.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.mail.application.port.MailDeliveryException;
import com.ltz.mail.application.port.MailSenderPort;
import com.ltz.mail.application.port.OutgoingMail;
import com.ltz.mail.application.port.PayloadCipherPort;
import com.ltz.mail.application.port.RecipientResolverPort;
import com.ltz.mail.domain.entity.MailDeliveryAttempt;
import com.ltz.mail.domain.entity.MailMessage;
import com.ltz.mail.domain.enums.AttemptResult;
import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.MailStatus;
import com.ltz.mail.infrastructure.config.WorkerProperties;
import com.ltz.mail.infrastructure.persistence.repository.MailDeliveryAttemptRepository;
import com.ltz.mail.infrastructure.persistence.repository.MailMessageRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Kuyruk işleyicisi (MAIL-10, 12, 13, 15): bekleyen kayıtları kiralar ({@code FOR UPDATE SKIP LOCKED}, çok örnekli
 * çalışmada güvenli), şablonu üretir, SMTP ile gönderir ve sonucu işler. Kiralama süresi dolan {@code PROCESSING} kayıt
 * (çöken işleyici) yeniden alınır. Sonuç kaydı iyimser kilitle yazılır: kayıt bu arada başka bir örnek tarafından
 * yeniden kiralandıysa veya silindiyse (hesap silme) sonuç sessizce atılır. SMTP çağrısı hiçbir veritabanı işlemi
 * içinde yapılmaz.
 */
@Slf4j
@Service
public class MailDispatchService {

    static final String PAYLOAD_UNREADABLE = "PAYLOAD_UNREADABLE";
    static final String EXPIRED = "EXPIRED";
    static final String RETRIES_EXHAUSTED = "RETRIES_EXHAUSTED";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    /** Platform kapısı: alıcı gönderime uygun değil (kalıcı atlanır; yeniden deneme anlamsız). */
    static final String NO_EMAIL = "NO_EMAIL";
    static final String EMAIL_NOT_VERIFIED = "EMAIL_NOT_VERIFIED";
    static final String ACCOUNT_NOT_ACTIVE = "ACCOUNT_NOT_ACTIVE";
    private static final String ACTIVE_STATUS = "ACTIVE";

    private final MailMessageRepository messages;
    private final MailDeliveryAttemptRepository attempts;
    private final PayloadCipherPort cipher;
    private final TemplateRenderer renderer;
    private final MailSenderPort sender;
    private final RecipientResolverPort resolver;
    private final MailRetryPolicy retryPolicy;
    private final WorkerProperties worker;
    private final TransactionTemplate transaction;
    private final Clock clock;

    /**
     * Kuyruk, şifreleme, şablon, gönderim, alıcı çözümü, yeniden deneme kuralı ve işlem yönetimi bağımlılıklarını
     * alır.
     */
    public MailDispatchService(MailMessageRepository messages, MailDeliveryAttemptRepository attempts,
                               PayloadCipherPort cipher, TemplateRenderer renderer, MailSenderPort sender,
                               RecipientResolverPort resolver, MailRetryPolicy retryPolicy, WorkerProperties worker,
                               TransactionTemplate transaction, Clock clock) {
        this.messages = messages;
        this.attempts = attempts;
        this.cipher = cipher;
        this.renderer = renderer;
        this.sender = sender;
        this.resolver = resolver;
        this.retryPolicy = retryPolicy;
        this.worker = worker;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** @return bu turda işlenen kayıt sayısı */
    public int dispatchDue() {
        // İki aşama: önce kayıtlar kısa bir işlemde kiralanır, sonra her biri işlem dışında gönderilir.
        List<MailMessage> claimed = claim(clock.instant());
        for (MailMessage message : claimed) {
            process(message);
        }
        return claimed.size();
    }

    /** Vadesi gelen kayıtları tek kısa işlemde kilitleyip kiralar ({@code PROCESSING}) ve döner. */
    private List<MailMessage> claim(Instant now) {
        // execute(...) callback sonucunu olduğu gibi döndürür; lambda her yolda liste verdiği için sonuç null olamaz.
        return transaction.execute(status -> {
            // Satır kilidi yalnız bu işlem boyunca sürer; sonrasında kaydı kiralama süresi korur.
            List<UUID> ids = messages.lockDueIds(now, worker.batchSize());
            if (ids.isEmpty()) {
                return List.<MailMessage>of();
            }
            List<MailMessage> rows = messages.findAllById(ids);
            Instant leaseUntil = now.plus(worker.lease());
            rows.forEach(row -> row.lease(now, leaseUntil));
            return messages.saveAll(rows);
        });
    }

    /** Tek kaydı işler: süresi geçmişse göndermez, değilse gönderir; her durumda sonucu kaydeder. */
    private void process(MailMessage message) {
        Instant startedAt = clock.instant();
        long startNanos = System.nanoTime();
        Outcome outcome;
        try {
            // Süresi geçmiş kod veya bağlantı hiç gönderilmez.
            outcome = message.isExpired(startedAt) ? Outcome.expired() : send(message, startNanos);
        } catch (RuntimeException exception) {
            // İçerik/adres taşıyabilecek hata mesajı yazılmaz; yalnız tür loglanır.
            log.warn("Mail dispatch failed unexpectedly messageId={} cause={}", message.getId(),
                    exception.getClass().getSimpleName());
            outcome = new Outcome(AttemptResult.TRANSIENT_FAILURE, INTERNAL_ERROR, null, elapsedMillis(startNanos));
        }
        recordOutcome(message, outcome, startedAt);
    }

    /** Yükü çözer, alıcıyı bulur, şablonu üretir ve SMTP'ye verir; hatayı kalıcı veya geçici sonuca çevirir. */
    private Outcome send(MailMessage message, long startNanos) {
        try {
            MailPayload payload = readPayload(message);
            // Platform kapısında adres kuyrukta yoktur; gönderim anında Auth'tan çözülür, bellekte kullanılır ve saklanmaz.
            String recipient = recipient(message);
            RenderedMail rendered = renderer.render(message.getType(), locale(message), payload);
            sender.send(new OutgoingMail(message.getId(), recipient, rendered.subject(), rendered.text(),
                    rendered.html()));
            return new Outcome(AttemptResult.SENT, null, null, elapsedMillis(startNanos));
        } catch (MailDeliveryException exception) {
            AttemptResult result = exception.isPermanent()
                    ? AttemptResult.PERMANENT_FAILURE
                    : AttemptResult.TRANSIENT_FAILURE;
            return new Outcome(result, exception.errorCode(), exception.smtpCode(), elapsedMillis(startNanos));
        }
    }

    /**
     * Alıcı adresi. Auth kapısında kayıtla birlikte gelir; platform kapısında Auth'tan çözülür. Adresi olmayan,
     * doğrulanmamış ya da etkin olmayan hesaba gönderilmez (kalıcı atlanır); Auth erişilemezse kayıt kuyrukta kalır.
     */
    private String recipient(MailMessage message) {
        if (!message.isPlatform()) {
            return message.getRecipientEmail();
        }
        RecipientResolverPort.AccountContact contact = resolver.resolve(message.getRecipientUserId());
        if (contact.email() == null || contact.email().isBlank()) {
            throw MailDeliveryException.permanent(NO_EMAIL, null);
        }
        if (!contact.emailVerified()) {
            throw MailDeliveryException.permanent(EMAIL_NOT_VERIFIED, null);
        }
        if (!ACTIVE_STATUS.equals(contact.status())) {
            throw MailDeliveryException.permanent(ACCOUNT_NOT_ACTIVE, null);
        }
        return contact.email();
    }

    /** Kayıttaki şifreli yükü çözüp nesneye çevirir; çözülemezse kalıcı hata verir. */
    private MailPayload readPayload(MailMessage message) {
        try {
            byte[] plain = cipher.decrypt(message.getId(), message.getPayloadKeyVersion(), message.getPayloadEncrypted());
            return PayloadCodec.decode(plain);
        } catch (PayloadCipherPort.PayloadCipherException | IllegalArgumentException _) {
            throw MailDeliveryException.permanent(PAYLOAD_UNREADABLE, null);
        }
    }

    /** Kayıttaki dil kodunu enum'a çevirir; {@code null} iki dilli demektir. */
    private static MailLocale locale(MailMessage message) {
        return MailLocale.fromCode(message.getLocale());
    }

    /** Sonuca göre kaydın durumunu değiştirir ve deneme satırını aynı işlemde yazar. */
    private void recordOutcome(MailMessage message, Outcome outcome, Instant now) {
        // Sonuca göre kaydın durumu değişir, ayrıca her deneme geçmiş tablosuna yazılır.
        // SMTP gönderimi ile bu kayıt tek işlem olamaz: arada çökülürse kira dolunca mail yeniden gönderilir
        // (en az bir kez teslim).
        int attemptNo = message.getAttempts();
        switch (outcome.result()) {
            case SENT -> message.markSent(now);
            case EXPIRED -> message.markFailed(now, EXPIRED);
            case PERMANENT_FAILURE -> message.markFailed(now, outcome.errorCode());
            case TRANSIENT_FAILURE -> scheduleRetry(message, outcome, now);
        }
        MailDeliveryAttempt attempt = new MailDeliveryAttempt(message.getId(), attemptNo, now, outcome.result(),
                outcome.smtpCode(), outcome.errorCode(), outcome.durationMs());
        try {
            transaction.executeWithoutResult(status -> {
                messages.saveAndFlush(message);
                attempts.save(attempt);
            });
            log.info("Mail attempt recorded messageId={} attempt={} result={} status={}", message.getId(), attemptNo,
                    outcome.result(), message.getStatus());
            if (message.getStatus() == MailStatus.FAILED) {
                log.warn("Mail permanently failed messageId={} type={} error={}", message.getId(), message.getType(),
                        message.getLastErrorCode());
            }
        } catch (DataAccessException exception) {
            // Kayıt yeniden kiralandı (iyimser kilit) ya da hesap silindi; sonuç atılır, e-posta tekrar denenebilir.
            log.warn("Mail attempt result discarded messageId={} cause={}", message.getId(),
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * Geçici hatadan sonra bir sonraki deneme zamanını belirler; deneme hakkı bittiyse ya da son geçerlilik
     * aşılacaksa {@code FAILED} yapar.
     */
    private void scheduleRetry(MailMessage message, Outcome outcome, Instant now) {
        if (retryPolicy.isExhausted(message.getAttempts())) {
            message.markFailed(now, RETRIES_EXHAUSTED);
            return;
        }
        // Bir sonraki deneme son geçerlilik anını aşacaksa beklemenin anlamı yok.
        Duration delay = retryPolicy.delayAfter(message.getAttempts(), message.getId());
        Instant next = now.plus(delay);
        if (!next.isBefore(message.getExpiresAt())) {
            message.markFailed(now, EXPIRED);
            return;
        }
        message.markRetry(now, next, outcome.errorCode());
    }

    /** Verilen başlangıçtan bu yana geçen süreyi milisaniye olarak döner. */
    private static int elapsedMillis(long startNanos) {
        return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    /** Tek gönderim denemesinin iç sonucu: sonuç türü, hata kodu, SMTP kodu ve süre. */
    private record Outcome(AttemptResult result, String errorCode, Integer smtpCode, int durationMs) {

        /** Süresi geçtiği için hiç gönderilmeyen kayıt için sonuç üretir. */
        static Outcome expired() {
            return new Outcome(AttemptResult.EXPIRED, EXPIRED, null, 0);
        }
    }
}
