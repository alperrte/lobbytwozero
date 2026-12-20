package com.ltz.content.domain.entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import com.ltz.content.domain.enums.CommentStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Habere yazılan yorum (V200). Tek seviye yanıt: {@code parentId} yalnız kök yorumu gösterir. Metin düz metindir (HTML
 * yorumlanmaz). Yazar kendi yorumunu siler ({@link CommentStatus#DELETED}, metin kalıcı olarak temizlenir); moderatör ya da
 * yönetici kaldırır ({@link CommentStatus#REMOVED}). {@code authorId} başka servisin referansıdır (REF).
 */
@Entity
@Table(name = "content_comments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContentComment {

	public static final int MAX_BODY_LENGTH = 2000;

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "content_id", nullable = false, updatable = false)
	private UUID contentId;

	@Column(name = "parent_id", updatable = false)
	private UUID parentId;

	@Column(name = "author_id", nullable = false)
	private UUID authorId;

	@Column(length = MAX_BODY_LENGTH)
	private String body;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private CommentStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	public static ContentComment write(UUID contentId, UUID parentId, UUID authorId, String body, Instant now) {
		ContentComment comment = new ContentComment();
		comment.contentId = contentId;
		comment.parentId = parentId;
		comment.authorId = authorId;
		comment.body = body;
		comment.status = CommentStatus.VISIBLE;
		comment.createdAt = now;
		comment.updatedAt = now;
		return comment;
	}

	public boolean isVisible() {
		return status == CommentStatus.VISIBLE;
	}

	public boolean isOwnedBy(UUID userId) {
		return authorId.equals(userId);
	}

	/** Yazarın silmesi: metin kalıcı olarak temizlenir. */
	public void deleteByAuthor(Instant now) {
		status = CommentStatus.DELETED;
		body = null;
		updatedAt = now;
	}

	/** Moderatör ya da yönetici kararıyla kaldırma; metin okuma yollarında gösterilmez. */
	public void remove(Instant now) {
		status = CommentStatus.REMOVED;
		updatedAt = now;
	}

	public boolean isRemoved() {
		return status == CommentStatus.REMOVED;
	}

	/** Moderasyon kaldırmasının geri alınması (admin RESTORE kararı): metin kaldırmada saklandığı için yorum aynen döner. */
	public void restore(Instant now) {
		status = CommentStatus.VISIBLE;
		updatedAt = now;
	}
}
