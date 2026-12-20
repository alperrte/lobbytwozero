package com.ltz.mail.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Gövde boyutu filtresinin birim testleri (sınır 8 bayt). */
class RequestBodySizeLimitFilterTest {

    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    private final RequestBodySizeLimitFilter filter = new RequestBodySizeLimitFilter(8, resolver);

    /** Bildirilen uzunluk sınırı aşarsa istek zincire girmez. */
    @Test
    void bildirilenUzunlukSiniriAsarsaZincireGirmez() throws ServletException, IOException {
        MockHttpServletRequest request = request("123456789");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        verify(resolver).resolveException(eq(request), eq(response), eq(null), any(ErrorResponseException.class));
    }

    /** Sınır içindeki gövde akış ve okuyucudan okunur. */
    @Test
    void sinirIcindekiGovdeOkunur() throws ServletException, IOException {
        assertThat(filtered("12345678").getInputStream().readAllBytes()).hasSize(8);
        assertThat(filtered("abc").getReader().readLine()).isEqualTo("abc");
    }

    /** Uzunluk bildirmeyen gövde sınır aşılınca okuma sırasında kesilir. */
    @Test
    void uzunlukBildirmeyenGovdeButceTukenincedurur() throws ServletException, IOException {
        HttpServletRequest chunked = filtered(new MockHttpServletRequest() {
            {
                setContent("123456789".getBytes(StandardCharsets.UTF_8));
            }

            /** Uzunluk bildirmeyen (chunked) isteği taklit eder. */
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        });

        try (var stream = chunked.getInputStream()) {
            assertThatThrownBy(() -> {
                while (stream.read() >= 0) {
                    // bütçe tükenene kadar tek bayt okunur
                }
            }).isInstanceOf(ErrorResponseException.class);
        }
    }

    /** Verilen gövdeli sahte istek kurar. */
    private static MockHttpServletRequest request(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    /** Metin gövdeli isteği filtreden geçirip zincire ulaşan hâlini döner. */
    private HttpServletRequest filtered(String body) throws ServletException, IOException {
        return filtered(request(body));
    }

    /** İsteği filtreden geçirip zincire ulaşan hâlini döner. */
    private HttpServletRequest filtered(MockHttpServletRequest request) throws ServletException, IOException {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        ServletRequest passed = chain.getRequest();
        return (HttpServletRequest) passed;
    }
}
