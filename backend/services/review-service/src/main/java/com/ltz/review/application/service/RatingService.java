package com.ltz.review.application.service;

import com.ltz.review.api.dto.response.RatingResponse;
import com.ltz.review.application.port.GameCatalogPort;
import com.ltz.review.domain.exception.ReviewException;
import com.ltz.review.infrastructure.persistence.repository.RatingRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class RatingService {
    private final GameCatalogPort games;
    private final RatingWriter writer;
    private final RatingRepository ratings;

    public RatingService(GameCatalogPort games, RatingWriter writer, RatingRepository ratings) {
        this.games = games;
        this.writer = writer;
        this.ratings = ratings;
    }

    private static final BigDecimal MIN = new BigDecimal("0.5");
    private static final BigDecimal MAX = BigDecimal.TEN;

    public RatingResponse rate(UUID userId, UUID gameId, BigDecimal rating) {
        if (rating == null || rating.compareTo(MIN) < 0 || rating.compareTo(MAX) > 0 || rating.multiply(BigDecimal.TWO).stripTrailingZeros().scale() > 0) {
            throw new ReviewException(400, "Puan 0,5 ile 10 arasında ve 0,5 adımlı olmalıdır.");
        }
        games.requireAvailable(gameId);
        return writer.put(userId, gameId, rating);
    }

    public RatingResponse get(UUID userId, UUID gameId) {
        return ratings.find(userId, gameId).orElseThrow(() -> new ReviewException(404, "Puan bulunamadı."));
    }
}
