package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.IcecatCatalogPort;
import com.ltz.hardware.domain.entity.HardwareCatalogContent;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.infrastructure.config.IcecatProperties;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import javax.xml.stream.XMLStreamException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link IcecatCatalogPort}'un Icecat Open Catalog gerçeklemesi: kategori listesi, günlük/tam
 * dizin, ürün ve görsel indirir. Tüm çağrılar {@code IcecatProperties.ready()} ister, boyut
 * sınırlıdır ve {@code IcecatHttpClient} üzerinden gider. Görsel yalnız medya hakları
 * doğrulanmışsa indirilir. Icecat entegrasyonu iptal edildiğinden (2026-11-07) main kodda bu
 * bağlantı noktasını çağıran bir içe aktarıcı yoktur; sınıf geçmiş için korunur.
 */
@Component
public class OpenIcecatClient implements IcecatCatalogPort {
    private static final String EXPORT_BASE = "https://data.icecat.biz/export/freexml/";
    private static final String PRODUCT_API = "https://live.icecat.biz/api?lang=EN&icecat_id=";
    private static final String PRODUCT_ID_PATTERN = "\\d{1,20}";
    /** Kategori listesi: sıkıştırılmış indirme ve açılmış boyut sınırları (zip-bomb koruması). */
    private static final long MAX_TAXONOMY_DOWNLOAD_BYTES = 16_000_000L;
    private static final long MAX_TAXONOMY_UNPACKED_BYTES = 64_000_000L;
    /** Dizin dosyası: sıkıştırılmış indirme ve açılmış boyut sınırları (zip-bomb koruması). */
    private static final long MAX_INDEX_DOWNLOAD_BYTES = 512_000_000L;
    private static final long MAX_INDEX_UNPACKED_BYTES = 2_000_000_000L;
    /** Ürün JSON yanıtı ve görsel dosyası için bayt sınırları. */
    private static final long MAX_PRODUCT_BYTES = 4_000_000L;
    private static final int MAX_IMAGE_BYTES = 5_000_000;
    private final IcecatHttpClient http;
    private final IcecatProperties properties;
    private final IcecatProductParser parser;
    private final ObjectMapper mapper;

    public OpenIcecatClient(IcecatHttpClient http, IcecatProperties properties, IcecatProductParser parser,
            ObjectMapper mapper) {
        this.http = http; this.properties = properties; this.parser = parser; this.mapper = mapper;
    }

    /** Entegrasyon kapalıysa veya hak doğrulanmamışsa hiçbir istek atılmaz. */
    private void ready() {
        if (!properties.ready()) throw new IllegalStateException("ICECAT_DISABLED_OR_UNVERIFIED");
    }

    /** Icecat kategori listesini indirir ve hedef kategori kimliklerini çıkarır. */
    @Override
    public Map<String, ComponentCategory> taxonomy() {
        ready();
        return http.get(URI.create(EXPORT_BASE + "refs/CategoriesList.xml.gz"),
                MAX_TAXONOMY_DOWNLOAD_BYTES, true, input -> {
                    try (var gzip = new GZIPInputStream(input);
                            var bounded = IcecatHttpClient.bounded(gzip, MAX_TAXONOMY_UNPACKED_BYTES)) {
                        return IcecatXmlReader.taxonomy(bounded);
                    } catch (IOException | XMLStreamException exception) {
                        throw new IllegalStateException("ICECAT_TAXONOMY_INVALID", exception);
                    }
                });
    }

    /** Tam (bootstrap) veya günlük dizinden bir sayfa giriş okur; kaldığı yer {@code offset} ile verilir. */
    @Override
    public Batch index(boolean bootstrap, String generated, long offset, Map<String, ComponentCategory> taxonomy) {
        ready();
        var uri = URI.create(EXPORT_BASE + "EN/" + (bootstrap ? "files.index" : "daily.index") + ".xml.gz");
        return http.get(uri, MAX_INDEX_DOWNLOAD_BYTES, true, input -> {
            try (var gzip = new GZIPInputStream(input);
                    var bounded = IcecatHttpClient.bounded(gzip, MAX_INDEX_UNPACKED_BYTES)) {
                return IcecatXmlReader.index(bounded, generated, offset, properties.getBatchSize(), taxonomy);
            } catch (IOException | XMLStreamException exception) {
                throw new IllegalStateException("ICECAT_INDEX_INVALID", exception);
            }
        });
    }

    /** Kimliği doğrulanmış tek ürünün İngilizce içeriğini live API'den okur ve ayrıştırır. */
    @Override
    public HardwareCatalogContent product(Entry entry, Map<String, ComponentCategory> taxonomy) {
        ready();
        if (!entry.id().matches(PRODUCT_ID_PATTERN)) throw new IllegalArgumentException("ICECAT_ID_INVALID");
        return http.get(URI.create(PRODUCT_API + entry.id()
                + "&content=generalinfo,image,gallery,featuregroups"), MAX_PRODUCT_BYTES, true,
                input -> parser.parse(mapper.readTree(input), entry, taxonomy));
    }

    /** Görseli indirir; yalnız medya hakları doğrulanmışsa ve belirteçsiz (herkese açık adres) çağrılır. */
    @Override
    public byte[] image(HardwareCatalogContent.Asset asset) {
        ready();
        if (!properties.isMediaRightsVerified()) throw new IllegalStateException("ICECAT_MEDIA_RIGHTS_REQUIRED");
        return http.get(asset.download(), MAX_IMAGE_BYTES, false, input -> {
            try { return input.readNBytes(MAX_IMAGE_BYTES + 1); }
            catch (IOException exception) { throw new IllegalStateException("ICECAT_MEDIA_UNAVAILABLE", exception); }
        });
    }
}
