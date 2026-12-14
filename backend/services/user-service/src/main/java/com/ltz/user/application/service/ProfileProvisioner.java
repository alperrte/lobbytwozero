package com.ltz.user.application.service;

import java.time.Instant;
import java.util.UUID;

import com.ltz.user.domain.enums.AccountStatus;
import com.ltz.user.domain.exception.UserErrorCode;
import com.ltz.user.domain.exception.UserException;
import com.ltz.user.infrastructure.persistence.repository.ErasedAccountRepository;
import com.ltz.user.infrastructure.persistence.repository.UserProfileRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Profil satırı açmanın tek yolu. Silinen hesaba bir daha profil açılmaz: kullanıcı isteğinde {@code 404}, olay
 * girişinde sessizce yok sayma.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProfileProvisioner {

    private final ErasedAccountRepository erased;
    private final UserProfileRepository profiles;

    /** Profil yoksa açar. Hesap silinmişse hiçbir şey yazmaz ve {@code false} döner. */
    boolean provision(UUID userId, AccountStatus status, Instant statusChangedAt, Instant now) {
        if (!isActiveIdentity(userId)) {
            return false;
        }
        profiles.insertIfAbsent(userId, status.name(), statusChangedAt, now);
        return true;
    }

    /** Kullanıcının kendi isteği için: profil yoksa {@code ACTIVE} açar; hesap silinmişse {@code 404}. */
    void provisionOrReject(UUID userId, Instant now) {
        if (!provision(userId, AccountStatus.ACTIVE, null, now)) {
            throw new UserException(UserErrorCode.PROFILE_NOT_FOUND);
        }
    }

    /** Hesabı kilitler ve silinmemiş olduğunu söyler; profil dışı yansıma yazmadan önce çağrılır. */
    boolean isActiveIdentity(UUID userId) {
        // Önce kilit, sonra kontrol: süren bir hesap silme ile profil açma iç içe geçemez.
        erased.lock(userId);
        return !erased.isErased(userId);
    }
}
