package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.application.service.DealImageSanitizerTest;
import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gerçek Tomcat üzerinde Content-Length göndermeyen (chunked) görsel yüklemeleri. Filtre yalnız
 * Content-Length'i denetler; chunked istekte sınırı {@code spring.servlet.multipart.*} akış
 * sırasında uygulamalıdır. Bu sınıf bu sözleşmeyi gerçek sunucuda kanıtlar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"logging.level.root=INFO", "debug=false"})
class HardwareChunkedUploadIntegrationTest extends PostgresIntegrationSupport {
    @TestConfiguration(proxyBeanMethods = false)
    static class AuthTestConfiguration {
        @Bean @Primary
        HardwareAuthProperties hardwareTestAuthProperties() {
            return new HardwareAuthProperties(URI.create("http://127.0.0.1:" + JWKS.getAddress().getPort()),
                    "ltz-auth", "ltz-api", Duration.ofMillis(500), Duration.ofSeconds(1));
        }
    }

    private static final String BASE = "/api/v1/hardware/deal-posts";
    private static final String BOUNDARY = "ltz-test-boundary";
    private static final int CONNECTION_CLOSED = -1;
    static final Path COMPILED;
    static final ProductionAuthSupport AUTH;
    static final HttpServer JWKS;

    static {
        try {
            COMPILED = Files.createTempDirectory("hardware-chunked-contract-");
            AUTH = new ProductionAuthSupport(COMPILED);
            JWKS = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] body = AUTH.jwks().getBytes(StandardCharsets.UTF_8);
            JWKS.createContext("/api/v1/auth/.well-known/jwks.json", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
                exchange.close();
            });
            JWKS.start();
        } catch (Exception exception) { throw new ExceptionInInitializerError(exception); }
    }

    @AfterAll
    static void release() throws Exception {
        JWKS.stop(0);
        AUTH.close();
        try (var files = Files.walk(COMPILED)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private String createPost(String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + BASE))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"category":"OTHER","title":"Chunked sınır","body":"Chunked yükleme sınırı için kampanya"}"""))
                .build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        return response.headers().firstValue("Location").orElseThrow();
    }

    /** Uzunluğu bilinmeyen akış: HttpClient Content-Length yerine Transfer-Encoding: chunked gönderir. */
    private HttpResponse<String> chunkedUpload(String location, String token, byte[] file) throws Exception {
        var head = ("--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"x.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        var tail = ("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8);
        var path = URI.create(location).getPath();
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path + "/image"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .PUT(HttpRequest.BodyPublishers.ofInputStream(() -> stream(head, file, tail))).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static InputStream stream(byte[] head, byte[] file, byte[] tail) {
        return new SequenceInputStream(new SequenceInputStream(new ByteArrayInputStream(head),
                new ByteArrayInputStream(file)), new ByteArrayInputStream(tail));
    }

    /** Verilen toplam bayta kadar sıfır üreten, ne kadar okunduğunu sayan sınırlı akış. */
    private static InputStream endless(AtomicLong sent, long total) {
        return new InputStream() {
            @Override
            public int read() {
                return sent.getAndIncrement() < total ? 0 : -1;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) {
                long left = total - sent.get();
                if (left <= 0) {
                    return -1;
                }
                int count = (int) Math.min(length, left);
                sent.addAndGet(count);
                return count;
            }
        };
    }

    private int storedImages() {
        return jdbc.queryForObject("SELECT count(*) FROM hardware_deal_post_images", Integer.class);
    }

    @Test
    void chunkedUploadWithinLimitIsAccepted() throws Exception {
        String token = AUTH.token(UUID.randomUUID(), "PLAYER");
        var response = chunkedUpload(createPost(token), token, DealImageSanitizerTest.image("png", 16, 16));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(storedImages()).isEqualTo(1);
    }

    @Test
    void chunkedUploadOverFileLimitIsRejectedWith413() throws Exception {
        String token = AUTH.token(UUID.randomUUID(), "PLAYER");
        int before = storedImages();
        // 2 MiB + 1 B dosya, 2,5 MiB istek sınırının altında: yalnız max-file-size devreye girer.
        var response = chunkedUpload(createPost(token), token, new byte[2 * 1024 * 1024 + 1]);
        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).contains("IMAGE_TOO_LARGE");
        assertThat(storedImages()).isEqualTo(before);
    }

    @Test
    void chunkedUploadFarOverRequestLimitIsCutOffAndNeverStored() throws Exception {
        String token = AUTH.token(UUID.randomUUID(), "PLAYER");
        int before = storedImages();
        var location = createPost(token);
        long total = 64L * 1024 * 1024;
        var sent = new AtomicLong();
        var head = ("--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"x.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + URI.create(location).getPath() + "/image"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .PUT(HttpRequest.BodyPublishers.ofInputStream(() -> new SequenceInputStream(new ByteArrayInputStream(head), endless(sent, total))))
                .build();
        int status;
        try {
            status = client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
        } catch (IOException closedWhileUploading) {
            // Sunucu sınırı aşınca bağlantıyı keser; istemci 413 yerine kopma görebilir.
            status = CONNECTION_CLOSED;
        }
        assertThat(status).isIn(413, CONNECTION_CLOSED);
        // Sınırsız okunsaydı 64 MiB'ın tamamı tüketilirdi; sunucu 2,5 MiB sınırı + soket/yutma payında keser.
        assertThat(sent.get()).isLessThan(16L * 1024 * 1024);
        assertThat(storedImages()).isEqualTo(before);
    }
}
