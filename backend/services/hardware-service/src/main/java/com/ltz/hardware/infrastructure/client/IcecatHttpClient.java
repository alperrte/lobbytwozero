package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.infrastructure.config.IcecatProperties;
import jakarta.annotation.PreDestroy;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Set;
import java.util.function.Function;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Icecat istemcisi: yalnız sabit resmi ana makineler, yönlendirme yok, boyut sınırlı akış,
 * token'lar yalnız sunucu tarafı başlıklarda. İstekler saniyede en fazla bire düşürülür; 429/5xx
 * için üç denemeye kadar üstel bekleme uygulanır. Icecat içe aktarma hattının parçasıdır; Icecat
 * entegrasyonu iptal edildiğinden (2026-11-07) şu an main koddan çağrılmaz, geçmiş için
 * korunur.
 */
@Component
public class IcecatHttpClient {
    private static final Set<String> HOSTS = Set.of("data.icecat.biz", "live.icecat.biz", "images.icecat.biz",
            "images2.icecat.biz", "objects.icecat.biz");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    /** Okuma süresi uzundur: veri dosyaları büyüktür ve Icecat yavaş yanıt verebilir. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);
    /** 429/5xx yanıtında en çok kaç kez denenir. */
    private static final int MAX_ATTEMPTS = 3;
    /** Yeniden deneme beklemesinin tabanı (ms); her denemede iki katına çıkar (500, 1000, 2000). */
    private static final long BACKOFF_BASE_MS = 500L;
    /** İki istek arasındaki en kısa aralık (ms); Icecat hız sınırına uyum. */
    private static final long MIN_REQUEST_INTERVAL_MS = 1000L;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final int HTTP_SERVER_ERROR = 500;
    private final RestClient client;
    private final HttpClient http;
    private final IcecatProperties properties;
    private long nextRequest;

    public IcecatHttpClient(IcecatProperties properties) {
        this.properties = properties;
        http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(READ_TIMEOUT);
        client = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * Resmi Icecat adresinden akışı en çok {@code maxBytes} okuyup {@code reader} ile işler.
     * {@code credentials} true ise api/content token başlıkları eklenir. 429 ve 5xx yanıtları
     * üstel beklemeyle yeniden denenir; diğer 200 dışı yanıtlar hata verir.
     */
    public <T> T get(URI uri, long maxBytes, boolean credentials, Function<InputStream, T> reader) {
        requireOfficial(uri);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            pace();
            var result = client.get().uri(uri).headers(headers -> {
                if (credentials) {
                    headers.set("api-token", properties.getApiToken());
                    headers.set("content-token", properties.getContentToken());
                }
            }).exchange((request, response) -> {
                int status = response.getStatusCode().value();
                if (status == HTTP_TOO_MANY_REQUESTS || status >= HTTP_SERVER_ERROR) return new Result<T>(status, null);
                if (status != 200) throw new IllegalStateException("ICECAT_ACCESS_" + status);
                try (InputStream input = bounded(response.getBody(), maxBytes)) {
                    return new Result<>(status, reader.apply(input));
                }
            });
            if (result.status() == 200) return result.value();
            pause(BACKOFF_BASE_MS << attempt);
        }
        throw new IllegalStateException("ICECAT_RETRY_EXHAUSTED");
    }

    /**
     * URL resmi Icecat ana makinesi mi ve DNS kayıtları genel adres mi diye doğrular (SSRF
     * engeli); aksi halde hata fırlatır.
     */
    public static void requireOfficial(URI uri) {
        if (!officialAuthority(uri)) {
            throw new IllegalArgumentException("ICECAT_UNSAFE_URL");
        }
        try {
            for (var address : InetAddress.getAllByName(uri.getHost())) {
                if (privateAddress(address)) {
                    throw new IllegalArgumentException("ICECAT_UNSAFE_ADDRESS");
                }
            }
        } catch (java.net.UnknownHostException exception) {
            throw new IllegalStateException("ICECAT_DNS_UNAVAILABLE", exception);
        }
    }

    /** Şema https, ana makine sabit listede, kimlik/parça yok, port varsayılan (443). */
    private static boolean officialAuthority(URI uri) {
        return "https".equals(uri.getScheme()) && HOSTS.contains(uri.getHost()) && uri.getUserInfo() == null
                && uri.getFragment() == null && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    /** Yerel, özel, bağlantı-yerel, multicast ve IPv6 ULA (fc00::/7; 0xfe maskesi fc/fd öneklerini yakalar) adreslerini özel sayar. */
    private static boolean privateAddress(InetAddress address) {
        var bytes = address.getAddress();
        return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isMulticastAddress()
                || (bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc);
    }

    /** Uygulama kapanırken HTTP istemcisinin bağlantılarını bırakır. */
    @PreDestroy
    public void close() {
        http.close();
    }

    /** Okunan bayt sayısı {@code maximum}'u aşarsa {@code ICECAT_RESPONSE_LIMIT} ile durur. */
    public static InputStream bounded(InputStream input, long maximum) {
        return new FilterInputStream(input) {
            private long count;
            private void counted(int size) throws IOException {
                if (size > 0) count += size;
                if (count > maximum) throw new IOException("ICECAT_RESPONSE_LIMIT");
            }
            @Override public int read() throws IOException {
                int value = super.read();
                if (value >= 0) counted(1);
                return value;
            }
            @Override public int read(byte[] data, int offset, int length) throws IOException {
                int size = in.read(data, offset, length); counted(size); return size;
            }
        };
    }

    /** İstekler arasına en az 1 saniye koyar (Icecat hız sınırına uyum); iş parçacıkları arasında senkronizedir. */
    private synchronized void pace() {
        long remaining = nextRequest - System.currentTimeMillis();
        if (remaining > 0) pause(remaining);
        nextRequest = System.currentTimeMillis() + MIN_REQUEST_INTERVAL_MS;
    }

    /** Bekler; kesilirse kesme bayrağını koruyup hata fırlatır. */
    private static void pause(long millis) {
        try { Thread.sleep(millis); }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ICECAT_INTERRUPTED", exception);
        }
    }

    private record Result<T>(int status, T value) { }
}
