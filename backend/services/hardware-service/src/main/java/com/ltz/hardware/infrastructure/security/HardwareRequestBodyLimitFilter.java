package com.ltz.hardware.infrastructure.security;

import com.ltz.hardware.api.exception.HardwareProblems;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Hardware yazma isteklerinde gövde sınırı: mutasyonlar tek küçük kayıt alır, toplu yükleme yoktur.
 * Gövde en çok 16 KiB okunur; aşılırsa 413 döner, aksi hâlde başka filtreler tekrar okuyabilsin
 * diye tamponlanıp sarmalanır. Tek istisna fırsat görselidir (PUT multipart): gövdesi okunmadan
 * konteynere geçer ve boyutu spring.servlet.multipart ayarları sınırlar; burada yalnız
 * Content-Length en çok {@code spring.servlet.multipart.max-request-size} olabilir (tek kaynak
 * bu ayardır). Filtre CSRF filtresinden önce çalışır; böylece sınır aşan gövde hiç işlenmez.
 */
final class HardwareRequestBodyLimitFilter extends OncePerRequestFilter {
    private static final int MAX_BYTES = 16 * 1024;
    private static final String MULTIPART_FORM_DATA = "multipart/form-data";
    private static final String PROBLEM_CONTENT_TYPE = "application/problem+json";
    private static final Pattern IMAGE_PATH = Pattern.compile("^/api/v1/hardware/deal-posts/[0-9a-fA-F-]{36}/image$");
    private final ObjectMapper mapper;
    private final long maxImageRequestBytes;

    HardwareRequestBodyLimitFilter(ObjectMapper mapper, long maxImageRequestBytes) {
        if (maxImageRequestBytes <= 0) throw new IllegalArgumentException("Görsel istek sınırı geçersiz");
        this.mapper = mapper;
        this.maxImageRequestBytes = maxImageRequestBytes;
    }

    /** {@code /api/v1/hardware/} altındaki POST, PUT, DELETE istekleri ve olay alımı sınırlanır. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean hardwarePath = path(request).startsWith("/api/v1/hardware/") || path(request).equals("/internal/events");
        return !hardwarePath || !(request.getMethod().equals("POST") || request.getMethod().equals("PUT")
                || request.getMethod().equals("DELETE"));
    }

    /** Servlet yolu boşsa (bağlam kökünde eşlenmiş) istek URI'sine düşer. */
    private static String path(HttpServletRequest request) {
        return request.getServletPath().isEmpty() ? request.getRequestURI() : request.getServletPath();
    }

    /** Fırsat görseli yüklemesi mi: PUT, görsel yolu ve multipart içerik tipi birlikte aranır. */
    private static boolean imageUpload(HttpServletRequest request) {
        var type = request.getContentType();
        return "PUT".equals(request.getMethod()) && IMAGE_PATH.matcher(path(request)).matches()
                && type != null && type.regionMatches(true, 0, MULTIPART_FORM_DATA, 0, MULTIPART_FORM_DATA.length());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (imageUpload(request)) {
            if (request.getContentLengthLong() > maxImageRequestBytes) {
                reject(response, "Görsel isteği en fazla " + (maxImageRequestBytes / 1024) + " KiB olabilir.");
            } else {
                chain.doFilter(request, response);
            }
            return;
        }
        // Sınırın bir fazlası okunur: gövdenin sınırı aştığı, kesilmiş okumadan ayırt edilebilsin.
        byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            reject(response, "İstek gövdesi en fazla 16 KiB olabilir.");
            return;
        }
        chain.doFilter(new BufferedRequest(request, body), response);
    }

    /** 413 yanıtını ProblemDetail biçiminde yazar; gövde okunmaya devam edilmez. */
    private void reject(HttpServletResponse response, String detail) throws IOException {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, detail);
        problem.setProperty(HardwareProblems.CODE_PROPERTY, HardwareProblems.REQUEST_TOO_LARGE);
        response.setStatus(413);
        response.setContentType(PROBLEM_CONTENT_TYPE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, HardwareProblems.CACHE_CONTROL_VALUE);
        response.getWriter().write(mapper.writeValueAsString(problem));
    }

    /** Okunmuş gövdeyi bellekten yeniden sunar; sonraki filtreler akışı yine okuyabilir. */
    private static final class BufferedRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        BufferedRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            var input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public int read(byte[] bytes, int offset, int length) { return input.read(bytes, offset, length); }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("Bu API senkron JSON isteklerini destekler");
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
