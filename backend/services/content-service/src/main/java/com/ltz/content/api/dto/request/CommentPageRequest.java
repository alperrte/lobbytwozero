package com.ltz.content.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * {@code GET /contents/{id}/comments} sorgusu: eskiden yeniye; {@code limit} varsayılanı 50, üst sınırı 100 (tek yanıtın
 * boyutunu sınırlar); {@code cursor} opaktır ve önceki yanıtın {@code nextCursor} değeridir.
 */
public record CommentPageRequest(@Min(1) @Max(100) Integer limit, @Size(max = 200) String cursor) {
}
