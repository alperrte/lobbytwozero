package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.CatalogStatus;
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
import java.net.URI;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;

/**
 * Bir katalog ürününe bağlı fiyat kampanyası (satış fiyatı, kaynak, geçerlilik aralığı);
 * {@code hardware_campaigns} tablosunda saklanır. Fiyat, para birimi, URL ve zaman kuralları
 * {@link #update} içinde doğrulanır; yalnız ACTIVE kampanya güncellenir/arşivlenir. Zaman
 * damgaları çağıranın verdiği {@code now} değerinden gelir (servis saati), bu yüzden
 * {@code updatedAt} {@link UpdateInstant} ile artırılmaz.
 */
@Entity
@Table(name = "hardware_campaigns")
@Getter
public class HardwareCampaign {
    /** Kampanya başlığı üst sınırı; {@code title} kolonu ve DTO title alanıyla aynıdır. */
    public static final int TITLE_MAX_LENGTH = 160;
    /** Kaynak (mağaza) adı üst sınırı; {@code source_name} kolonu ve DTO sourceName alanıyla aynıdır. */
    public static final int SOURCE_NAME_MAX_LENGTH = 100;
    /** Kaynak bağlantısı üst sınırı; {@code source_url} kolonu ve DTO sourceUrl alanıyla aynıdır. */
    public static final int SOURCE_URL_MAX_LENGTH = 2048;
    /** Fiyatın en çok tam basamak sayısı; {@code numeric(12,2)} kolonu ve DTO {@code @Digits(integer)} ile aynıdır. */
    public static final int PRICE_INTEGER_DIGITS = 10;
    /** Fiyatın en çok ondalık basamak sayısı; {@code numeric(12,2)} kolonu ve DTO {@code @Digits(fraction)} ile aynıdır. */
    public static final int PRICE_SCALE = 2;
    /** Kolonun toplam basamak sayısı (tam + ondalık). */
    private static final int PRICE_PRECISION = PRICE_INTEGER_DIGITS + PRICE_SCALE;
    /** En büyük kabul edilen fiyat: {@code numeric(12,2)} kolonunun taşmadan saklayabildiği değer. */
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    /** İndirim yüzdesinin ondalık basamak sayısı. */
    private static final int DISCOUNT_PERCENT_SCALE = 2;
    private static final String INVALID_SOURCE = "Geçersiz kaynak";

    @Id private UUID id;
    @Column(name = "product_id", nullable = false, updatable = false) private UUID productId;
    @Column(nullable = false, length = TITLE_MAX_LENGTH) private String title;
    @Column(name = "source_name", nullable = false, length = SOURCE_NAME_MAX_LENGTH) private String sourceName;
    @Column(name = "source_url", nullable = false, length = SOURCE_URL_MAX_LENGTH) private String sourceUrl;
    @Column(name = "original_price", nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal originalPrice;
    @Column(name = "sale_price", nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal salePrice;
    /** Kolon char(3) olduğundan CHAR olarak eşlenir (ddl-auto=validate). */
    @JdbcTypeCode(java.sql.Types.CHAR)
    @Column(nullable = false, length = 3, columnDefinition = "char(3)") private String currency;
    @Column(name = "starts_at", nullable = false) private Instant startsAt;
    @Column(name = "ends_at", nullable = false) private Instant endsAt;
    @Column(name = "observed_at", nullable = false) private Instant observedAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32) private CatalogStatus status;
    @Version private Long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected HardwareCampaign() { }

    /** Kampanyanın düzenlenebilir alanları; oluşturma ve güncelleme aynı doğrulamadan geçer. */
    public record Terms(String title, String sourceName, String sourceUrl, BigDecimal originalPrice,
                        BigDecimal salePrice, String currency, Instant startsAt, Instant endsAt, Instant observedAt) { }

    public HardwareCampaign(UUID productId, Terms terms, Instant now) {
        id = UUID.randomUUID();
        this.productId = Objects.requireNonNull(productId);
        status = CatalogStatus.ACTIVE;
        createdAt = now;
        update(terms, now);
    }

    /**
     * Kampanya alanlarını doğrulayıp atar. Bütün doğrulamalar atamalardan önce yapıldığı için
     * hata durumunda entity yarım güncellenmiş kalmaz. Eski fiyat satıştan büyük olmalı (indirim
     * yoksa kampanya anlamsızdır) ve {@code updatedAt} çağıranın verdiği {@code now} olur.
     */
    public void update(Terms terms, Instant now) {
        requireActive();
        var cleanTitle = CatalogText.clean(terms.title(), TITLE_MAX_LENGTH);
        var cleanSourceName = CatalogText.clean(terms.sourceName(), SOURCE_NAME_MAX_LENGTH);
        var cleanSourceUrl = validUrl(terms.sourceUrl());
        var original = price(terms.originalPrice());
        var sale = price(terms.salePrice());
        if (original.compareTo(sale) <= 0) throw new IllegalArgumentException("Geçersiz indirim");
        // Sözde para birimleri (ör. XXX, XAU) getDefaultFractionDigits() = -1 verdiği için elenir.
        if (terms.currency() == null || Currency.getInstance(terms.currency()).getDefaultFractionDigits() < 0) {
            throw new IllegalArgumentException("Geçersiz para birimi");
        }
        validTimes(terms.startsAt(), terms.endsAt(), terms.observedAt(), now);
        this.title = cleanTitle;
        this.sourceName = cleanSourceName;
        this.sourceUrl = cleanSourceUrl;
        this.originalPrice = original;
        this.salePrice = sale;
        this.currency = terms.currency();
        this.startsAt = terms.startsAt();
        this.endsAt = terms.endsAt();
        this.observedAt = terms.observedAt();
        updatedAt = now;
    }

    /**
     * İstemcinin gördüğü sürüm güncel değilse (iyimser kilitleme) HardwareConflictException
     * fırlatır.
     */
    public void requireVersion(long expected) {
        if (version == null || version != expected) throw new HardwareConflictException();
    }

    /** ACTIVE kampanyayı ARCHIVED yapar; {@code updatedAt} çağıranın verdiği {@code now} olur. */
    public void archive(Instant now) {
        requireActive();
        status = CatalogStatus.ARCHIVED;
        updatedAt = now;
    }

    private void requireActive() {
        if (status != CatalogStatus.ACTIVE) throw new HardwareConflictException();
    }

    /**
     * İndirim yüzdesi: (eski - satış) * 100 / eski, 2 ondalık basamak ve HALF_UP yuvarlama.
     * update eski fiyatın satıştan büyük olmasını zorladığı için bölen sıfır olmaz.
     */
    public BigDecimal discountPercent() {
        return originalPrice.subtract(salePrice).multiply(BigDecimal.valueOf(100))
                .divide(originalPrice, DISCOUNT_PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Fiyat pozitif olmalı, en çok {@value #PRICE_SCALE} ondalık ve {@code numeric(12,2)} kolonunun
     * üst sınırını aşmamalı. Kampanya fiyatı sıfır olamaz; sıfır fiyatlı ilan yalnız fırsat
     * gönderilerinde (HardwareDealPost) serbesttir.
     */
    private static BigDecimal price(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.scale() > PRICE_SCALE
                || value.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Geçersiz fiyat");
        }
        return value;
    }

    /**
     * Kaynak bağlantısı https olmalı, host içermeli, userinfo ve fragment taşımamalı;
     * ASCII biçimine çevrilmiş hâli de {@value #SOURCE_URL_MAX_LENGTH} karakteri aşmamalı. {@link DealUrl#clean}'dan
     * farklı olarak host ve port kısıtı yoktur (yalnız şema, userinfo ve fragment denetlenir); kayıt
     * ASCII biçimiyle saklanır.
     */
    private static String validUrl(String value) {
        if (value == null || value.length() > SOURCE_URL_MAX_LENGTH) throw new IllegalArgumentException(INVALID_SOURCE);
        URI uri = URI.create(value);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(INVALID_SOURCE);
        }
        String ascii = uri.toASCIIString();
        if (ascii.length() > SOURCE_URL_MAX_LENGTH) throw new IllegalArgumentException(INVALID_SOURCE);
        return ascii;
    }

    /** Bitiş başlangıçtan sonra olmalı; gözlem zamanı gelecekte olamaz. */
    private static void validTimes(Instant starts, Instant ends, Instant observed, Instant now) {
        if (starts == null || ends == null || observed == null || !ends.isAfter(starts) || observed.isAfter(now)) {
            throw new IllegalArgumentException("Geçersiz kampanya zamanı");
        }
    }
}
