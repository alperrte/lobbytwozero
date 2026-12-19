package com.ltz.recommendation.infrastructure.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import tools.jackson.databind.ObjectMapper;

/**
 * Filtre ve güvenlik zincirinde (controller dışında) üretilen hataları aynı ProblemDetail biçiminde yazar;
 * böylece 401/403/413 yanıtları controller hatalarıyla aynı kod alanını ve önbellek başlığını taşır.
 */
final class RecommendationProblemWriter {
    /** Hata gövdesi de kullanıcıya özel sayılır; önbelleğe alınmaz. */
    private static final String NO_STORE = "private, no-store";

    private RecommendationProblemWriter() { }

    static void write(HttpServletResponse response, ObjectMapper mapper, int status, String code) throws IOException {
        ProblemDetail body = ProblemDetail.forStatus(status);
        body.setProperty("code", code);
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, NO_STORE);
        mapper.writeValue(response.getOutputStream(), body);
    }
}
