package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.DealLinkSource;
import com.ltz.hardware.application.service.DealImageSanitizer;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

/**
 * Kullanıcının paylaştığı kampanya bağlantısının sayfa meta verisini ve görselini çeker. Sabit
 * allowlist, iç adres engeli (SSRF), yönlendirme/çerez/kimlik bilgisi yok; gövde ve toplam süre
 * sınırlıdır. Başarısızlıkta boş sonuç döner, çağıran bağlantıyı yine kabul edebilir.
 */
@Component
public class DealLinkHttpClient implements DealLinkSource {
    /** Sayfa gövdesi üst sınırı (1 MiB); meta etiketleri sayfanın başındadır. */
    private static final int MAX_PAGE_BYTES = 1024 * 1024;
    /** İstek başına toplam süre (bağlantı + okuma); yavaş sunucular iş parçacığını tutamaz. */
    private static final Duration TOTAL = Duration.ofSeconds(5);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String IMAGE_TYPE_PREFIX = "image/";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final DealImageSanitizer sanitizer;

    public DealLinkHttpClient(DealImageSanitizer sanitizer) { this.sanitizer = sanitizer; }

    /** Bağlantı mağaza allowlist'indeyse sayfa meta verisi okunabilir. */
    @Override
    public boolean supportsPage(URI uri) {
        return DealLinkAddressPolicy.store(uri);
    }

    /** Meta etiketleri sayfanın başındadır; sınırı aşan gövde hata değil, kesik okunur. */
    @Override
    public Optional<Page> page(URI uri) {
        if (!DealLinkAddressPolicy.store(uri) || !resolvesPublicly(uri)) return Optional.empty();
        return exchange(uri, "text/html", MAX_PAGE_BYTES, true, TOTAL);
    }

    /** Görsel yalnız allowlist'teki mağaza/CDN ana makinelerinden ve genel adresten indirilir. */
    @Override
    public Optional<byte[]> image(URI uri) {
        if (!DealLinkAddressPolicy.image(uri) || !resolvesPublicly(uri)) return Optional.empty();
        return exchange(uri, IMAGE_TYPE_PREFIX, sanitizer.maxBytes(), false, TOTAL).map(Page::body);
    }

    /** Ana makinenin tüm DNS kayıtları genel adres olmalıdır; çözümlenemeyen ad reddedilir. */
    private static boolean resolvesPublicly(URI uri) {
        try {
            for (var address : InetAddress.getAllByName(uri.getHost())) {
                if (!DealLinkAddressPolicy.publicAddress(address)) return false;
            }
            return true;
        } catch (UnknownHostException _) {
            return false;
        }
    }

    /**
     * Tek GET isteği: yönlendirme yok, yalnız sıkıştırmasız (identity) 200 yanıtı ve beklenen
     * içerik türü kabul edilir. Gövde {@code maxBytes} ile sınırlanır; toplam süre aşılırsa istek
     * iptal edilir ve boş sonuç döner.
     */
    Optional<Page> exchange(URI uri, String expectedType, int maxBytes, boolean truncate, Duration total) {
        // Görsel isteğinde Accept yalnız JPEG ve PNG'yi bildirir; sayfa isteğinde yalnız beklenen tür.
        String accept = expectedType + (IMAGE_TYPE_PREFIX.equals(expectedType) ? "jpeg,image/png" : "");
        var request = HttpRequest.newBuilder(uri).timeout(total).header("Accept", accept)
                .header("User-Agent", "LTZ-LinkPreview/1.0").GET().build();
        var pending = http.sendAsync(request, info -> accepted(info, expectedType)
                ? new Capped(maxBytes, truncate) : new Capped(0, false));
        try {
            var response = pending.get(total.toMillis(), TimeUnit.MILLISECONDS);
            return response.body().map(body -> new Page(body,
                    contentType(response.headers().firstValue(CONTENT_TYPE))));
        } catch (InterruptedException _) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException _) {
            pending.cancel(true);
            return Optional.empty();
        }
    }

    /** Başlıklar gövdeden önce denetlenir; kabul edilmezse gövde hiç okunmaz. */
    private static boolean accepted(HttpResponse.ResponseInfo info, String expectedType) {
        var encoding = info.headers().firstValue("Content-Encoding").orElse("identity");
        return info.statusCode() == 200 && "identity".equalsIgnoreCase(encoding)
                && contentType(info.headers().firstValue(CONTENT_TYPE)).startsWith(expectedType);
    }

    /** Başlık yoksa boş metin; karşılaştırma için küçük harfe çevrilip kırpılır. */
    private static String contentType(Optional<String> header) {
        return header.orElse("").toLowerCase(Locale.ROOT).strip();
    }

    @PreDestroy
    public void close() {
        http.shutdownNow();
    }

    /** Sınır 0 ise gövde hiç okunmaz; sınır aşılınca bağlantı kesilir. */
    private static final class Capped implements HttpResponse.BodySubscriber<Optional<byte[]>> {
        private final int max;
        private final boolean truncate;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final CompletableFuture<Optional<byte[]>> result = new CompletableFuture<>();
        private Flow.Subscription subscription;

        Capped(int max, boolean truncate) {
            this.max = max;
            this.truncate = truncate;
        }

        @Override public CompletionStage<Optional<byte[]>> getBody() { return result; }

        @Override
        public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            if (max == 0) {
                value.cancel();
                result.complete(Optional.empty());
            } else {
                value.request(1);
            }
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            for (var buffer : buffers) {
                var chunk = new byte[Math.min(buffer.remaining(), max - bytes.size())];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
                if (buffer.hasRemaining()) {
                    subscription.cancel();
                    result.complete(truncate ? Optional.of(bytes.toByteArray()) : Optional.empty());
                    return;
                }
            }
            subscription.request(1);
        }

        @Override public void onError(Throwable failure) { result.completeExceptionally(failure); }

        @Override public void onComplete() { result.complete(Optional.of(bytes.toByteArray())); }
    }
}
