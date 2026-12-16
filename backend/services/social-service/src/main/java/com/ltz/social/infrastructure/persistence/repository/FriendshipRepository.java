package com.ltz.social.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.social.domain.entity.Friendship;
import com.ltz.social.domain.entity.FriendshipId;

/** {@code friendships} tablosu. Her çift tek satırdır; sorgular iki sütuna da bakar. */
public interface FriendshipRepository extends JpaRepository<Friendship, FriendshipId> {

    /**
     * Kullanıcının arkadaşlıkları, en yeniden eskiye; eşitlikte arkadaşın kimliği azalan. Çift tek satırdır, bu
     * yüzden "arkadaş", satırın kullanıcı olmayan tarafıdır.
     */
    @Query("""
            select f from Friendship f
            where f.id.userLowId = :userId or f.id.userHighId = :userId
            order by f.createdAt desc,
                     (case when f.id.userLowId = :userId then f.id.userHighId else f.id.userLowId end) desc""")
    List<Friendship> findFirstPage(@Param("userId") UUID userId, Limit limit);

    /** Sonraki sayfa: imleçteki arkadaşlıktan eskiler. */
    @Query("""
            select f from Friendship f
            where (f.id.userLowId = :userId or f.id.userHighId = :userId)
              and (f.createdAt < :createdAt
                   or (f.createdAt = :createdAt
                       and (case when f.id.userLowId = :userId then f.id.userHighId else f.id.userLowId end)
                           < :friendId))
            order by f.createdAt desc,
                     (case when f.id.userLowId = :userId then f.id.userHighId else f.id.userLowId end) desc""")
    List<Friendship> findPageAfter(@Param("userId") UUID userId, @Param("createdAt") Instant createdAt,
            @Param("friendId") UUID friendId, Limit limit);

    /** Verilen kişilerden arkadaş olanlar. */
    @Query("""
            select case when f.id.userLowId = :userId then f.id.userHighId else f.id.userLowId end from Friendship f
            where (f.id.userLowId = :userId and f.id.userHighId in :others)
               or (f.id.userHighId = :userId and f.id.userLowId in :others)""")
    List<UUID> findFriendIdsAmong(@Param("userId") UUID userId, @Param("others") Collection<UUID> others);

    /** Hesap silme: kullanıcının dahil olduğu tüm arkadaşlıklar. */
    @Modifying
    @Query("delete from Friendship f where f.id.userLowId = :accountId or f.id.userHighId = :accountId")
    int deleteAllOf(@Param("accountId") UUID accountId);

    /** Projeksiyon aktarımı: tüm arkadaşlıklar, (low, high) anahtar sırasıyla ve verilen anahtardan sonra. */
    @Query("""
            select f from Friendship f
            where f.id.userLowId > :low or (f.id.userLowId = :low and f.id.userHighId > :high)
            order by f.id.userLowId, f.id.userHighId""")
    List<Friendship> findBatchAfter(@Param("low") UUID low, @Param("high") UUID high, Limit limit);

    /** Atomik silme: eşzamanlı iki çıkarma isteğinden yalnız biri 1 döner. */
    @Modifying
    @Query("delete from Friendship f where f.id = :id")
    int deleteByFriendshipId(@Param("id") FriendshipId id);
}
