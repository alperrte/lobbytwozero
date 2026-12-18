package com.ltz.hardware.infrastructure.security;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Resource;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Auth servisinin JWKS uç noktasından imza anahtarlarını okuyan sınırlı (boyut, süre, adres) kaynak. */
@Configuration(proxyBeanMethods = false)
public class HardwareJwksConfiguration {
    /** JWKS yanıtının üst sınırı (64 KiB); anahtar kümesi bundan çok küçüktür. */
    private static final int MAX_JWKS_BYTES = 64 * 1024;
    /** Anahtar kümesi önbellek ömrü (5 dk); anahtar rotasyonu bu sürede fark edilir. */
    private static final long JWKS_CACHE_TTL_MS = Duration.ofMinutes(5).toMillis();
    /** Önbellek yenilemesinin en çok bekleyeceği süre (5 sn). */
    private static final long JWKS_REFRESH_TIMEOUT_MS = Duration.ofSeconds(5).toMillis();
    /** İki JWKS isteği arasındaki en kısa aralık (1 sn); bilinmeyen kid ile saldırıda Auth'u korur. */
    private static final long JWKS_MIN_REFRESH_INTERVAL_MS = Duration.ofSeconds(1).toMillis();
    private static final String JWKS_UNAVAILABLE = "JWKS unavailable";

    /**
     * Auth servisinin JWKS uç noktasından imza anahtarlarını okur. Yönlendirme izlenmez, yanıt en
     * çok 64 KiB'tır, 5 dk önbelleğe alınır, en sık saniyede bir yenilenir; yeniden deneme ve
     * kesinti toleransı yoktur (erişilemezse doğrulama başarısız olur, fail closed).
     */
    @Bean(destroyMethod = "close")
    JWKSource<SecurityContext> hardwareJwkSource(HardwareAuthProperties properties) throws IOException {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout()).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(properties.readTimeout());
        var client = RestClient.builder().requestFactory(factory).build();
        var uri = properties.jwksUri();
        return JWKSourceBuilder.<SecurityContext>create(uri.toURL(), url -> {
            // Nimbus yalnız yapılandırılmış adresi alır; token'ın taşıdığı jku/x5u adresine istek
            // atılmaz.
            if (!uri.toString().equals(url.toString())) throw new IOException("Unexpected JWKS location");
            try {
                return client.get().uri(uri).exchange((request, response) -> {
                    if (response.getStatusCode().value() != 200) throw new IOException(JWKS_UNAVAILABLE);
                    // Sınırın bir fazlası okunur: taşma, kesilmiş yanıttan ayırt edilebilsin.
                    byte[] body = response.getBody().readNBytes(MAX_JWKS_BYTES + 1);
                    if (body.length > MAX_JWKS_BYTES) throw new IOException("JWKS response exceeds limit");
                    return new Resource(new String(body, StandardCharsets.UTF_8), "application/json");
                });
            } catch (RestClientException _) {
                throw new IOException(JWKS_UNAVAILABLE);
            }
        }).cache(JWKS_CACHE_TTL_MS, JWKS_REFRESH_TIMEOUT_MS).refreshAheadCache(false).retrying(false)
                .rateLimited(JWKS_MIN_REFRESH_INTERVAL_MS).outageTolerant(false).build();
    }
}
