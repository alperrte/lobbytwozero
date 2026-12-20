package com.ltz.content.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

import jakarta.persistence.LockModeType;

/**
 * İçerik (haber, duyuru...) kök kaydının erişimi: silinmemiş içeriği okuma, yazma işlemleri için satır kilidi, yazar bazlı
 * kota/mükerrer sorguları ve hesap silme toplu güncellemeleri. Toplu güncelleme/silme sorguları kalıcılık bağlamını
 * temizler ({@code flushAutomatically/clearAutomatically}); bu yüzden aynı transaction'da önceden yüklenmiş nesneler
 * sorgudan sonra yeniden okunmalıdır.
 */
public interface ContentRepository extends JpaRepository<Content, UUID> {

	/** Silinmiş (soft delete) içerik hiçbir okuma yolunda bulunmaz. */
	Optional<Content> findByIdAndDeletedAtIsNull(UUID id);

	/**
	 * İçeriği yazma amacıyla satır kilidiyle ({@code SELECT ... FOR UPDATE}) okur; silinmiş içerik bulunmaz. Aynı içeriğe
	 * eşzamanlı görsel, üst veri, moderasyon ve oy/yorum işlemlerini sıraya sokar; transaction bitince kilit kalkar.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Content c where c.id = :id and c.deletedAt is null")
	Optional<Content> findActiveByIdForUpdate(@Param("id") UUID id);

	/** Yazarın aynı türde, aynı özet (hash) değerli silinmemiş içeriği var mı: yeni içerikte mükerrer kayıt denetimi. */
	boolean existsByAuthorIdAndTypeAndContentHashAndDeletedAtIsNull(UUID authorId, ContentType type, String contentHash);

	/** Yukarıdakinin güncelleme sürümü: içeriğin kendisi ({@code id}) hariç, aynı özetli başka içerik var mı. */
	boolean existsByAuthorIdAndTypeAndContentHashAndDeletedAtIsNullAndIdNot(UUID authorId, ContentType type,
			String contentHash, UUID id);

	/** Silinmiş içerikler de sayılır: sil-yeniden-oluştur döngüsüyle saatlik sınır aşılamaz. */
	long countByAuthorIdAndCreatedAtAfter(UUID authorId, Instant since);

	/** Yazarın verilen durumdaki silinmemiş içerik sayısı (taslak kotası için). */
	long countByAuthorIdAndStatusAndDeletedAtIsNull(UUID authorId, ContentStatus status);

	/** Yazarın verilen türdeki en son KAYDEDİLMİŞ (güncellenmiş) taslağı; Haber Paylaş ekranı bunu geri yükler. */
	Optional<Content> findFirstByAuthorIdAndTypeAndStatusAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(UUID authorId,
			ContentType type, ContentStatus status);

	/**
	 * Aynı yazarın eşzamanlı oluşturma isteklerini transaction sonuna kadar sıraya sokar: kota sayımı ile kayıt arasına
	 * başka istek giremez (SECURITY.md §12). Farklı yazarlar birbirini beklemez (özet çakışması yalnız sıraya sokar).
	 */
	@Query(value = "select count(*) from (select pg_advisory_xact_lock(hashtextextended(cast(:authorId as text), 0))) as held",
			nativeQuery = true)
	long lockAuthorForCreation(@Param("authorId") UUID authorId);

	/**
	 * Hesap silme, saklama politikası açıkken: yazarın yayımlanmış ya da moderatörce kaldırılmış, silinmemiş resmî
	 * duyurularının yazarı anonimleştirilir; böylece ardından gelen kalıcı silme bu satırlara dokunmaz.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Content c set c.authorId = :replacement, c.version = c.version + 1 "
			+ "where c.authorId = :accountId and c.type = com.ltz.content.domain.enums.ContentType.ANNOUNCEMENT "
			+ "and c.status in (com.ltz.content.domain.enums.ContentStatus.PUBLISHED, "
			+ "com.ltz.content.domain.enums.ContentStatus.REMOVED) and c.deletedAt is null")
	int anonymizeOfficialAnnouncements(@Param("accountId") UUID accountId, @Param("replacement") UUID replacement);

	/**
	 * Hesap silme: yazarın tüm satırlarını (taslak, yayımlanmış, kaldırılmış ve silme işaretli) kalıcı olarak siler;
	 * çeviriler, görseller, kategori bağlantıları, kaynaklar ve moderasyon kayıtları veritabanındaki cascade ile gider.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from Content c where c.authorId = :accountId")
	int eraseByAuthorId(@Param("accountId") UUID accountId);

	/**
	 * Hesap silme: başkasının içeriğindeki "öne çıkaran" referansını anonimleştirir; içerik öne çıkmış kalır. Toplu
	 * güncelleme {@code @Version}'ı kendisi artırır, böylece eski sürümü okumuş bir yazma bu referansı geri getiremez.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Content c set c.featuredBy = :replacement, c.version = c.version + 1 where c.featuredBy = :accountId")
	int replaceFeaturedBy(@Param("accountId") UUID accountId, @Param("replacement") UUID replacement);

	/** Hesap silme: başkasının kaldırılmış içeriğindeki "kaldıran" referansını anonimleştirir (içerik kaldırılmış kalır). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Content c set c.removedBy = :replacement, c.version = c.version + 1 where c.removedBy = :accountId")
	int replaceRemovedBy(@Param("accountId") UUID accountId, @Param("replacement") UUID replacement);
}
