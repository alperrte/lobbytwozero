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

/**
 * Kullanıcının paylaştığı donanım fırsatı ({@code hardware_deal_posts} tablosu). Alanlar
 * {@link Details} üzerinden doğrulanır; silme yumuşaktır (içerik alanları null'lanır, durum
 * DELETED olur). Oy/yorum sayaçları entity üzerinden yazılmaz. İyimser kilitleme
 * {@code version} ile yapılır.
 */
@Entity
@Table(name = "hardware_deal_posts")
@Getter
public class HardwareDealPost {
    /** Başlık en az uzunluğu; anlamsız tek/iki harfli başlıkları dışarıda bırakır. */
    public static final int TITLE_MIN_LENGTH = 3;
    /** Başlık üst sınırı; {@code title} kolonu ve DTO title alanıyla aynıdır. */
    public static final int TITLE_MAX_LENGTH = 160;
    /** Açıklama en az uzunluğu; boş sayılabilecek kısa açıklamaları dışarıda bırakır. */
    public static final int BODY_MIN_LENGTH = 10;
    /** Açıklama üst sınırı; {@code body} kolonu ve DTO body alanıyla aynıdır. */
    public static final int BODY_MAX_LENGTH = 5000;
    /** Kaynak (mağaza) adı üst sınırı; {@code source_name} kolonu ve DTO sourceName alanıyla aynıdır. */
    public static final int SOURCE_NAME_MAX_LENGTH = 80;
    /** Kaynak bağlantısı üst sınırı; {@link DealUrl} doğrulaması ile {@code source_url} kolonu ve DTO sourceUrl aynıdır. */
    public static final int SOURCE_URL_MAX_LENGTH = DealUrl.MAX_LENGTH;
    /** Fiyatın en çok tam basamak sayısı; {@code numeric(12,2)} kolonu ve DTO {@code @Digits(integer)} ile aynıdır. */
    public static final int PRICE_INTEGER_DIGITS = 10;
    /** Fiyatın ondalık basamak sayısı; {@code numeric(12,2)} kolonu ve DTO {@code @Digits(fraction)} ile aynıdır. */
    public static final int PRICE_SCALE = 2;
    /** Kolonun toplam basamak sayısı (tam + ondalık). */
    private static final int PRICE_PRECISION = PRICE_INTEGER_DIGITS + PRICE_SCALE;
    /** Kaynak adı en az uzunluğu (boş ad null'a çevrildiğinden pratikte dolu ad demektir). */
    private static final int SOURCE_NAME_MIN_LENGTH = 1;
    /** Bitiş tarihi en fazla bu kadar ileri olabilir. */
    private static final Duration MAX_END = Duration.ofDays(366);
    /** Bitiş tarihi, saat farkı payı olarak en çok bu kadar geçmişte olabilir. */
    private static final Duration END_PAST_TOLERANCE = Duration.ofSeconds(60);

    @Id private UUID id;
    @Column(name = "author_id", nullable = false, updatable = false) private UUID authorId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24) private DealCategory category;
    @Column(length = TITLE_MAX_LENGTH) private String title;
    @Column(length = BODY_MAX_LENGTH) private String body;
    @Column(name = "source_name", length = SOURCE_NAME_MAX_LENGTH) private String sourceName;
    @Column(name = "source_url", length = SOURCE_URL_MAX_LENGTH) private String sourceUrl;
    @Column(name = "old_price", precision = PRICE_PRECISION, scale = PRICE_SCALE) private BigDecimal oldPrice;
    @Column(name = "new_price", precision = PRICE_PRECISION, scale = PRICE_SCALE) private BigDecimal newPrice;
    @Enumerated(EnumType.STRING)
    @Column(length = 3) private DealCurrency currency; // ISO 4217 kodu (DealCurrency adları)
    @Column(name = "ends_at") private Instant endsAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private DealContentStatus status;
    /**
     * Sayaçlar yalnız atomik toplu güncellemeyle değişir (insertable/updatable=false); yazar
     * düzenlemesi ezmez.
     */
    @Column(name = "upvote_count", insertable = false, updatable = false) private int upvoteCount;
    @Column(name = "downvote_count", insertable = false, updatable = false) private int downvoteCount;
    @Column(name = "comment_count", insertable = false, updatable = false) private int commentCount;
    @Column(name = "popularity_score", insertable = false, updatable = false) private Integer popularityScore;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "deleted_at") private Instant deletedAt;

    protected HardwareDealPost() { }

    /** Yazarın düzenleyebildiği alanlar; oluşturma ve güncelleme aynı doğrulamadan geçer. */
    public record Details(DealCategory category, String title, String body, String sourceName, String sourceUrl,
            BigDecimal oldPrice, BigDecimal newPrice, DealCurrency currency, Instant endsAt) { }

    /** Yeni fırsatı VISIBLE olarak oluşturur; alanlar atanmadan önce doğrulanır. */
    public HardwareDealPost(UUID authorId, Details details) {
        id = UUID.randomUUID();
        this.authorId = Objects.requireNonNull(authorId);
        status = DealContentStatus.VISIBLE;
        createdAt = Instant.now();
        apply(details);
    }

    /**
     * İstemcinin gördüğü sürüm güncel değilse (iyimser kilitleme) HardwareConflictException
     * fırlatır.
     */
    public void requireVersion(long expected) {
        if (version == null || version != expected) throw new HardwareConflictException();
    }

    /**
     * Fırsatı günceller; yalnız VISIBLE gönderi düzenlenebilir (HIDDEN moderasyonla kilitlidir,
     * DELETED silinmiştir) ve aksi hâlde HardwareConflictException fırlatılır.
     */
    public void update(Details details) {
        if (status != DealContentStatus.VISIBLE) throw new HardwareConflictException();
        apply(details);
    }

    /**
     * Gönderiyi yumuşak siler: içerik alanları null'lanır, {@code deletedAt} ile {@code updatedAt}
     * aynı anı taşır. Zaten silinmişse HardwareConflictException fırlatır.
     */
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

    /**
     * Moderasyon kararıyla gönderiyi gizler; yalnız VISIBLE gönderi gizlenebilir. İçerik korunur, böylece
     * karar geri alınabilir.
     */
    public void hide() {
        if (status != DealContentStatus.VISIBLE) throw new HardwareConflictException();
        status = DealContentStatus.HIDDEN;
        touch();
    }

    /** Moderasyonla gizlenen gönderiyi yeniden görünür yapar; yazarın sildiği gönderi geri açılmaz. */
    public void restore() {
        if (status != DealContentStatus.HIDDEN) throw new HardwareConflictException();
        status = DealContentStatus.VISIBLE;
        touch();
    }

    /** Bitiş zamanı geçtiyse true; bitiş tarihi olmayan fırsat süresiz sayılır. */
    public boolean expired(Instant now) { return endsAt != null && !endsAt.isAfter(now); }

    /**
     * Tüm alanları doğrulayarak atar. Fiyat varsa para birimi zorunludur; fiyat yoksa verilen para
     * birimi yok sayılıp null saklanır. Bitiş tarihi geçmişe en çok 60 sn (saat farkı payı),
     * ileriye en çok 366 gün olabilir. Atamalar doğrulamayla iç içe yapıldığından (kampanyanın
     * aksine) doğrulama hatası entity'yi yarım güncellenmiş bırakabilir; bu yüzden hata işlemi
     * (transaction) geri aldırmalıdır.
     */
    private void apply(Details details) {
        this.category = Objects.requireNonNull(details.category());
        this.title = clean(details.title(), TITLE_MIN_LENGTH, TITLE_MAX_LENGTH, true);
        this.body = clean(details.body(), BODY_MIN_LENGTH, BODY_MAX_LENGTH, false);
        this.sourceName = details.sourceName() == null || details.sourceName().isBlank() ? null
                : clean(details.sourceName(), SOURCE_NAME_MIN_LENGTH, SOURCE_NAME_MAX_LENGTH, true);
        this.sourceUrl = DealUrl.clean(details.sourceUrl());
        this.oldPrice = price(details.oldPrice());
        this.newPrice = price(details.newPrice());
        if ((this.oldPrice != null || this.newPrice != null) && details.currency() == null) {
            throw new IllegalArgumentException("Fiyat için para birimi gerekli");
        }
        this.currency = this.oldPrice == null && this.newPrice == null ? null : details.currency();
        var now = Instant.now();
        Instant ends = details.endsAt();
        if (ends != null && (ends.isBefore(now.minus(END_PAST_TOLERANCE)) || ends.isAfter(now.plus(MAX_END)))) {
            throw new IllegalArgumentException("Geçersiz bitiş tarihi");
        }
        this.endsAt = ends;
        touch();
    }

    /**
     * {@link HardwareReviewText#clean} ile temizler; sonuç {@code min} karakterden kısaysa ya da tek
     * satır isteniyorsa ve satır sonu içeriyorsa reddeder.
     */
    private static String clean(String value, int min, int max, boolean singleLine) {
        var result = HardwareReviewText.clean(value, max);
        if (result.length() < min || (singleLine && result.indexOf('\n') >= 0)) {
            throw new IllegalArgumentException("Geçersiz metin");
        }
        return result;
    }

    /**
     * Fiyat isteğe bağlıdır (null geçerli); negatif olamaz (kampanyanın aksine sıfır serbesttir),
     * en çok {@value #PRICE_SCALE} ondalık ve {@value #PRICE_INTEGER_DIGITS} tam basamak taşır;
     * ondalığı tamamlanarak ({@code 5} -> {@code 5.00}) {@code numeric(12,2)} biçimine getirilir.
     */
    private static BigDecimal price(BigDecimal value) {
        if (value == null) return null;
        if (value.signum() < 0 || value.scale() > PRICE_SCALE || value.precision() - value.scale() > PRICE_INTEGER_DIGITS) {
            throw new IllegalArgumentException("Geçersiz fiyat");
        }
        return value.setScale(PRICE_SCALE, RoundingMode.UNNECESSARY);
    }

    /** updatedAt her zaman öncekinden büyük kalır; saat ilerlemediyse 1 mikrosaniye eklenir. */
    private void touch() {
        updatedAt = UpdateInstant.next(updatedAt);
    }
}
