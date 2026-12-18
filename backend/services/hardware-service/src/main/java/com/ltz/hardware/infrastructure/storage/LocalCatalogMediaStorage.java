package com.ltz.hardware.infrastructure.storage;

import com.ltz.hardware.application.port.CatalogMediaStorage;
import com.ltz.hardware.infrastructure.config.IcecatProperties;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import org.springframework.stereotype.Component;

/**
 * Katalog görselleri için açık bir yerel geliştirme bağdaştırıcısı; üretim için bir depolama
 * servisi sağlanmamıştır. Görsel PNG olarak yeniden kodlanır (yeniden kodlama dosya içeriğini
 * temizler), en çok 5.000.000 bayt, 4096 piksel kenar ve 4 milyon piksel olabilir. Anahtar
 * içeriğin SHA-256 özeti + {@code .png}'dir (içerik adreslemeli). Yol kaçışı ve sembolik bağ
 * reddedilir, yazma geçici dosya + atomik taşıma ile yapılır.
 */
@Component
public class LocalCatalogMediaStorage implements CatalogMediaStorage {
    /** Girdi ve kodlanmış çıktı için bayt sınırı (5 MB); bellek tüketimini sınırlar. */
    private static final int MAX_MEDIA_BYTES = 5_000_000;
    /** Tek kenar için en büyük piksel (4096). */
    private static final int MAX_MEDIA_EDGE_PX = 4096;
    /** Toplam piksel sınırı (4 milyon); kenar sınırı tek başına çok büyük bir bitmap'e izin verirdi. */
    private static final long MAX_MEDIA_PIXELS = 4_000_000L;
    private static final String PNG_EXTENSION = ".png";
    /** Anahtar biçimi: SHA-256'nın 64 onaltılık karakteri + uzantı. */
    private static final String KEY_PATTERN = "[a-f0-9]{64}\\.png";

    private final IcecatProperties properties;

    public LocalCatalogMediaStorage(IcecatProperties properties) { this.properties = properties; }

    /** Yalnız yerel medya ve medya hakları açıkça etkinse kullanılabilir. */
    @Override
    public boolean available() { return properties.isLocalMediaEnabled() && properties.isMediaRightsVerified(); }

    /**
     * Görseli çözer, PNG olarak yeniden kodlayıp içerik özetiyle kaydeder. Boyutlar okuyucu
     * başlıktan alındığı için dev bitmap, piksel okunmadan reddedilir.
     */
    @Override
    public Stored store(byte[] input) {
        if (!available() || input.length > MAX_MEDIA_BYTES) throw new IllegalArgumentException("MEDIA_DISABLED_OR_TOO_LARGE");
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("MEDIA_UNSUPPORTED");
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                return storeImage(reader);
            } finally { reader.dispose(); }
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("MEDIA_STORE_FAILED", exception);
        }
    }

    private Stored storeImage(ImageReader reader) throws IOException, NoSuchAlgorithmException {
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        requireDimensions(width, height);
        var pixels = reader.read(0);
        var buffer = new ByteArrayOutputStream();
        if (!ImageIO.write(pixels, "png", buffer)) throw new IOException("PNG kodlayıcı kullanılamıyor");
        var output = buffer.toByteArray();
        if (output.length > MAX_MEDIA_BYTES) throw new IllegalArgumentException("MEDIA_ENCODED_LIMIT");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(output));
        String key = hash + PNG_EXTENSION;
        persist(key, output);
        return new Stored(key, hash, width, height);
    }

    private static void requireDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > MAX_MEDIA_EDGE_PX || height > MAX_MEDIA_EDGE_PX
                || (long) width * height > MAX_MEDIA_PIXELS) throw new IllegalArgumentException("MEDIA_DIMENSIONS");
    }

    /** Geçici dosyaya yazıp atomik taşır; yarım yazılmış bir görsel hiçbir zaman okunamaz. */
    private void persist(String key, byte[] output) throws IOException {
        Path root = directory();
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw new IllegalArgumentException("MEDIA_PATH");
        if (Files.isSymbolicLink(target)) throw new IllegalArgumentException("MEDIA_SYMLINK");
        var temporary = Files.createTempFile(root, "icecat-", ".tmp");
        try {
            Files.write(temporary, output);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
    }
    /**
     * Yalnız {@code <64 onaltılık>.png} biçimli anahtarı ve kök dizin içindeki normal dosyayı okur
     * (sembolik bağ izlenmez).
     */
    @Override
    public byte[] read(String key) {
        if (!available() || !key.matches(KEY_PATTERN)) throw new IllegalArgumentException("MEDIA_KEY");
        try {
            var root = directory();
            var target = root.resolve(key).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                    || Files.size(target) > MAX_MEDIA_BYTES) throw new IllegalArgumentException("MEDIA_UNAVAILABLE");
            return Files.readAllBytes(target);
        } catch (IOException exception) { throw new IllegalStateException("MEDIA_READ_FAILED", exception); }
    }

    /** Medya kökünü oluşturur ve gerçek yolunu verir; kökün kendisi sembolik bağ olamaz. */
    private Path directory() throws IOException {
        Path root = properties.getMediaDirectory().toAbsolutePath().normalize();
        Files.createDirectories(root);
        if (Files.isSymbolicLink(root)) throw new IllegalArgumentException("MEDIA_ROOT_SYMLINK");
        return root.toRealPath();
    }
}
