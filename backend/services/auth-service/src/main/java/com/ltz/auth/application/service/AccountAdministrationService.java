package com.ltz.auth.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.auth.application.port.SecurityNotificationType;
import com.ltz.auth.domain.entity.Account;
import com.ltz.auth.domain.entity.AccountRoleHistory;
import com.ltz.auth.domain.entity.AccountStatusHistory;
import com.ltz.auth.domain.enums.AccountStatus;
import com.ltz.auth.domain.enums.AuthEventType;
import com.ltz.auth.domain.enums.DeviceRevokeReason;
import com.ltz.auth.domain.enums.RoleAction;
import com.ltz.auth.domain.enums.RoleCode;
import com.ltz.auth.domain.enums.SecurityEventType;
import com.ltz.auth.domain.enums.SessionRevokeReason;
import com.ltz.auth.domain.exception.AuthErrorCode;
import com.ltz.auth.domain.exception.AuthException;
import com.ltz.auth.infrastructure.config.SuspensionProperties;
import com.ltz.auth.infrastructure.persistence.repository.AccountRepository;
import com.ltz.auth.infrastructure.persistence.repository.AccountRoleHistoryRepository;
import com.ltz.auth.infrastructure.persistence.repository.AccountStatusHistoryRepository;
import com.ltz.auth.infrastructure.persistence.repository.AuthSessionRepository;
import com.ltz.auth.infrastructure.persistence.repository.RoleRepository;

import lombok.RequiredArgsConstructor;

/**
 * AUTH-11 rol yönetimi ve AUTH-12 hesap durumları (yalnız ADMIN; yetki SecurityConfig'te zorunlu kılınır).
 * <ul>
 *   <li>Yetki yükseltme yok: yönetici kendi rolünü/durumunu değiştiremez; PLAYER temel rolü alınamaz.</li>
 *   <li>Zorunlu 2FA rolleri (ADMIN, MODERATOR) yalnız TOTP'si etkin ve ACTIVE hesaba verilir.</li>
 *   <li>Her değişiklik gerekçe + yönetici kimliğiyle denetim tablosuna yazılır.</li>
 *   <li>Rol veya durum değişince hesabın oturumları iptal edilir ve token sürümü artar; böylece eski rol/durum
 *       taşıyan access token'lar auth uçlarında anında düşer.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AccountAdministrationService {

    private final AccountRepository accountRepository;
    private final RoleRepository roleRepository;
    private final AuthSessionRepository sessionRepository;
    private final DeviceRevoker deviceRevoker;
    private final AccountStatusHistoryRepository statusHistoryRepository;
    private final AccountRoleHistoryRepository roleHistoryRepository;
    private final TwoFactorService twoFactorService;
    private final SuspensionProperties suspensionProperties;
    private final SecurityEventRecorder securityEventRecorder;
    private final AuthEventPublisher eventPublisher;
    private final SecurityNotificationDispatcher notifier;
    private final Clock clock;

    /** Yönetici ekranı için hesap özeti. */
    @Transactional(readOnly = true)
    public AccountAdminView get(UUID accountId) {
        Account account = accountRepository.findWithRolesById(accountId)
                .orElseThrow(() -> new AuthException(AuthErrorCode.ACCOUNT_NOT_FOUND));
        return AccountAdminView.of(account, twoFactorService.isEnabled(accountId));
    }

    /** Süresiz askı/durum değişikliği kısayolu. */
    @Transactional
    public void changeStatus(UUID actorId, UUID accountId, AccountStatus target, String reason) {
        applyStatusChange(actorId, accountId, target, reason, null);
    }

    /**
     * Durum değiştirir. {@code suspendedUntil} yalnız SUSPENDED hedefinde ve {@code [şimdi + minDuration, şimdi +
     * maxDuration]} aralığında verilebilir; süre dolunca {@link SuspensionExpiryService} hesabı ACTIVE yapar. Verilmezse
     * askı süresizdir (yalnız elle açılır).
     */
    @Transactional
    public void changeStatus(UUID actorId, UUID accountId, AccountStatus target, String reason, Instant suspendedUntil) {
        applyStatusChange(actorId, accountId, target, reason, suspendedUntil);
    }

    // Satır kilitlenir: iki yönetici aynı anda işlem yaparsa geçiş kuralı ikisi için de güncel duruma göre denetlenir.
    /**
     * Geçiş kuralını kilitli satır üzerinde uygular, geçmişi yazar, gerekirse oturumları kapatır ve olay yayınlar.
     */
    private void applyStatusChange(UUID actorId, UUID accountId, AccountStatus target, String reason,
                                   Instant suspendedUntil) {
        forbidSelfModification(actorId, accountId);
        Account account = lock(accountId);
        AccountStatus from = account.getStatus();
        if (!from.canTransitionTo(target)) {
            throw new AuthException(AuthErrorCode.INVALID_STATUS_TRANSITION);
        }
        Instant now = clock.instant();
        requireValidSuspensionEnd(target, suspendedUntil, now);
        account.changeStatus(target, now, suspendedUntil);
        statusHistoryRepository.save(AccountStatusHistory.of(accountId, from, target, reason, actorId, now));
        // Toplu güncelleme persistence context'i temizler; bekleyen değişiklikler önce flush edilir.
        if (target != AccountStatus.ACTIVE) {
            sessionRepository.revokeAllActive(accountId, SessionRevokeReason.ACCOUNT_INACTIVE, now);
            deviceRevoker.revokeAll(accountId, DeviceRevokeReason.ACCOUNT_INACTIVE, now);
        }
        securityEventRecorder.recordEvent(SecurityEventType.ACCOUNT_STATUS_CHANGED, accountId);
        eventPublisher.publish(AuthEventType.ACCOUNT_STATUS_CHANGED, accountId, target.name());
        notificationFor(target).ifPresent(type -> notifier.notifyAfterCommit(accountId, account.getEmail(), type));
    }

    /** Askı bitişinin yalnız askıda ve izinli süre aralığında verildiğini denetler. */
    private void requireValidSuspensionEnd(AccountStatus target, Instant suspendedUntil, Instant now) {
        if (suspendedUntil == null) {
            return;
        }
        boolean valid = target == AccountStatus.SUSPENDED
                && !suspendedUntil.isBefore(now.plus(suspensionProperties.minDuration()))
                && !suspendedUntil.isAfter(now.plus(suspensionProperties.maxDuration()));
        if (!valid) {
            throw new AuthException(AuthErrorCode.INVALID_SUSPENSION_END);
        }
    }

    /** Kullanıcıya bildirilen durum geçişleri (MAIL-04); diğer hedefler yönetici uçlarından zaten ulaşılamaz. */
    private static Optional<SecurityNotificationType> notificationFor(AccountStatus target) {
        return switch (target) {
            case ACTIVE -> Optional.of(SecurityNotificationType.ACCOUNT_REACTIVATED);
            case SUSPENDED -> Optional.of(SecurityNotificationType.ACCOUNT_SUSPENDED);
            case BANNED -> Optional.of(SecurityNotificationType.ACCOUNT_BANNED);
            case DISABLED -> Optional.of(SecurityNotificationType.ACCOUNT_DISABLED);
            default -> Optional.empty();
        };
    }

    /** Yalnız aktif hesaba rol verilir; zorunlu 2FA isteyen rol için 2FA önceden kurulu olmalıdır. */
    @Transactional
    public void grantRole(UUID actorId, UUID accountId, RoleCode role, String reason) {
        forbidSelfModification(actorId, accountId);
        Account account = lock(accountId);
        if (!account.isActive()) {
            throw new AuthException(AuthErrorCode.TARGET_NOT_ACTIVE);
        }
        if (account.roleCodes().contains(role)) {
            throw new AuthException(AuthErrorCode.ROLE_ALREADY_ASSIGNED);
        }
        if (twoFactorService.isRequiredFor(Set.of(role)) && !twoFactorService.isEnabled(accountId)) {
            throw new AuthException(AuthErrorCode.ROLE_REQUIRES_TWO_FACTOR);
        }
        Instant now = clock.instant();
        account.grantRole(roleRepository.findByCode(role)
                .orElseThrow(() -> new IllegalStateException("Role seed is missing: " + role)), now);
        finishRoleChange(actorId, accountId, role, RoleAction.GRANT, reason, now);
        securityEventRecorder.recordEvent(SecurityEventType.ACCOUNT_ROLE_GRANTED, accountId);
    }

    /** Rol geri alır. PLAYER temel roldür, geri alınamaz. */
    @Transactional
    public void revokeRole(UUID actorId, UUID accountId, RoleCode role, String reason) {
        forbidSelfModification(actorId, accountId);
        if (role == RoleCode.PLAYER) {
            throw new AuthException(AuthErrorCode.BASE_ROLE_REQUIRED);
        }
        Account account = lock(accountId);
        if (!account.roleCodes().contains(role)) {
            throw new AuthException(AuthErrorCode.ROLE_NOT_ASSIGNED);
        }
        Instant now = clock.instant();
        account.revokeRole(role, now);
        finishRoleChange(actorId, accountId, role, RoleAction.REVOKE, reason, now);
        securityEventRecorder.recordEvent(SecurityEventType.ACCOUNT_ROLE_REVOKED, accountId);
    }

    // Access token rolleri içinde taşır; oturumlar kapatılmazsa eski yetki token süresi bitene kadar yaşar.
    /** Rol geçmişini yazar ve eski rolü taşıyan oturumları kapatır. */
    private void finishRoleChange(UUID actorId, UUID accountId, RoleCode role, RoleAction action, String reason,
                                  Instant now) {
        roleHistoryRepository.save(AccountRoleHistory.of(accountId, role, action, reason, actorId, now));
        sessionRepository.revokeAllActive(accountId, SessionRevokeReason.ROLE_CHANGED, now);
    }

    /** Yönetici kendini kilitleyemez veya yetkisini değiştiremez (son yönetici kaybı ve yetki yükseltme önlenir). */
    private static void forbidSelfModification(UUID actorId, UUID accountId) {
        if (actorId.equals(accountId)) {
            throw new AuthException(AuthErrorCode.SELF_MODIFICATION_FORBIDDEN);
        }
    }

    /** Hesabı güncelleme için kilitleyerek okur; yoksa {@code ACCOUNT_NOT_FOUND}. */
    private Account lock(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AuthException(AuthErrorCode.ACCOUNT_NOT_FOUND));
    }
}
