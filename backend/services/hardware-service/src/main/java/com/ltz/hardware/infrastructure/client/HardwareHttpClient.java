package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.infrastructure.security.HardwareAuthProperties;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Auth, User ve Performance servislerine giden ortak HTTP istemcisi: sınırlı yanıt, timeout (bağlantı
 * ve okuma değerleri {@link HardwareAuthProperties}'ten) ve sabit hedef; yönlendirme ve otomatik
 * retry yoktur. Hata durumunda {@link IOException} fırlatılır, çağıranlar fail closed davranır.
 */
@Component
public class HardwareHttpClient {
    /** Servis yanıtı üst sınırı (64 KiB); iç servis yanıtları çok daha küçüktür. */
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private final RestClient client;

    public HardwareHttpClient(HardwareAuthProperties properties) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout()).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(properties.readTimeout());
        client = RestClient.builder().requestFactory(factory).build();
    }

    /** JSON gövdeli POST; {@code authorization} verilirse Authorization başlığı olarak eklenir. */
    byte[] post(URI uri, Object body, String authorization) {
        return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .headers(headers -> {
                    if (authorization != null) headers.set(HttpHeaders.AUTHORIZATION, authorization);
                }).body(body).exchange((request, response) -> readJson(response));
    }

    /** Bearer token ile JSON döndüren GET. */
    byte[] get(URI uri, String authorization) {
        return client.get().uri(uri).accept(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange((request, response) -> readJson(response));
    }

    /** Yalnız 200 ve JSON içerik türünü kabul eder; gövde 64 KiB'ı aşarsa hata verir. */
    private static byte[] readJson(ClientHttpResponse response) throws IOException {
        if (response.getStatusCode().value() != 200) throw new IOException("Servis yanıtı alınamadı");
        if (response.getHeaders().getContentType() == null
                || !MediaType.APPLICATION_JSON.isCompatibleWith(response.getHeaders().getContentType())) {
            throw new IOException("Servis yanıt türü geçersiz");
        }
        // Sınırın bir fazlası okunur: taşma, tam sınırdaki yanıttan ayırt edilebilsin.
        byte[] bytes = response.getBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) throw new IOException("Servis yanıtı sınırı aşıyor");
        return bytes;
    }

    /**
     * Performance cihaz kontrolü: yalnız 204 cihazın hesaba ait ve etkin olduğunu gösterir; gövde
     * okunmaz.
     */
    boolean activeDevice(URI uri, String authorization) {
        return client.get().uri(uri).header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange((request, response) -> response.getStatusCode().value() == 204);
    }
}
