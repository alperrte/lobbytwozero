package com.ltz.community.domain.entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import com.ltz.community.domain.enums.GameContentType;
import com.ltz.community.domain.enums.PostCategory;
import com.ltz.community.domain.enums.PostStatus;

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
 * Topluluk gönderisi. Tek tabloda dört türü taşır: sıradan gönderi, forum konusu ({@code forumId} dolu), oyuna bağlı
 * türlü içerik ({@code contentType} dolu; rehber, easter egg, oyuncu deneyimi) ve repost ({@code repostOfId} dolu).
 * Gönderi silinmez, durumu değişir (soft delete); beğeni/yorum/repost sayaçları yalnız atomik sorgularla güncellenir.
 * Eşzamanlı düzenleme çakışmaları {@code @Version} ile yakalanır.
 */
@Entity
@Table(name = "posts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Post {

	public static final int BODY_MAX_LENGTH = 5000;

	/** Satır sonu ve sekme dışındaki kontrol karakterlerini reddeder. */
	public static final String BODY_ALLOWED_CHARACTERS = "[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*";

	public static final int TITLE_MAX_LENGTH = 120;

	/** Başlıkta kontrol karakteri (satır sonu dahil) bulunamaz; başlık tek satırlık düz metindir. */
	public static final String TITLE_ALLOWED_CHARACTERS = "[^\\x00-\\x1F\\x7F]*";

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "author_id", nullable = false, updatable = false)
	private UUID authorId;

	@Column(name = "game_id")
	private UUID gameId;

	/** Konunun açıldığı forum (COM-19); null ise forum dışı gönderi. Oluşturulduktan sonra değişmez. */
	@Column(name = "forum_id", updatable = false)
	private UUID forumId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 32)
	private PostCategory category;

	/**
	 * Oyuna bağlı içerik türü (GAME-11); null ise sıradan topluluk gönderisidir. {@code category}'den bağımsızdır ve
	 * oluşturulduktan sonra değişmez; eski gönderilere sonradan tür atanmaz.
	 */
	@Enumerated(EnumType.STRING)
	@Column(name = "content_type", updatable = false, length = 32)
	private GameContentType contentType;

	/**
	 * Türlü içerikte zorunlu, forum konusunda (V186) başlıktır (1-120 karakter); forum dışı sıradan gönderide null'dır.
	 * V186 öncesi açılmış forum konuları başlıksız (null) kalabilir.
	 */
	@Column(length = TITLE_MAX_LENGTH)
	private String title;

	/** Repost'ta isteğe bağlı kısa yorumdur (null olabilir); repost olmayan gönderide her zaman doludur. */
	@Column
	private String body;

	/** Repost ise ORİJİNAL (repost olmayan) gönderinin kimliği; aksi halde null. Oluşturulduktan sonra değişmez. */
	@Column(name = "repost_of_id", updatable = false)
	private UUID repostOfId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 32)
	private PostStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	/**
	 * Beğeni/yorum sayaçları yalnız atomik {@code update ... set x = x + 1} sorgularıyla değişir
	 * (bkz. {@code PostRepository}); {@code updatable = false} olduğundan gönderi düzenlerken bayat bir değer
	 * geri yazılıp sayaç ezilmez.
	 */
	@Column(name = "like_count", nullable = false, updatable = false)
	private int likeCount;

	@Column(name = "comment_count", nullable = false, updatable = false)
	private int commentCount;

	/** Aşağı oy sayısı (V184); {@code likeCount} yukarı oy sayısıdır. Yalnız atomik sorgularla değişir. */
	@Column(name = "downvote_count", nullable = false, updatable = false)
	private int downvoteCount;

	/** Veritabanı tarafından hesaplanır ({@code like_count + comment_count}); popülerlik sıralaması için. */
	@Column(name = "popularity_score", insertable = false, updatable = false)
	private int popularityScore;

	/**
	 * Görünür (VISIBLE) repost sayısı (V189); veritabanı trigger'ı aynı transaction'da tutar, entity yazmaz. "En fazla
	 * yeniden paylaşılan" sıralaması için.
	 */
	@Column(name = "repost_count", insertable = false, updatable = false)
	private int repostCount;

	@Version
	private Long version;

	/** Oyunsuz, kategorisiz (GENERAL) sıradan gönderi yayımlar. */
	public static Post publish(UUID authorId, String body, Instant now) {
		return publish(authorId, body, null, now);
	}

	/** {@code gameId} isteğe bağlıdır ve game-service doğrulamasından sonra verilmelidir. */
	public static Post publish(UUID authorId, String body, UUID gameId, Instant now) {
		return publish(authorId, body, gameId, null, now);
	}

	/** {@code category} verilmezse {@link PostCategory#GENERAL} atanır. */
	public static Post publish(UUID authorId, String body, UUID gameId, PostCategory category, Instant now) {
		return publishInForum(authorId, null, body, gameId, category, now);
	}

	/** Forum konusu olarak yayımlar; {@code forumId} görünür bir forumu göstermelidir (servis doğrular). */
	public static Post publishInForum(UUID authorId, UUID forumId, String body, UUID gameId, PostCategory category,
			Instant now) {
		Post post = new Post();
		post.forumId = forumId;
		post.authorId = authorId;
		post.body = body;
		post.gameId = gameId;
		post.category = category == null ? PostCategory.GENERAL : category;
		post.status = PostStatus.VISIBLE;
		post.createdAt = now;
		post.updatedAt = now;
		return post;
	}

	/** Başlıklı forum konusu yayımlar; başlık boş olmamalıdır ve {@code forumId} görünür bir forumu göstermelidir (servis doğrular). */
	public static Post publishForumTopic(UUID authorId, UUID forumId, String title, String body, UUID gameId,
			PostCategory category, Instant now) {
		Post post = publishInForum(authorId, forumId, body, gameId, category, now);
		post.title = title;
		return post;
	}

	/**
	 * Oyuna bağlı türlü içerik (rehber, easter egg, oyuncu deneyimi) yayımlar. {@code gameId} game-service
	 * doğrulamasından sonra verilmelidir; türlü içerik forum konusu ya da repost olamaz (servis doğrular).
	 */
	public static Post publishGameContent(UUID authorId, UUID gameId, GameContentType contentType, String title,
			String body, Instant now) {
		Post post = publish(authorId, body, gameId, null, now);
		post.contentType = contentType;
		post.title = title;
		return post;
	}

	/**
	 * Orijinal gönderiyi kaynağa atıfla yeniden paylaşır. İçerik kopyalanmaz, yalnız {@code originalId} saklanır;
	 * {@code comment} (null olabilir) reposter'ın kısa notudur. {@code originalId} repost olmayan gönderiyi göstermelidir
	 * (servis doğrular).
	 */
	public static Post repost(UUID reposterId, UUID originalId, String comment, Instant now) {
		Post post = new Post();
		post.authorId = reposterId;
		post.repostOfId = originalId;
		post.body = comment;
		post.category = PostCategory.GENERAL;
		post.status = PostStatus.VISIBLE;
		post.createdAt = now;
		post.updatedAt = now;
		return post;
	}

	/** Oyuna bağlı türlü içerik mi? */
	public boolean isGameContent() {
		return contentType != null;
	}

	/** Bir forumda açılmış konu mu? */
	public boolean isForumTopic() {
		return forumId != null;
	}

	/** Başlık taşıyabilen gönderi: türlü içerik ya da forum konusu. */
	public boolean acceptsTitle() {
		return isGameContent() || isForumTopic();
	}

	/** Başka bir gönderinin yeniden paylaşımı mı? */
	public boolean isRepost() {
		return repostOfId != null;
	}

	/** Gönderiyi yazan kullanıcı verilen kullanıcı mı (sahiplik denetimi için)? */
	public boolean isOwnedBy(UUID userId) {
		return authorId.equals(userId);
	}

	/**
	 * Soft delete: satır fiziksel silinmez, böylece sonraki fazlardaki yorum/beğeni/repost kayıtları
	 * orphan kalmaz; okuma sorguları DELETED gönderiyi hariç tutar.
	 */
	public void markDeleted(Instant now) {
		this.status = PostStatus.DELETED;
		this.deletedAt = now;
		this.updatedAt = now;
	}

	/** Moderasyonla gizleme: yalnız herkese açık gönderi gizlenir. Değişiklik olduysa true döner. */
	public boolean hide(Instant now) {
		if (status != PostStatus.VISIBLE) {
			return false;
		}
		this.status = PostStatus.HIDDEN;
		this.updatedAt = now;
		return true;
	}

	/** Moderasyonla gizlenmiş gönderiyi yeniden açar; silinmiş gönderi geri getirilmez. */
	public boolean restore(Instant now) {
		if (status != PostStatus.HIDDEN) {
			return false;
		}
		this.status = PostStatus.VISIBLE;
		this.updatedAt = now;
		return true;
	}

	/** Kategoriyi değiştirir; aynı değerse hiçbir şey yapmaz ({@code updatedAt} değişmez). */
	public void changeCategory(PostCategory newCategory, Instant now) {
		if (newCategory == category) {
			return;
		}
		this.category = newCategory;
		this.updatedAt = now;
	}

	/** Oyun bağlantısını ekler ya da değiştirir; çağıran oyunun katalogda doğrulandığından emin olmalıdır. */
	public void linkGame(UUID newGameId, Instant now) {
		if (newGameId.equals(gameId)) {
			return;
		}
		this.gameId = newGameId;
		this.updatedAt = now;
	}

	/** Oyun bağlantısını kaldırır; zaten bağlı değilse hiçbir şey yapmaz. */
	public void unlinkGame(Instant now) {
		if (gameId == null) {
			return;
		}
		this.gameId = null;
		this.updatedAt = now;
	}

	/** Yalnız türlü içerik ve forum konusu başlık taşır; çağıran {@link #acceptsTitle()} olduğunu doğrular. */
	public void editTitle(String newTitle, Instant now) {
		if (newTitle.equals(title)) {
			return;
		}
		this.title = newTitle;
		this.updatedAt = now;
	}

	/** Gövdeyi değiştirir; aynı metinse {@code updatedAt} dokunulmaz. */
	public void editBody(String newBody, Instant now) {
		if (newBody.equals(body)) {
			return;
		}
		this.body = newBody;
		this.updatedAt = now;
	}
}
