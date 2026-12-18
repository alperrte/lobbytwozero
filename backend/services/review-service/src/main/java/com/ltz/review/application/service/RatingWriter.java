package com.ltz.review.application.service;

import com.ltz.review.api.dto.response.RatingResponse;
import com.ltz.review.infrastructure.persistence.repository.RatingRepository;
import com.ltz.review.infrastructure.persistence.repository.AccountWriteLock;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RatingWriter {
    private final RatingRepository ratings;
    private final AccountWriteLock accounts;
    private final GameIdentityGuard identityGuard;

    public RatingWriter(RatingRepository ratings, AccountWriteLock accounts, GameIdentityGuard identityGuard) {
        this.ratings = ratings;
        this.accounts = accounts;
        this.identityGuard = identityGuard;
    }

    @Transactional(timeout = 4)
    public RatingResponse put(UUID userId, UUID gameId, BigDecimal rating) {
        Objects.requireNonNull(rating, "rating"); // yarım yıldız: kesin değer BigDecimal; null kolon sınırına inmez
        accounts.requireWritable(userId);
        identityGuard.requireWritable(gameId); // GAME-26: açık kimlik operasyonu olan oyuna yeni ilişki yazılmaz
        ratings.put(userId, gameId, rating);
        return ratings.find(userId, gameId).orElseThrow();
    }
}
