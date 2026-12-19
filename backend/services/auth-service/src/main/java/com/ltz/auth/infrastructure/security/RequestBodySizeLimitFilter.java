package com.ltz.auth.infrastructure.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.PayloadTooLargeException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * İstek gövdesini üst sınırla korur. Content-Length bildirilmişse gövde okunmadan 413 döner;
 * bildirilmemişse (chunked) okuma sırasında sınır aşıldığında ayrıştırma durdurulur.
 */
public class RequestBodySizeLimitFilter extends OncePerRequestFilter {

    private final long maxBodyBytes;
    private final HandlerExceptionResolver exceptionResolver;

    /** Üst sınırı ve hata çözümleyiciyi alır. */
    public RequestBodySizeLimitFilter(long maxBodyBytes, HandlerExceptionResolver exceptionResolver) {
        this.maxBodyBytes = maxBodyBytes;
        this.exceptionResolver = exceptionResolver;
    }

    /** Büyük gövdeyi reddeder; boyutu bildirilmeyeni okurken sınırlar. */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > maxBodyBytes) {
            exceptionResolver.resolveException(request, response, null, new PayloadTooLargeException(null));
            return;
        }
        chain.doFilter(new BoundedBodyRequest(request, maxBodyBytes), response);
    }

    /** Gövde okumasını sınırlayan istek sarmalayıcısı. */
    private static final class BoundedBodyRequest extends HttpServletRequestWrapper {

        private final long maxBodyBytes;
        private ServletInputStream boundedStream;

        /** İsteği ve bayt sınırını alır. */
        BoundedBodyRequest(HttpServletRequest request, long maxBodyBytes) {
            super(request);
            this.maxBodyBytes = maxBodyBytes;
        }

        /** Sınırlı giriş akışını döner. */
        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (boundedStream == null) {
                boundedStream = new BoundedServletInputStream(super.getInputStream(), maxBodyBytes);
            }
            return boundedStream;
        }

        /** Sınırlı akış üzerinden karakter okuyucu döner. */
        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }

    /** Okunan baytı sayıp sınır aşılınca hata veren akış. */
    private static final class BoundedServletInputStream extends ServletInputStream {

        private final ServletInputStream delegate;
        private final long maxBodyBytes;
        private long bytesRead;

        /** Asıl akışı ve bayt sınırını alır. */
        BoundedServletInputStream(ServletInputStream delegate, long maxBodyBytes) {
            this.delegate = delegate;
            this.maxBodyBytes = maxBodyBytes;
        }

        /** Tek bayt okur ve sayar. */
        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value != -1) {
                count(1);
            }
            return value;
        }

        /** Bayt dizisi okur ve sayar. */
        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = delegate.read(buffer, offset, length);
            if (read > 0) {
                count(read);
            }
            return read;
        }

        /** Asıl akışın durumunu döner. */
        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        /** Asıl akışın hazır olma durumunu döner. */
        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        /** Dinleyiciyi asıl akışa iletir. */
        @Override
        public void setReadListener(ReadListener readListener) {
            delegate.setReadListener(readListener);
        }

        /** Toplamı artırır; sınır aşılırsa {@code PayloadTooLargeException}. */
        private void count(int read) {
            bytesRead += read;
            if (bytesRead > maxBodyBytes) {
                throw new PayloadTooLargeException(null);
            }
        }
    }
}
