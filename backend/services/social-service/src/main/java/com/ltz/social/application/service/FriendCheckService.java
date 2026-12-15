package com.ltz.social.application.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.social.infrastructure.persistence.repository.FriendshipRepository;

import lombok.RequiredArgsConstructor;

/** Verilen kişilerden hangileri arkadaş. Engel arkadaşlığı bitirdiği için engelli çiftler burada görünmez. */
@Service
@RequiredArgsConstructor
public class FriendCheckService {

    private final FriendshipRepository friendships;

    /** {@code otherUserIds} içinden {@code userId} ile arkadaş olanlar. */
    @Transactional(readOnly = true)
    public List<UUID> friendsAmong(UUID userId, List<UUID> otherUserIds) {
        return friendships.findFriendIdsAmong(userId, otherUserIds);
    }
}
