package com.ltz.auth.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.application.port.VerificationCodeMail;
import com.ltz.auth.domain.entity.Account;
import com.ltz.auth.domain.entity.EmailVerificationCode;
import com.ltz.auth.domain.enums.AuthEventType;
import com.ltz.auth.domain.enums.CodeInvalidationReason;
import com.ltz.auth.domain.enums.SecurityEventType;
import com.ltz.auth.domain.enums.VerificationPurpose;
import com.ltz.auth.domain.exception.EmailVerificationFailedException;
import com.ltz.auth.infrastructure.config.VerificationProperties;
import com.ltz.auth.infrastructure.persistence.repository.AccountRepository;
import com.ltz.auth.infrastructure.persistence.repository.EmailVerificationCodeRepository;
import com.ltz.auth.infrastructure.security.VerificationCodeGenerator;
import com.ltz.auth.infrastructure.security.VerificationCodeHasher;

import lombok.RequiredArgsConstructor;

/** AUTH-02: kod üretimi, yeniden gönderme ve atomik tek kullanımlık doğrulama. */
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    /** "Günlük" sınırın penceresi gereksinim tanımıdır; adet {@link VerificationProperties#dailyLimit()}. */
    static final Duration DAILY_LIMIT_WINDOW = Duration.ofDays(1);
    private static final VerificationPurpose PURPOSE = VerificationPurpose.EMAIL_VERIFICATION;

    private final AccountRepository accountRepository;
    private final EmailVerificationCodeRepository codeRepository;
    private final VerificationCodeGenerator codeGenerator;
    private final VerificationCodeHasher codeHasher;
    private final VerificationCodeDispatcher dispatcher;
    private final SecurityEventRecorder securityEventRecorder;
    private final AuthEventPublisher eventPublisher;
    private final SecurityNotificationDispatcher notifier;
    private final VerificationProperties properties;
    private final RegistrantProofVerifier proofVerifier;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /**
     * Çağıranın işlemi içinde yeni kod kaydı oluşturur. Açık kod yalnız dönen nesnede, bellekte yaşar;
     * teslim için işlem commit edildikten sonra {@link #dispatch(VerificationCodeMail)} çağrılmalıdır.
     */
    VerificationCodeMail issueCode(Account account, Instant now) {
        String code = codeGenerator.generate();
        EmailVerificationCode saved = codeRepository.save(EmailVerificationCode.issue(
                account.getId(), PURPOSE, codeHasher.hash(account.getId(), PURPOSE, code),
                now, properties.codeTtl()));
        securityEventRecorder.recordEvent(SecurityEventType.VERIFICATION_CODE_ISSUED, account.getId());
        return new VerificationCodeMail(saved.getId(), account.getId(), account.getEmail(), code,
                properties.codeTtl());
    }

    /** E-postayı teslim için sıraya verir. */
    void dispatch(VerificationCodeMail mail) {
        dispatcher.dispatch(mail);
    }

    /** Hesap yoksa, doğrulanmışsa veya sınır aşılmışsa da sessizce döner; yanıt hesap varlığını sızdırmaz. */
    public void resend(String email) {
        transactionTemplate.execute(status -> issueForResend(email)).ifPresent(this::dispatch);
    }

    /**
     * Doğrulama iki şeyi birlikte kanıtlar: e-postaya gelen kod (e-posta sahipliği) ve kaydı yapanın kendisi
     * (kayıt parolası veya Steam kanıtı). Kanıt yanlışsa kod denemesi harcanmaz ve ayrım yapılmayan tek hata döner.
     */
    public void confirm(String email, String submittedCode, String password, String steamProof) {
        String normalized = Account.normalizeEmail(email);
        RegistrantProofVerifier.Requirement requirement = transactionTemplate.execute(status ->
                accountRepository.findByEmailNormalized(normalized).filter(Account::isPendingVerification)
                        .map(proofVerifier::requirementFor).orElse(null));
        // Maliyetli parola doğrulaması işlem dışında yapılır.
        boolean proven = proofVerifier.isSatisfied(requirement, password, steamProof);
        Boolean verified = proven ? transactionTemplate.execute(
                status -> tryConfirm(email, submittedCode, requirement, steamProof)) : Boolean.FALSE;
        if (!Boolean.TRUE.equals(verified)) {
            throw new EmailVerificationFailedException();
        }
    }

    /** Doğrulama bekleyen hesapta sınır aşılmamışsa eski kodu geçersiz kılıp yenisini üretir. */
    private Optional<VerificationCodeMail> issueForResend(String email) {
        Optional<Account> pending = accountRepository
                .findByEmailNormalizedForUpdate(Account.normalizeEmail(email))
                .filter(Account::isPendingVerification);
        if (pending.isEmpty()) {
            return Optional.empty();
        }
        Account account = pending.get();
        Instant now = clock.instant();
        if (isThrottled(account, now)) {
            securityEventRecorder.recordEvent(SecurityEventType.VERIFICATION_CODE_RESEND_THROTTLED, account.getId());
            return Optional.empty();
        }
        codeRepository.findActiveForUpdate(account.getId(), PURPOSE)
                .ifPresent(code -> code.invalidate(CodeInvalidationReason.SUPERSEDED, now));
        // Hibernate insert'leri update'lerden önce yazar; tek aktif kod indeksi için önce geçersiz kılma yazılır.
        codeRepository.flush();
        return Optional.of(issueCode(account, now));
    }

    /** Bekleme süresi ya da günlük kod sınırı dolmuş mu. */
    private boolean isThrottled(Account account, Instant now) {
        boolean coolingDown = codeRepository
                .findFirstByAccountIdAndPurposeOrderByCreatedAtDesc(account.getId(), PURPOSE)
                .map(latest -> now.isBefore(latest.getCreatedAt().plus(properties.resendCooldown())))
                .orElse(false);
        return coolingDown || codeRepository.countByAccountIdAndPurposeAndCreatedAtAfter(
                account.getId(), PURPOSE, now.minus(DAILY_LIMIT_WINDOW)) >= properties.dailyLimit();
    }

    /** Kilitli işlemde kodu ve kanıtı tüketir; başarıda hesabı doğrulanmış yapar. */
    private boolean tryConfirm(String email, String submittedCode, RegistrantProofVerifier.Requirement requirement,
                               String steamProof) {
        Optional<Account> pending = accountRepository.findByEmailNormalized(Account.normalizeEmail(email))
                .filter(Account::isPendingVerification);
        if (pending.isEmpty()) {
            securityEventRecorder.recordEvent(SecurityEventType.EMAIL_VERIFICATION_FAILED, null);
            return false;
        }
        Account account = pending.get();
        Instant now = clock.instant();
        Optional<EmailVerificationCode> usable = codeRepository.findActiveForUpdate(account.getId(), PURPOSE)
                .filter(code -> code.acceptsAttempt(now, properties.maxAttempts()));
        if (usable.isEmpty()) {
            securityEventRecorder.recordEvent(SecurityEventType.EMAIL_VERIFICATION_FAILED, account.getId());
            return false;
        }
        EmailVerificationCode code = usable.get();
        // Deneme, sonuçtan bağımsız olarak sayılır ve işlemle birlikte kalıcı olur.
        code.recordAttempt();
        if (!code.hasAnyHash(codeHasher.allHashes(account.getId(), PURPOSE, submittedCode))) {
            securityEventRecorder.recordEvent(SecurityEventType.EMAIL_VERIFICATION_FAILED, account.getId());
            return false;
        }
        if (!proofVerifier.consumeSteamProof(requirement, steamProof)) {
            return false;
        }
        code.consume(now);
        account.markEmailVerified(now);
        securityEventRecorder.recordEvent(SecurityEventType.EMAIL_VERIFIED, account.getId());
        eventPublisher.publish(AuthEventType.USER_REGISTERED, account.getId(), account.getUsername());
        // Commit sonrası, en iyi çaba; yalnız doğrulanmış adrese ve hesap başına bir kez.
        notifier.notifyOnceAfterCommit(account.getId(), account.getEmail(), SecurityNotificationType.WELCOME);
        return true;
    }
}
