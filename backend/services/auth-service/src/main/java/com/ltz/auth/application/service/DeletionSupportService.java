package com.ltz.auth.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.ltz.auth.domain.entity.Account;
import com.ltz.auth.domain.entity.DeletionSupportRequest;
import com.ltz.auth.domain.enums.AccountTier;
import com.ltz.auth.domain.enums.DeletionSupportStatus;
import com.ltz.auth.domain.enums.RoleCode;
import com.ltz.auth.domain.enums.SecurityEventType;
import com.ltz.auth.domain.exception.AuthErrorCode;
import com.ltz.auth.domain.exception.AuthException;
import com.ltz.auth.domain.exception.RedactedCause;
import com.ltz.auth.infrastructure.persistence.repository.AccountRepository;
import com.ltz.auth.infrastructure.persistence.repository.DeletionSupportRequestRepository;

import lombok.RequiredArgsConstructor;

/**
 * B ve C türü hesabın silme talebi. Bu hesaplar {@code deletion/request} ile kendi başına silme başlatamaz; yöneticiye
 * talep açar. Yönetici onaylarsa standart silme süreci başlar (bekleme süresi, servis görevleri; kullanıcı onay
 * e-postası gerekmez), reddederse hesap olduğu gibi kalır. A türü bu yolu kullanmaz, doğrudan kendi siler.
 * Hesap başına aynı anda tek bekleyen talep vardır; ikinci istek mevcut talebi döner (idempotent).
 */
@Service
@RequiredArgsConstructor
public class DeletionSupportService {

    private final AccountRepository accountRepository;
    private final DeletionSupportRequestRepository requestRepository;
    private final AccountTierService tierService;
    private final AccountDeletionService deletionService;
    private final TwoFactorService twoFactorService;
    private final SecurityEventRecorder securityEventRecorder;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /** Reddedilen talebin ardından yeni talep için bekleme (yönetici kuyruğunun doldurulmasını önler). */
    static final Duration REJECTION_COOLDOWN = Duration.ofHours(24);

    /**
     * Geri alınamaz bir işlem olduğu için önce yeniden doğrulama ister (parola; parolasızsa yakın zamanlı giriş ve
     * zorunlu TOTP; TOTP etkinse ikinci faktör). Parolasız hesap TOTP'siz talep açamaz: onaydan sonra vazgeçmenin tek
     * yolu TOTP/kurtarma kodudur.
     */
    public DeletionSupportRequest submit(UUID accountId, UUID sessionId, String password, String code,
                                         String recoveryCode, String message) {
        boolean hasPassword = Boolean.TRUE.equals(transactionTemplate.execute(status -> eligiblePasswordSet(accountId)));
        if (!hasPassword && !twoFactorService.isEnabled(accountId)) {
            throw new AuthException(AuthErrorCode.DELETION_REQUIRES_SECOND_FACTOR);
        }
        deletionService.reauthenticate(accountId, sessionId, password, code, recoveryCode);
        return submit(accountId, message);
    }

    /** Talep açabilecek hesabı (aktif, ADMIN ve A türü değil) denetler ve parolası olup olmadığını döner. */
    private boolean eligiblePasswordSet(UUID accountId) {
        Account account = accountRepository.findWithRolesById(accountId).filter(Account::isActive)
                .orElseThrow(() -> new AuthException(AuthErrorCode.SESSION_INVALID));
        if (account.roleCodes().contains(RoleCode.ADMIN)) {
            throw new AuthException(AuthErrorCode.ADMIN_DELETION_FORBIDDEN);
        }
        if (tierService.tierOf(account) == AccountTier.A) {
            throw new AuthException(AuthErrorCode.DELETION_SELF_SERVICE_AVAILABLE);
        }
        return account.passwordHash().isPresent();
    }

    /** Talebi işlem içinde açar; eşzamanlı istekte kazanan talebi döner. */
    private DeletionSupportRequest submit(UUID accountId, String message) {
        String text = normalize(message);
        try {
            return transactionTemplate.execute(status -> open(accountId, text));
        } catch (DataIntegrityViolationException exception) {
            // Eşzamanlı ikinci istek: tekil bekleyen talep indeksi çakıştı; kazanan talep döner.
            return requestRepository.findFirstByAccountIdAndStatus(accountId, DeletionSupportStatus.PENDING)
                    .orElseThrow(() -> new AuthException(AuthErrorCode.DELETION_SUPPORT_ALREADY_DECIDED,
                            RedactedCause.of(exception)));
        }
    }

    /** Bekleyen talep varsa onu döner; yoksa ret sonrası bekleme dolmuşsa yeni talep açar. */
    private DeletionSupportRequest open(UUID accountId, String message) {
        Account account = accountRepository.findWithRolesById(accountId).filter(Account::isActive)
                .orElseThrow(() -> new AuthException(AuthErrorCode.SESSION_INVALID));
        if (account.roleCodes().contains(RoleCode.ADMIN)) {
            throw new AuthException(AuthErrorCode.ADMIN_DELETION_FORBIDDEN);
        }
        if (tierService.tierOf(account) == AccountTier.A) {
            throw new AuthException(AuthErrorCode.DELETION_SELF_SERVICE_AVAILABLE);
        }
        Instant now = clock.instant();
        Optional<DeletionSupportRequest> pending = requestRepository
                .findFirstByAccountIdAndStatus(accountId, DeletionSupportStatus.PENDING);
        if (pending.isEmpty() && requestRepository.findFirstByAccountIdOrderByCreatedAtDesc(accountId)
                .filter(last -> last.getStatus() == DeletionSupportStatus.REJECTED && last.getDecidedAt() != null
                        && now.isBefore(last.getDecidedAt().plus(REJECTION_COOLDOWN)))
                .isPresent()) {
            throw new AuthException(AuthErrorCode.DELETION_SUPPORT_COOLDOWN);
        }
        return pending
                .orElseGet(() -> {
                    DeletionSupportRequest created = requestRepository.saveAndFlush(
                            DeletionSupportRequest.open(accountId, message, clock.instant()));
                    securityEventRecorder.recordEvent(SecurityEventType.DELETION_SUPPORT_REQUESTED, accountId);
                    return created;
                });
    }

    /** Hesabın en son talebi (bekleyen ya da karara bağlanmış); hiç talep yoksa boş. */
    public Optional<DeletionSupportRequest> latest(UUID accountId) {
        return requestRepository.findFirstByAccountIdOrderByCreatedAtDesc(accountId);
    }

    /** Bekleyen talepler, en eski önce. Kişisel veri yok; hesap kimliği ve kullanıcının yazdığı kısa metin vardır. */
    public List<DeletionSupportRequest> pending(int limit) {
        return requestRepository.findByStatusOrderByCreatedAtAsc(DeletionSupportStatus.PENDING, PageRequest.of(0, limit));
    }

    /** Onay: talep ve hesap kilitlenir, standart silme başlar. Hesap artık aktif değilse ya da yöneticiyse onaylanmaz. */
    public DeletionSupportRequest approve(UUID adminId, UUID requestId, String note) {
        return transactionTemplate.execute(status -> {
            Instant now = clock.instant();
            DeletionSupportRequest request = pendingRequest(requestId);
            Account account = accountRepository.findByIdForUpdate(request.getAccountId())
                    .filter(Account::isActive)
                    .orElseThrow(() -> new AuthException(AuthErrorCode.TARGET_NOT_ACTIVE));
            if (account.roleCodes().contains(RoleCode.ADMIN)) {
                throw new AuthException(AuthErrorCode.ADMIN_DELETION_FORBIDDEN);
            }
            if (tierService.tierOf(account) == AccountTier.A) {
                // Talepten sonra güvence kalktı (2FA kapandı, sağlayıcı yok): A kendi silmeyi e-posta onayıyla yapar.
                throw new AuthException(AuthErrorCode.DELETION_SELF_SERVICE_AVAILABLE);
            }
            request.approve(adminId, normalize(note), now);
            deletionService.beginDeletion(account, now);
            securityEventRecorder.recordEvent(SecurityEventType.DELETION_SUPPORT_APPROVED, account.getId());
            return request;
        });
    }

    /** Ret: hesap değişmez, kullanıcı gerekirse yeni talep açabilir. */
    public DeletionSupportRequest reject(UUID adminId, UUID requestId, String note) {
        return transactionTemplate.execute(status -> {
            DeletionSupportRequest request = pendingRequest(requestId);
            request.reject(adminId, normalize(note), clock.instant());
            securityEventRecorder.recordEvent(SecurityEventType.DELETION_SUPPORT_REJECTED, request.getAccountId());
            return request;
        });
    }

    /** Talebi kilitleyerek okur; yoksa ya da karara bağlanmışsa reddeder. */
    private DeletionSupportRequest pendingRequest(UUID requestId) {
        DeletionSupportRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new AuthException(AuthErrorCode.DELETION_SUPPORT_REQUEST_NOT_FOUND));
        if (!request.isPending()) {
            throw new AuthException(AuthErrorCode.DELETION_SUPPORT_ALREADY_DECIDED);
        }
        return request;
    }

    /** Notu kırpar ve üst sınıra kısaltır; boşsa {@code null}. */
    private static String normalize(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        return stripped.length() > DeletionSupportRequest.TEXT_MAX_LENGTH
                ? stripped.substring(0, DeletionSupportRequest.TEXT_MAX_LENGTH) : stripped;
    }
}
