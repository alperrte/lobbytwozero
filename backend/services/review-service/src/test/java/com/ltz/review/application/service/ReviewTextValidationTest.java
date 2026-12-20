package com.ltz.review.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ltz.review.api.dto.request.CreateReviewRequest;
import com.ltz.review.api.dto.request.UpdateReviewRequest;
import com.ltz.review.domain.exception.ReviewException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

class ReviewTextValidationTest {
    @Test
    void createUpdateAndServiceKeepTheSameBodyLimit() {
        String accepted = "x".repeat(5000);
        String rejected = accepted + "x";
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new CreateReviewRequest(accepted)).isEmpty());
            assertTrue(validator.validate(new UpdateReviewRequest(0L, accepted)).isEmpty());
            assertFalse(validator.validate(new CreateReviewRequest(rejected)).isEmpty());
            assertFalse(validator.validate(new UpdateReviewRequest(0L, rejected)).isEmpty());
        }
        assertEquals(accepted, ReviewService.checkedBody(accepted));
        assertEquals("İnceleme 1–5000 karakter düz metin olmalıdır.",
                assertThrows(ReviewException.class, () -> ReviewService.checkedBody(rejected)).getMessage());
    }
}
