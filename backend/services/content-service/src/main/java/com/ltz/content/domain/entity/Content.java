package com.ltz.content.domain.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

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
 * Haber, resmî duyuru veya kullanıcı içeriği. Başlık, özet ve gövde {@link ContentTranslation} içinde tutulur. Yazar, tür
 * ve ilk dil oluşturulduktan sonra değişmez; istemci bu alanları düzenleme isteğiyle değiştiremez.
 *
 * <p>Durum geçişleri ({@link ContentStatus}): {@link #draft} → {@link #publish} → {@link #remove} ↔ {@link #restore}.
 * Entity yalnız kendi tutarlılığını korur (zaman damgaları, öne çıkarma ve kaldırma alanlarının birlikte değişmesi); kimin
 * hangi geçişi yapabileceği servis katmanında ({@code ContentAccess}, {@code ContentPublishingService}) denetlenir.
 * Eşzamanlı yazmaları {@code @Version} ile iyimser kilit yakalar.
 */
@Entity
@Table(name = "contents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Content {

	/** İstek dil vermediğinde içeriğin ilk dili ve gösterim dili. */
	public static final String DEFAULT_LOCALE = "tr";

	/** Silinen içeriğin parmak izi yerine yazılan nötr değer (64 sıfır); mükerrer indeksi silinmiş satırları zaten dışlar. */
	public static final String ERASED_HASH = "0".repeat(64);

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	/** Yazar (REF: auth hesabı); her zaman doğrulanmış oturumdan atanır ve sonradan değişmez. */
	@Column(name = "author_id", nullable = false, updatable = false)
	private UUID authorId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 32)
	private ContentType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 32)
	private ContentStatus status;

	/** İçeriğin ilk yazıldığı dil; çevirisi yoksa bu dil gösterilir ve bu dildeki çeviri silinemez. */
	@Column(name = "default_locale", nullable = false, updatable = false, length = 5)
	private String defaultLocale;

	/** Metnin parmak izi (SHA-256, onaltılık); (yazar, tür) başına mükerrer içeriği engeller. */
	@Column(name = "content_hash", nullable = false, length = 64)
	private String contentHash;

	/** LTZ oyun kataloğundaki ilişkili oyun (REF, isteğe bağlı); game-service doğrulamasından sonra verilir. */
	@Column(name = "game_id")
	private UUID gameId;

	/** Yayınlanma anı; taslakta null, yayınlandıktan sonra hiç değişmez. */
	@Column(name = "published_at")
	private Instant publishedAt;

	/** Haberin dayandığı kaynağın isteğe bağlı tek yayın tarihi (yalnız gösterim; yayın zamanını etkilemez). */
	@Column(name = "source_publication_date")
	private LocalDate sourcePublicationDate;

	/** Kaynak yayın tarihini yazar ({@code null} tarihi temizler); değişiklik zamanını servis günceller. */
	public void setSourcePublicationDate(LocalDate date) {
		this.sourcePublicationDate = date;
	}

	/** Yönetici öne çıkarması; {@code featuredAt} ve {@code featuredBy} bununla birlikte yazılır ve temizlenir. */
	@Column(nullable = false)
	private boolean featured;

	@Column(name = "featured_at")
	private Instant featuredAt;

	@Column(name = "featured_by")
	private UUID featuredBy;

	/** Moderatörce yayından kaldırma (CONT-10): yalnız {@code REMOVED} iken dolu; geri alınınca temizlenir (geçmiş ayrı tabloda). */
	@Column(name = "removed_at")
	private Instant removedAt;

	@Column(name = "removed_by")
	private UUID removedBy;

	@Column(name = "removed_reason", length = 500)
	private String removedReason;

	/** Bağlı etkinlik (REF event-service, isteğe bağlı); yalnız resmî duyuruda, event-service doğrulamasından sonra. */
	@Column(name = "event_id")
	private UUID eventId;

	/** Kampanya geçerliliği (FR-CONT-02): bitiş doluysa içerik kampanya içeriğidir; başlangıç isteğe bağlıdır. */
	@Column(name = "campaign_starts_at")
	private Instant campaignStartsAt;

	@Column(name = "campaign_ends_at")
	private Instant campaignEndsAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	/** Metin, üst veri, çeviri ya da öne çıkarma/kaldırma değişince güncellenir; oy ve yorum bunu değiştirmez. */
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	/** Silme işareti (soft delete); doluysa içerik hiçbir okuma yolunda görünmez. */
	@Column(name = "deleted_at")
	private Instant deletedAt;

	/** İyimser kilit: eşzamanlı iki yazmadan geç kalan {@code ObjectOptimisticLockingFailureException} ile 409 alır. */
	@Version
	private Long version;

	/** Yeni taslak. Yayın durumu istemciden gelmez: her içerik {@code DRAFT} başlar. */
	public static Content draft(UUID authorId, ContentType type, String locale, String contentHash, Instant now) {
		Content content = new Content();
		content.authorId = authorId;
		content.type = type;
		content.status = ContentStatus.DRAFT;
		content.defaultLocale = locale;
		content.contentHash = contentHash;
		content.createdAt = now;
		content.updatedAt = now;
		return content;
	}

	/** Verilen kullanıcı içeriğin yazarı mı. */
	public boolean isOwnedBy(UUID userId) {
		return authorId.equals(userId);
	}

	public boolean isDraft() {
		return status == ContentStatus.DRAFT;
	}

	/** Yayımlanmış ve silinmemiş mi; herkese açık okuma, oy, yorum ve rapor yalnız bu durumda geçerlidir. */
	public boolean isPublished() {
		return status == ContentStatus.PUBLISHED && !isDeleted();
	}

	/** Silme işareti konmuş mu. */
	public boolean isDeleted() {
		return deletedAt != null;
	}

	/** Moderatörce kaldırılmış ve silinmemiş içerik. */
	public boolean isRemoved() {
		return status == ContentStatus.REMOVED && !isDeleted();
	}

	/** Sahibi taslağını ve yayımlanmış içeriğini düzenleyebilir; kaldırılmış (REMOVED) ve arşivlenmiş içerik düzenlenemez. */
	public boolean isEditableByOwner() {
		return !isDeleted() && (status == ContentStatus.DRAFT || status == ContentStatus.PUBLISHED);
	}

	/**
	 * Sahibi, moderatörce kaldırılmış (REMOVED) içerik dışında her durumdaki içeriğini silebilir; kaldırılmış içerik
	 * moderasyon kaydı olarak korunur.
	 */
	public boolean isDeletableByOwner() {
		return !isDeleted() && status != ContentStatus.REMOVED;
	}

	/** Metin değişti: yeni parmak izi ve değişiklik zamanı kaydedilir. */
	public void revise(String newContentHash, Instant now) {
		this.contentHash = newContentHash;
		this.updatedAt = now;
	}

	/** Değişiklik zamanını günceller (kategori, kaynak, çeviri ya da oyun ilişkisi değiştiğinde). */
	public void touch(Instant now) {
		this.updatedAt = now;
	}

	/** Taslağı yayınlar (ön moderatör onayı yoktur, CONT-09). Yayın kuralları servis katmanında denetlenir. */
	public void publish(Instant now) {
		this.status = ContentStatus.PUBLISHED;
		this.publishedAt = now;
		this.updatedAt = now;
	}

	/** Yayımlanmış içeriği öne çıkarır; yetki (ADMIN) ve durum denetimi servis katmanındadır. Değişiklik olduysa true döner. */
	public boolean feature(UUID adminId, Instant now) {
		if (featured) {
			return false;
		}
		this.featured = true;
		this.featuredAt = now;
		this.featuredBy = adminId;
		this.updatedAt = now;
		return true;
	}

	/** Öne çıkarmayı kaldırır; zaten öne çıkarılmamışsa etkisizdir. Değişiklik olduysa true döner. */
	public boolean unfeature(Instant now) {
		if (!featured) {
			return false;
		}
		this.featured = false;
		this.featuredAt = null;
		this.featuredBy = null;
		this.updatedAt = now;
		return true;
	}

	/**
	 * Yayımlanmış içeriği moderatör kararıyla yayından kaldırır: durum {@code REMOVED}, gerekçe/karar veren/zaman kaydedilir,
	 * öne çıkarma sona erer. Durum denetimi servis katmanındadır.
	 */
	public void remove(UUID moderatorId, String reason, Instant now) {
		this.status = ContentStatus.REMOVED;
		this.removedAt = now;
		this.removedBy = moderatorId;
		this.removedReason = reason;
		this.featured = false;
		this.featuredAt = null;
		this.featuredBy = null;
		this.updatedAt = now;
	}

	/** Kaldırılmış içeriği yayına geri alır; yayın zamanı değişmez, öne çıkarma geri gelmez. */
	public void restore(Instant now) {
		this.status = ContentStatus.PUBLISHED;
		this.removedAt = null;
		this.removedBy = null;
		this.removedReason = null;
		this.updatedAt = now;
	}

	/** İlişkili oyunu değiştirir (game-service doğrulaması serviste yapılır); aynı oyunsa etkisizdir ve false döner. */
	public boolean linkGame(UUID newGameId, Instant now) {
		if (newGameId.equals(gameId)) {
			return false;
		}
		this.gameId = newGameId;
		this.updatedAt = now;
		return true;
	}

	/** Oyun ilişkisini kaldırır; ilişki yoksa etkisizdir ve false döner. */
	public boolean unlinkGame(Instant now) {
		if (gameId == null) {
			return false;
		}
		this.gameId = null;
		this.updatedAt = now;
		return true;
	}

	/** Bağlı etkinliği değiştirir (event-service doğrulaması serviste yapılır); aynı etkinlikse etkisizdir ve false döner. */
	public boolean linkEvent(UUID newEventId, Instant now) {
		if (newEventId.equals(eventId)) {
			return false;
		}
		this.eventId = newEventId;
		this.updatedAt = now;
		return true;
	}

	/** Etkinlik bağlantısını kaldırır; bağlantı yoksa etkisizdir ve false döner. */
	public boolean unlinkEvent(Instant now) {
		if (eventId == null) {
			return false;
		}
		this.eventId = null;
		this.updatedAt = now;
		return true;
	}

	/** Bitiş anı doluysa içerik kampanya içeriğidir (başlangıç isteğe bağlıdır). */
	public boolean isCampaign() {
		return campaignEndsAt != null;
	}

	/** Kampanya geçerliliğini yazar; zaman kuralları servis katmanında denetlenir. Değişiklik olduysa true döner. */
	public boolean scheduleCampaign(Instant startsAt, Instant endsAt, Instant now) {
		if (endsAt.equals(campaignEndsAt) && Objects.equals(startsAt, campaignStartsAt)) {
			return false;
		}
		this.campaignStartsAt = startsAt;
		this.campaignEndsAt = endsAt;
		this.updatedAt = now;
		return true;
	}

	/** Kampanya geçerliliğini temizler; kampanya değilse etkisizdir ve false döner. */
	public boolean clearCampaign(Instant now) {
		if (!isCampaign()) {
			return false;
		}
		this.campaignStartsAt = null;
		this.campaignEndsAt = null;
		this.updatedAt = now;
		return true;
	}

	/**
	 * Silme işareti: satır fiziksel silinmez (docs/database.md §2.3), ancak hiçbir okuma yolunda görünmez; saatlik oluşturma
	 * kotası bu satırları saymaya devam eder. Silinen metin saklanmaz (saklama süresi 0 gün): çevirileri ve görselleri servis
	 * aynı transaction'da kalıcı olarak siler, metinden türeyen parmak izi de burada nötr değerle değiştirilir. Öne çıkarma da
	 * kaldırılır.
	 */
	public void markDeleted(Instant now) {
		this.deletedAt = now;
		this.updatedAt = now;
		this.contentHash = ERASED_HASH;
		// Kategori bağlantıları da silindiği için kampanya bilgisi kalmaz; etkinlik bağı da düşer.
		this.eventId = null;
		this.campaignStartsAt = null;
		this.campaignEndsAt = null;
		this.featured = false;
		this.featuredAt = null;
		this.featuredBy = null;
	}
}
