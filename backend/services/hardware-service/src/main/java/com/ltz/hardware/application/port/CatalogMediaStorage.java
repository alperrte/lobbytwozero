package com.ltz.hardware.application.port;

/**
 * Katalog görsellerinin yerel depolama portu. Görsel yeniden kodlanmış PNG olarak hash anahtarıyla saklanır;
 * {@code available()} haklar doğrulanmadan veya depolama kapalıyken false döner.
 */
public interface CatalogMediaStorage {
    /** Saklanan görselin anahtarı, içerik özeti ve yeniden kodlanmış PNG'nin boyutları. */
    record Stored(String key, String hash, int width, int height) { }
    boolean available();
    Stored store(byte[] input);
    byte[] read(String key);
}
