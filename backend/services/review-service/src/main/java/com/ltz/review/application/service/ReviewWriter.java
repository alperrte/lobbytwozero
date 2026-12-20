package com.ltz.review.application.service;

import com.ltz.review.domain.entity.ReviewStatus;
import com.ltz.review.api.dto.response.ReviewResponse;
import com.ltz.review.application.mapper.ReviewMapper;
import com.ltz.review.domain.entity.Review;
import com.ltz.review.domain.exception.ReviewException;
import com.ltz.review.infrastructure.persistence.repository.ReviewRepository;
import com.ltz.review.infrastructure.persistence.repository.AccountWriteLock;
import com.ltz.review.infrastructure.persistence.repository.ReviewLikeRepository;
import com.ltz.review.infrastructure.persistence.repository.UserSummaryOutbox;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewWriter {

    private final ReviewRepository reviews;
    private final AccountWriteLock accounts;
    private final ReviewLikeRepository likes;
    private final UserSummaryOutbox outbox;
    private final GameIdentityGuard identityGuard;

    public ReviewWriter(ReviewRepository reviews, AccountWriteLock accounts, ReviewLikeRepository likes, UserSummaryOutbox outbox,
            GameIdentityGuard identityGuard) {
        this.reviews = reviews;
        this.accounts = accounts;
        this.likes = likes;
        this.outbox = outbox;
        this.identityGuard = identityGuard;
    }

    @Transactional(timeout = 4)
    public ReviewResponse create(UUID userId, UUID gameId, String body) {
        accounts.requireWritable(userId);
        identityGuard.requireWritable(gameId); // GAME-26: açık kimlik operasyonu olan oyuna yeni ilişki yazılmaz
        // Silinmiş inceleme sayılmaz. Kullanıcının bir oyun için yalnızca bir aktif incelemesi olabilir, gizli ve arşivli kayıtlar da aktif sayılır.
        if (reviews.existsByUserIdAndGameIdAndStatusNot(userId, gameId, ReviewStatus.DELETED))
            throw new ReviewException(409, "Bu oyun için zaten aktif incelemeniz var.");
        var review = reviews.saveAndFlush(new Review(userId, gameId, body, now()));
        outbox.touch(userId, now());
        return ReviewMapper.response(review, userId);
    }

    @Transactional(timeout = 4)
    public ReviewResponse update(UUID userId, UUID reviewId, long version, String body) {
        accounts.requireWritable(userId);
        var review = owned(userId, reviewId);
        if (ReviewStatus.DELETED.equals(review.getStatus())) throw new ReviewException(404, "İnceleme bulunamadı.");
        if (!ReviewStatus.VISIBLE.equals(review.getStatus())) throw moderated();
        // İyimser sürüm denetimi: istemcinin okuduğu sürüm güncel değilse araya başka bir değişiklik girmiştir; 409 ile yeniden okuması istenir.
        if (review.getVersion() != version) throw new ReviewException(409, "İnceleme sürümü güncel değil.");
        review.edit(body, now());
        reviews.flush();
        return ReviewMapper.response(review, userId);
    }

    private Review owned(UUID userId, UUID reviewId) {
        // Satır kilitlenir; aynı incelemeyi değiştiren iki istek sırayla işlenir. Sahiplik kilitten sonra denetlenir.
        var review = reviews.lockById(reviewId).orElseThrow(() -> new ReviewException(404, "İnceleme bulunamadı."));
        if (!userId.equals(review.getUserId())) throw new ReviewException(403, "Bu inceleme için yetkiniz yok.");
        return review;
    }

    @Transactional(timeout = 4)
    public void delete(UUID userId, UUID reviewId, long version) {
        accounts.requireWritable(userId);
        if (version < 0) throw new ReviewException(400, "Sürüm negatif olamaz.");
        var review = owned(userId, reviewId);
        if (ReviewStatus.DELETED.equals(review.getStatus())) return;
        // ARCHIVED kalıcı moderasyondur: yazar silerek kanıtı yok edemez. HIDDEN geri alınabilir ve yazar tarafından silinebilir.
        if (ReviewStatus.ARCHIVED.equals(review.getStatus())) throw moderated();
        // İyimser sürüm denetimi: istemcinin okuduğu sürüm güncel değilse araya başka bir değişiklik girmiştir; 409 ile yeniden okuması istenir.
        if (review.getVersion() != version) throw new ReviewException(409, "İnceleme sürümü güncel değil.");
        review.remove(now());
        reviews.flush();
        // İnceleme, beğeniler ve profil özeti işareti aynı transaction’da güncellenir.
        likes.removeForReview(reviewId);
        outbox.touch(userId, now());
    }

    private static ReviewException moderated() {
        return new ReviewException(403, "REVIEW_MODERATED", "Bu inceleme moderasyon nedeniyle değiştirilemez.");
    }

    private static Instant now() { return Instant.now().truncatedTo(ChronoUnit.MICROS); }
}
