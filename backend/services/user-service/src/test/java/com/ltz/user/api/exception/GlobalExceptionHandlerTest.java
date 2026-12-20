package com.ltz.user.api.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/** İstemcinin güvendiği sabit hata kodu ve metinleri (veritabanı gerektirmez). */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    /** Büyük gövde sabit kod ve metinle {@code 413} döner. */
    @Test
    void buyukGovdeSabitKodVeMetinle413Doner() {
        ResponseEntity<ProblemDetail> response = handler.handleContentTooLarge();

        assertThat(response.getStatusCode().value()).isEqualTo(413);
        assertThat(response.getBody().getDetail()).isEqualTo("Request body is too large.");
        assertThat(response.getBody().getProperties()).containsEntry("code", "PAYLOAD_TOO_LARGE");
    }
}
