package com.ltz.hardware.infrastructure.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
  * {@code ltz.hardware.icecat.*} ayarları (Icecat içe aktarma hattı ve yerel medya). Yeni bir ENV
  * sözleşmesi
  * getirmez; güvenli yapılandırmayı işletmenin onaylayıp sağlaması gerekir. Jeton değerleri {@code
  * toString}'de gizlenir.
 */
@Component
@ConfigurationProperties(prefix = "ltz.hardware.icecat")
public class IcecatProperties {
    private boolean enabled;
    private boolean accountVerified;
    private boolean mediaRightsVerified;
    private String apiToken = "";
    private String contentToken = "";
    private boolean localMediaEnabled;
    private Path mediaDirectory = Path.of("var", "hardware-media");
    private int batchSize = 30;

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
        if (value < 1 || value > 100) throw new IllegalArgumentException("Icecat parti boyutu geçersiz");
        batchSize = value;
    }
    @Override public String toString() { return "IcecatProperties[credentials=REDACTED, enabled=" + enabled + "]"; }
}
