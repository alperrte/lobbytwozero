package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.CaseColor;
import com.ltz.hardware.domain.enums.DeviceType;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.HardwarePrivacyField;
import com.ltz.hardware.domain.enums.HardwareVisibility;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.Map;
import java.util.EnumMap;

/**
 * Kullanıcının donanım profili (bilgisayar). Görünürlük varsayılanı PRIVATE'tır; alan ve
 * kategori bazlı görünürlük ayrıca saklanır, tanımsız olan PRIVATE sayılır. İyimser kilitleme
 * {@code version} ile yapılır.
 */
@Entity
@Table(name = "hardware_profiles")
public class HardwareProfile {
    /** Bir profilde elle girilen ve masaüstü taramasından gelen bileşenlerin toplam üst sınırı. */
    public static final int MAX_COMPONENTS = 200;

    @Id
    private UUID id;
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;
    @Column(nullable = false, length = 100)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, length = 32)
    private DeviceType deviceType;
    @Enumerated(EnumType.STRING)
    @Column(name = "case_color", nullable = false, length = 16)
    private CaseColor caseColor = CaseColor.BLACK;
    @Column(nullable = false, length = 32, updatable = false)
    private String source;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private HardwareVisibility visibility = HardwareVisibility.PRIVATE;
    @ElementCollection
    @CollectionTable(name = "hardware_profile_field_visibility", joinColumns = @JoinColumn(name = "profile_id"))
    @MapKeyColumn(name = "field_name", length = 32)
    @MapKeyEnumerated(EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 16)
    private Map<HardwarePrivacyField, HardwareVisibility> fieldVisibilities = new EnumMap<>(HardwarePrivacyField.class);
    @ElementCollection
    @CollectionTable(name = "hardware_profile_category_visibility", joinColumns = @JoinColumn(name = "profile_id"))
    @MapKeyColumn(name = "category", length = 32)
    @MapKeyEnumerated(EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 16)
    private Map<ComponentCategory, HardwareVisibility> categoryVisibilities = new EnumMap<>(ComponentCategory.class);
    @Version
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HardwareProfile() { }

    public HardwareProfile(UUID userId, String name, DeviceType deviceType) {
        this(userId, name, deviceType, CaseColor.BLACK);
    }

    public HardwareProfile(UUID userId, String name, DeviceType deviceType, CaseColor caseColor) {
        this.id = UUID.randomUUID();
        this.userId = Objects.requireNonNull(userId);
        this.name = validName(name);
        this.deviceType = Objects.requireNonNull(deviceType);
        this.caseColor = Objects.requireNonNull(caseColor);
        this.source = "MANUAL";
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    private static String validName(String name) {
        if (name == null || name.isBlank() || name.length() > 100
                || name.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException("Geçersiz profil adı");
        }
        return name.strip();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public DeviceType getDeviceType() { return deviceType; }
    public CaseColor getCaseColor() { return caseColor; }
    public String getSource() { return source; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public HardwareVisibility getVisibility() { return visibility; }
    public Map<HardwarePrivacyField, HardwareVisibility> getFieldVisibilities() { return Map.copyOf(fieldVisibilities); }
    public Map<ComponentCategory, HardwareVisibility> getCategoryVisibilities() { return Map.copyOf(categoryVisibilities); }
    public HardwareVisibility visibilityOf(HardwarePrivacyField field) {
        return fieldVisibilities.getOrDefault(field, HardwareVisibility.PRIVATE);
    }
    public HardwareVisibility visibilityOf(ComponentCategory category) {
        return categoryVisibilities.getOrDefault(category, HardwareVisibility.PRIVATE);
    }

    /**
      * Profil, alan ve kategori görünürlüklerini tümüyle yeniden yazar (verilmeyen anahtar PRIVATE
      * olur).
     */
    public void configurePrivacy(HardwareVisibility visibility,
            Map<HardwarePrivacyField, HardwareVisibility> fields,
            Map<ComponentCategory, HardwareVisibility> categories) {
        this.visibility = Objects.requireNonNull(visibility);
        fieldVisibilities.clear();
        fieldVisibilities.putAll(Map.copyOf(fields));
        categoryVisibilities.clear();
        categoryVisibilities.putAll(Map.copyOf(categories));
        touch();
    }

    /**
      * İstemcinin gördüğü sürüm güncel değilse (iyimser kilitleme) HardwareConflictException
      * fırlatır.
     */
    public void requireVersion(long expected) {
        if (version != expected) throw new HardwareConflictException();
    }

    /** updatedAt her zaman öncekinden büyük kalır; saat ilerlemediyse 1 mikrosaniye eklenir. */
    public void touch() {
        updatedAt = UpdateInstant.next(updatedAt);
    }

    public void update(String name, DeviceType deviceType) {
        update(name, deviceType, caseColor);
    }

    public void update(String name, DeviceType deviceType, CaseColor caseColor) {
        this.name = validName(name);
        this.deviceType = Objects.requireNonNull(deviceType);
        this.caseColor = Objects.requireNonNull(caseColor);
        touch();
    }
}
