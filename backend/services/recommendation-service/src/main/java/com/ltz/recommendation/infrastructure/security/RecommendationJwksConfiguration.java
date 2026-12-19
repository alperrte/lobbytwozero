package com.ltz.recommendation.infrastructure.security;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Resource;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Auth JWKS anahtarlarını sabit origin/yoldan, sınırlı boyut ve süreyle önbelleğe alarak okur; JWT
 * imza doğrulaması bu anahtarlarla yapılır.
 */
@Configuration(proxyBeanMethods = false)
public class RecommendationJwksConfiguration {
    private static final int MAX_JWKS_BYTES = 65536;
    /** Anahtar kümesi 5 dk önbellekte tutulur; yenileme beklemesi 5 sn ile, uzak çağrılar saniyede bir ile sınırlıdır (ms). */
    private static final long CACHE_TTL_MS = 300000;
    private static final long CACHE_REFRESH_TIMEOUT_MS = 5000;
    private static final long MIN_REFRESH_INTERVAL_MS = 1000;

    @Bean(destroyMethod = "close")
    JWKSource<SecurityContext> recommendationJwkSource(RecommendationAuthProperties properties) throws IOException {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout()).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(properties.readTimeout());
        var client = RestClient.builder().requestFactory(factory).build();
        var uri = properties.jwksUri();
        return JWKSourceBuilder.<SecurityContext>create(uri.toURL(), url -> {
            // Nimbus yalnız yapılandırılmış origin/yolu alır; token'ın taşıdığı jku/x5u adresine asla gidilmez.
            if (!uri.toString().equals(url.toString())) throw new IOException("Unexpected JWKS location");
            try {
                return client.get().uri(uri).exchange((request, response) -> {
                    if (response.getStatusCode().value() != 200) throw new IOException("JWKS unavailable");
                    byte[] body = response.getBody().readNBytes(MAX_JWKS_BYTES + 1);
                    if (body.length > MAX_JWKS_BYTES) throw new IOException("JWKS response exceeds limit");
                    return new Resource(new String(body, StandardCharsets.UTF_8), "application/json");
                });
            } catch (RestClientException _) {
                throw new IOException("JWKS unavailable");
            }
        }).cache(CACHE_TTL_MS, CACHE_REFRESH_TIMEOUT_MS).refreshAheadCache(false).retrying(false)
                .rateLimited(MIN_REFRESH_INTERVAL_MS).outageTolerant(false).build();
    }
}
