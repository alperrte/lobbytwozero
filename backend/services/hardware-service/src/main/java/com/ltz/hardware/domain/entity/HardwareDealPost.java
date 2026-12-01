package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.DealCategory;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealCurrency;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Entity
@Table(name = "hardware_deal_posts")
@Getter
public class HardwareDealPost {
    private static final Duration MAX_END = Duration.ofDays(366);

    @Id private UUID id;
    @Column(name = "author_id", nullable = false, updatable = false) private UUID authorId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24) private DealCategory category;
    @Column(length = 160) private String title;
    @Column(length = 5000) private String body;
    @Column(name = "source_name", length = 80) private String sourceName;
    @Column(name = "source_url", length = 2048) private String sourceUrl;
    @Column(name = "old_price", precision = 12, scale = 2) private BigDecimal oldPrice;
    @Column(name = "new_price", precision = 12, scale = 2) private BigDecimal newPrice;
    @Enumerated(EnumType.STRING)
    @Column(length = 3) private DealCurrency currency;
    @Column(name = "ends_at") private Instant endsAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private DealContentStatus status;
    /** Counters change only through atomic bulk updates, so an author edit never overwrites them. */
    @Column(name = "upvote_count", insertable = false, updatable = false) private int upvoteCount;
    @Column(name = "downvote_count", insertable = false, updatable = false) private int downvoteCount;
    @Column(name = "comment_count", insertable = false, updatable = false) private int commentCount;
    @Column(name = "popularity_score", insertable = false, updatable = false) private Integer popularityScore;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "deleted_at") private Instant deletedAt;

    protected HardwareDealPost() { }

    public HardwareDealPost(UUID authorId, DealCategory category, String title, String body, String sourceName,
            String sourceUrl, BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt) {
        id = UUID.randomUUID();
        this.authorId = Objects.requireNonNull(authorId);
        status = DealContentStatus.VISIBLE;
        createdAt = Instant.now();
        apply(category, title, body, sourceName, sourceUrl, oldPrice, newPrice, currency, endsAt);
    }

    public void requireVersion(long expected) {
        if (version == null || version != expected) throw new HardwareConflictException();
    }

    public void update(DealCategory category, String title, String body, String sourceName, String sourceUrl,
            BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt) {
        if (status != DealContentStatus.VISIBLE) throw new HardwareConflictException();
        apply(category, title, body, sourceName, sourceUrl, oldPrice, newPrice, currency, endsAt);
    }

    public void delete() {
        if (status == DealContentStatus.DELETED) throw new HardwareConflictException();
        status = DealContentStatus.DELETED;
        title = null;
        body = null;
        sourceName = null;
        sourceUrl = null;
        oldPrice = null;
        newPrice = null;
        currency = null;
        endsAt = null;
        touch();
        deletedAt = updatedAt;
    }

    public boolean expired(Instant now) { return endsAt != null && !endsAt.isAfter(now); }

    private void apply(DealCategory category, String title, String body, String sourceName, String sourceUrl,
            BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt) {
        this.category = Objects.requireNonNull(category);
        this.title = clean(title, 3, 160, true);
        this.body = clean(body, 10, 5000, false);
        this.sourceName = sourceName == null || sourceName.isBlank() ? null : clean(sourceName, 1, 80, true);
        this.sourceUrl = DealUrl.clean(sourceUrl);
        this.oldPrice = price(oldPrice);
        this.newPrice = price(newPrice);
        if ((this.oldPrice != null || this.newPrice != null) && currency == null) {
            throw new IllegalArgumentException("Fiyat için para birimi gerekli");
        }
        this.currency = this.oldPrice == null && this.newPrice == null ? null : currency;
        var now = Instant.now();
        if (endsAt != null && (endsAt.isBefore(now.minusSeconds(60)) || endsAt.isAfter(now.plus(MAX_END)))) {
            throw new IllegalArgumentException("Geçersiz bitiş tarihi");
        }
        this.endsAt = endsAt;
        touch();
    }

    private static String clean(String value, int min, int max, boolean singleLine) {
        var result = HardwareReviewText.clean(value, max);
        if (result.length() < min || (singleLine && result.indexOf('\n') >= 0)) {
            throw new IllegalArgumentException("Geçersiz metin");
        }
        return result;
    }

    private static BigDecimal price(BigDecimal value) {
        if (value == null) return null;
        if (value.signum() < 0 || value.scale() > 2 || value.precision() - value.scale() > 10) {
            throw new IllegalArgumentException("Geçersiz fiyat");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private void touch() {
        var now = Instant.now();
        updatedAt = updatedAt != null && !now.isAfter(updatedAt) ? updatedAt.plusNanos(1000) : now;
    }
}
