package com.ltz.social.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.social.domain.entity.FriendRequest;
import com.ltz.social.domain.entity.FriendshipId;
import com.ltz.social.domain.entity.UserBlockId;
import com.ltz.social.domain.enums.RelationshipStatus;
import com.ltz.social.infrastructure.persistence.repository.FriendRequestRepository;
import com.ltz.social.infrastructure.persistence.repository.FriendshipRepository;
import com.ltz.social.infrastructure.persistence.repository.UserBlockRepository;

import lombok.RequiredArgsConstructor;

/**
 * Kullanıcının tek bir hesapla ilişkisi. Yalnız kendi koyduğu engel {@code BLOCKED} döner; karşı tarafın engeli
 * sızdırılmaz ({@code NONE} görünür, istek gönderme mevcut kurallarla reddedilir).
 */
@Service
@RequiredArgsConstructor
public class RelationshipService {

    private final FriendshipRepository friendships;
    private final FriendRequestRepository requests;
    private final UserBlockRepository blocks;

    /** Sırayla bakılır: kendisi → benim engelim → arkadaş → bekleyen istek → ilişki yok. */
    @Transactional(readOnly = true)
    public RelationshipView relationship(UUID userId, UUID otherId) {
        if (userId.equals(otherId)) {
            return new RelationshipView(otherId, RelationshipStatus.SELF, null);
        }
        if (blocks.existsById(new UserBlockId(userId, otherId))) {
            return new RelationshipView(otherId, RelationshipStatus.BLOCKED, null);
        }
        if (friendships.existsById(FriendshipId.of(userId, otherId))) {
            return new RelationshipView(otherId, RelationshipStatus.FRIEND, null);
        }
        return requests.findPendingBetween(userId, otherId).stream()
                .findFirst()
                .map(request -> pending(userId, otherId, request))
                .orElseGet(() -> new RelationshipView(otherId, RelationshipStatus.NONE, null));
    }

    /** Bekleyen isteği "ben gönderdim" ya da "bana geldi" diye ayırır. */
    private static RelationshipView pending(UUID userId, UUID otherId, FriendRequest request) {
        RelationshipStatus status = request.getSenderId().equals(userId)
                ? RelationshipStatus.REQUEST_SENT
                : RelationshipStatus.REQUEST_RECEIVED;
        return new RelationshipView(otherId, status, request.getId());
    }
}
