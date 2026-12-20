package com.ltz.content.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Yorum sayfası: eskiden yeniye; {@code limit} varsayılanı 50, üst sınırı 100; {@code cursor} opaktır. */
public record CommentPageRequest(@Min(1) @Max(100) Integer limit, @Size(max = 200) String cursor) {
}
