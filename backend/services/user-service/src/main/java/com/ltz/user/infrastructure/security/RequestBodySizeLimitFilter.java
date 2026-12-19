package com.ltz.user.infrastructure.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.function.ToLongFunction;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ContentTooLargeException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * İstek gövdesinin bayt üst sınırı; sınır isteğe göre seçilir (JSON uçları küçük, görsel yükleme uçları kendi sınırında).
 * Bildirilen Content-Length sınırı aşıyorsa gövde okunmadan reddedilir; uzunluk bildirilmeyen (chunked) gövdede ise okuma
 * bütçesi tükenince ayrıştırma durdurulur. İkisi de 413 ProblemDetail döner.
 */
public class RequestBodySizeLimitFilter extends OncePerRequestFilter {

    private final ToLongFunction<HttpServletRequest> limits;
    private final HandlerExceptionResolver resolver;

    /** İsteğe göre sınır seçen işlev ve hata çözücüyle filtreyi kurar. */
    public RequestBodySizeLimitFilter(ToLongFunction<HttpServletRequest> limits, HandlerExceptionResolver resolver) {
        this.limits = limits;
        this.resolver = resolver;
    }

    /** Bildirilen boyut sınırı aşıyorsa hemen reddeder; aksi halde okumayı sınırlayarak devam eder. */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long limit = limits.applyAsLong(request);
        if (request.getContentLengthLong() > limit) {
            resolver.resolveException(request, response, null, new ContentTooLargeException(null));
            return;
        }
        chain.doFilter(new LimitedRequest(request, limit), response);
    }

    /** Gövde okuması sınırlandırılmış istek sarmalayıcısı. */
    private static final class LimitedRequest extends HttpServletRequestWrapper {

        private final long limit;

        /** Sarmalanacak istek ve bayt sınırıyla oluşturur. */
        LimitedRequest(HttpServletRequest request, long limit) {
            super(request);
            this.limit = limit;
        }

        /** Sınırlı akış döner. */
        @Override
        public ServletInputStream getInputStream() throws IOException {
            return new LimitedStream(super.getInputStream(), limit);
        }

        /** Sınırlı akışın üzerine karakter okuyucu kurar. */
        @Override
        public BufferedReader getReader() throws IOException {
            String declared = getCharacterEncoding();
            Charset charset = declared == null ? StandardCharsets.UTF_8 : Charset.forName(declared);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }

    /** Okunan baytları bütçeden düşen ve aşımda hata veren akış. */
    private static final class LimitedStream extends ServletInputStream {

        private final ServletInputStream source;
        private long budget;

        /** Kaynak akış ve bayt bütçesiyle oluşturur. */
        LimitedStream(ServletInputStream source, long budget) {
            this.source = source;
            this.budget = budget;
        }

        /** Tek bayt okur ve bütçeden düşer. */
        @Override
        public int read() throws IOException {
            int next = source.read();
            if (next >= 0) {
                spend(1);
            }
            return next;
        }

        /** Blok okur ve okunan kadarını bütçeden düşer. */
        @Override
        public int read(byte[] target, int from, int length) throws IOException {
            int count = source.read(target, from, length);
            if (count > 0) {
                spend(count);
            }
            return count;
        }

        /** Kaynak akışa devreder. */
        @Override
        public boolean isFinished() {
            return source.isFinished();
        }

        /** Kaynak akışa devreder. */
        @Override
        public boolean isReady() {
            return source.isReady();
        }

        /** Kaynak akışa devreder. */
        @Override
        public void setReadListener(ReadListener listener) {
            source.setReadListener(listener);
        }

        /** Bütçeden düşer; aşılırsa {@code 413} hatasına yol açan istisnayı fırlatır. */
        private void spend(long bytes) {
            // Content-Length bildirilmese de sınır, gövde okunurken uygulanır.
            budget -= bytes;
            if (budget < 0) {
                throw new ContentTooLargeException(null);
            }
        }
    }
}
