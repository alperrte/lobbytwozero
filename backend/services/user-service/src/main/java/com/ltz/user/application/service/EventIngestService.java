package com.ltz.user.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.user.domain.entity.UserProfile;
import com.ltz.user.domain.enums.AccountStatus;
import com.ltz.user.domain.exception.UserErrorCode;
import com.ltz.user.domain.exception.UserException;
import com.ltz.user.infrastructure.persistence.repository.InboxEventRepository;
import com.ltz.user.infrastructure.persistence.repository.UserProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servisler arası olay girişi (inbox). Olay, etkisiyle <b>aynı transaction'da</b> {@code inbox_events} tablosuna
 * yazılır: aynı {@code eventId} ikinci kez gelirse hiçbir şey değişmez ({@link EventOutcome#DUPLICATE}); yük geçersizse
 * transaction geri alınır ve olay işlenmiş sayılmaz. Bu servisin ilgilenmediği olay türü {@link EventOutcome#IGNORED}
 * olur ve kaydedilmez, böylece üretici yeniden denemez. Olay yükü ve hesap kimliği tabloya yazılmaz.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventIngestService {

    static final String AUTH_PRODUCER = "auth-service";
    private static final int SUPPORTED_VERSION = 1;

    private final InboxEventRepository inbox;
    private final UserProfileRepository profiles;
    private final ProfileProvisioner provisioner;
    private final ProjectionEventHandler projections;
    private final LinkedAccountEventHandler linkedAccounts;
    private final Clock clock;

    /** Olayı doğrular, ilk kez geliyorsa türüne göre uygular ve sonucu döner. */
    @Transactional
    public EventOutcome ingest(IncomingEvent event) {
        Optional<EventType> type = EventType.find(event.eventType());
        if (type.isEmpty()) {
            return EventOutcome.IGNORED;
        }
        // Bir servis yalnız kendi olay türünü gönderebilir.
        if (!type.get().producer().equals(event.producer())) {
            throw new UserException(UserErrorCode.EVENT_PRODUCER_MISMATCH);
        }
        if (event.eventVersion() != SUPPORTED_VERSION) {
            throw new UserException(UserErrorCode.INVALID_EVENT);
        }
        Instant now = clock.instant();
        // Olay birden çok kez teslim edilebilir; yalnız ilk kez görülen eventId uygulanır.
        if (inbox.recordIfNew(event.eventId(), event.eventType(), event.producer(), now) == 0) {
            return EventOutcome.DUPLICATE;
        }
        apply(type.get(), event, now);
        return EventOutcome.PROCESSED;
    }

    /** Olayı türüne göre ilgili işleyiciye yönlendirir. */
    private void apply(EventType type, IncomingEvent event, Instant now) {
        switch (type) {
            case USER_REGISTERED -> applyUserRegistered(event, now);
            case ACCOUNT_STATUS_CHANGED -> applyAccountStatusChanged(event, now);
            // E-posta User'da tutulmaz: olay doğrulanıp kaydedilir, profil değişmez.
            case ACCOUNT_EMAIL_CHANGED -> requireAccountId(event);
            case EXTERNAL_IDENTITY_LINKED -> linkedAccounts.linked(event, now);
            case EXTERNAL_IDENTITY_UNLINKED -> linkedAccounts.unlinked(event, now);
            case FRIENDSHIP_CHANGED -> projections.friendshipChanged(event);
            case USER_BLOCKED -> projections.blockChanged(event, true);
            case USER_UNBLOCKED -> projections.blockChanged(event, false);
            case LIBRARY_SUMMARY_CHANGED -> projections.librarySummaryChanged(event);
            case REVIEW_SUMMARY_CHANGED -> projections.reviewSummaryChanged(event);
        }
    }

    /** Hesap ACTIVE olunca profili açar ya da var olan profile kullanıcı adı kopyasını yazar. Durumu değiştirmez. */
    private void applyUserRegistered(IncomingEvent event, Instant now) {
        UUID accountId = requireAccountId(event);
        String username = text(event.payload(), "username");
        if (!UserProfile.USERNAME_FORMAT.matcher(username).matches()) {
            throw new UserException(UserErrorCode.INVALID_EVENT);
        }
        // Hesap silinmişse geç gelen olay profili geri açmaz.
        if (!provisioner.provision(accountId, AccountStatus.ACTIVE, null, now)) {
            return;
        }
        UserProfile profile = profiles.findById(accountId).orElseThrow();
        profile.applyUsername(username, now);
        profile.applyMemberSince(event.occurredAt(), now);
    }

    /**
     * Hesap durumunu eşitler. Profil henüz yoksa yalnız kısıtlayıcı durumlar kaydedilir (askıya alınmış hesap sonradan
     * oluşan profille görünür hale gelmesin); ACTIVE gibi durumlar için profil ilk kullanımda zaten ACTIVE açılır.
     */
    private void applyAccountStatusChanged(IncomingEvent event, Instant now) {
        UUID accountId = requireAccountId(event);
        Optional<AccountStatus> parsed = AccountStatus.parse(text(event.payload(), "status"));
        if (parsed.isEmpty()) {
            log.warn("Unknown account status ignored: accountId={}", accountId);
            return;
        }
        AccountStatus status = parsed.get();
        Optional<UserProfile> existing = profiles.findById(accountId);
        if (existing.isPresent()) {
            existing.get().applyStatus(status, event.occurredAt(), now);
        } else if (status.isRestrictive()) {
            provisioner.provision(accountId, status, event.occurredAt(), now);
        }
    }

    /** Yükteki {@code accountId}, zarftaki {@code aggregateId} ile aynı hesabı göstermelidir. */
    private static UUID requireAccountId(IncomingEvent event) {
        UUID accountId = EventPayload.uuid(event.payload(), "accountId");
        if (!accountId.equals(event.aggregateId())) {
            throw EventPayload.invalid();
        }
        return accountId;
    }

    /** Yükteki zorunlu metin alanını okur. */
    private static String text(Map<String, Object> payload, String field) {
        return EventPayload.text(payload, field);
    }
}
