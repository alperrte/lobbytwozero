package com.ltz.content.api.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.ltz.content.domain.exception.InvalidImageException;
import com.ltz.content.domain.enums.ImageRejectionReason;

class ImageModerationErrorTest {
    @Test
    void returnsStableModerationCodes() {
        var handler = new GlobalExceptionHandler();
        var rejected = handler.handleInvalidImage(new InvalidImageException(ImageRejectionReason.IMAGE_REJECTED));
        assertThat(rejected.getStatus()).isEqualTo(422);
        assertThat(rejected.getProperties()).containsEntry("code", "IMAGE_REJECTED");
        var unavailable = handler.handleInvalidImage(new InvalidImageException(ImageRejectionReason.IMAGE_MODERATION_UNAVAILABLE));
        assertThat(unavailable.getStatus()).isEqualTo(503);
        assertThat(unavailable.getProperties()).containsEntry("code", "IMAGE_MODERATION_UNAVAILABLE");
    }
}
