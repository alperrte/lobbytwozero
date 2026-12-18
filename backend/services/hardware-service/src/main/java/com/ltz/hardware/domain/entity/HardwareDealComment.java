package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * Fırsat gönderisine yapılan yorum ({@code hardware_deal_comments} tablosu); {@code parentId}
 * doluysa yanıttır. Silme yumuşaktır: durum DELETED olur ve gövde null'lanır, satır ağaç yapısı
 * için kalır. İyimser kilitleme {@code version} ile yapılır.
 */
@Entity
@Table(name = "hardware_deal_comments")
@Getter
public class HardwareDealComment {
    /** Yorum metni üst sınırı; {@code body} kolonu ve DTO body alanıyla aynıdır. */
    public static final int BODY_MAX_LENGTH = 2000;

    @Id private UUID id;
    @Column(name = "post_id", nullable = false, updatable = false) private UUID postId;
    @Column(name = "parent_id", updatable = false) private UUID parentId;
    @Column(name = "author_id", nullable = false, updatable = false) private UUID authorId;
    @Column(length = BODY_MAX_LENGTH) private String body;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private DealContentStatus status;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "deleted_at") private Instant deletedAt;

    protected HardwareDealComment() { }

    public HardwareDealComment(UUID postId, UUID parentId, UUID authorId, String body) {
        id = UUID.randomUUID();
        this.postId = Objects.requireNonNull(postId);
        this.parentId = parentId;
        this.authorId = Objects.requireNonNull(authorId);
        this.body = HardwareReviewText.clean(body, BODY_MAX_LENGTH);
        status = DealContentStatus.VISIBLE;
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    /**
     * İstemcinin gördüğü sürüm güncel değilse (iyimser kilitleme) HardwareConflictException
     * fırlatır.
     */
    public void requireVersion(long expected) {
        if (version == null || version != expected) throw new HardwareConflictException();
    }

    /**
     * Yorumu yumuşak siler: gövde temizlenir, {@code deletedAt} ile {@code updatedAt} aynı anı
     * taşır. Zaten silinmişse HardwareConflictException fırlatır.
     */
    public void delete() {
        if (status == DealContentStatus.DELETED) throw new HardwareConflictException();
        status = DealContentStatus.DELETED;
        body = null;
        updatedAt = UpdateInstant.next(updatedAt);
        deletedAt = updatedAt;
    }
}
