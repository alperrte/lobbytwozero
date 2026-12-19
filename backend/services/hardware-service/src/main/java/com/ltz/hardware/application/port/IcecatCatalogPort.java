package com.ltz.hardware.application.port;

import com.ltz.hardware.domain.entity.HardwareCatalogContent;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Open Icecat kaynağı portu: sınıflandırma (taxonomy), indeks, ürün içeriği ve görsel okuma.
 * Bootstrap indeksi {@code files.index}, günlük güncelleme {@code daily.index} dosyasından okunur.
 */
public interface IcecatCatalogPort {
    /** İndeks satırı; {@code removed} ürünün kaynaktan kalktığını, {@code row} indeksteki satır numarasını gösterir. */
    record Entry(String id, ComponentCategory category, Instant updatedAt, boolean removed, long row) { }
    /**
     * İndeksin okunan bir dilimi; devam için {@code generated} ve {@code rowOffset} sonraki çağrıya verilir,
     * {@code complete} tamamlandığını belirtir.
     */
    record Batch(String generated, long rowOffset, boolean complete, List<Entry> entries) { }
    Map<String, ComponentCategory> taxonomy();
    Batch index(boolean bootstrap, String generated, long rowOffset, Map<String, ComponentCategory> taxonomy);
    HardwareCatalogContent product(Entry entry, Map<String, ComponentCategory> taxonomy);
    byte[] image(HardwareCatalogContent.Asset asset);
}
