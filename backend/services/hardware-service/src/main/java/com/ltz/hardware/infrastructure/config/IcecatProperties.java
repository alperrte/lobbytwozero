package com.ltz.hardware.infrastructure.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * {@code ltz.hardware.icecat.*} ayarları (Icecat içe aktarma hattı ve yerel medya). Yeni bir ENV
 * sözleşmesi getirmez; güvenli yapılandırmayı işletmenin onaylayıp sağlaması gerekir. Jeton
 * değerleri {@code toString}'de gizlenir. Icecat iptal edildiğinden (2026-11-07) yalnız geçmiş
 * için korunur.
 */
@Component
@ConfigurationProperties(prefix = "ltz.hardware.icecat")
public class IcecatProperties {
    /** Varsayılan ve izin verilen toplu iş boyutu (giriş sayısı). */
    private static final int DEFAULT_BATCH_SIZE = 30;
    private static final int MIN_BATCH_SIZE = 1;
    private static final int MAX_BATCH_SIZE = 100;
    private boolean enabled;
    private boolean accountVerified;
    private boolean mediaRightsVerified;
    private String apiToken = "";
    private String contentToken = "";
    private boolean localMediaEnabled;
    private Path mediaDirectory = Path.of("var", "hardware-media");
    private int batchSize = DEFAULT_BATCH_SIZE;

    /** İçe aktarma ancak etkin, hesap doğrulanmış ve her iki jeton dolu ise çalışabilir. */
    public boolean ready() { return enabled && accountVerified && !apiToken.isBlank() && !contentToken.isBlank(); }

    public void setEnabled(boolean value) { enabled = value; }
    public void setAccountVerified(boolean value) { accountVerified = value; }
    public boolean isMediaRightsVerified() { return mediaRightsVerified; }
    public void setMediaRightsVerified(boolean value) { mediaRightsVerified = value; }
    public String getApiToken() { return apiToken; }
    public void setApiToken(String value) { apiToken = value == null ? "" : value; }
    public String getContentToken() { return contentToken; }
    public void setContentToken(String value) { contentToken = value == null ? "" : value; }
    public boolean isLocalMediaEnabled() { return localMediaEnabled; }
    public void setLocalMediaEnabled(boolean value) { localMediaEnabled = value; }
    public Path getMediaDirectory() { return mediaDirectory; }
    public void setMediaDirectory(Path value) { mediaDirectory = value; }
    public int getBatchSize() { return batchSize; }
    /** Toplu iş boyutu 1-100 arasında olmalıdır. */
    public void setBatchSize(int value) {
        if (value < MIN_BATCH_SIZE || value > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Icecat parti boyutu geçersiz");
        }
        batchSize = value;
    }

    @Override public String toString() { return "IcecatProperties[credentials=REDACTED, enabled=" + enabled + "]"; }
}
