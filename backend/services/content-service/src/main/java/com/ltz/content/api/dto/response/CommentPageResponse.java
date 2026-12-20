package com.ltz.content.api.dto.response;

import java.util.List;

/** Yorum sayfası (eskiden yeniye); {@code nextCursor} son sayfada null. {@code commentCount} görünür yorum sayısıdır. */
public record CommentPageResponse(List<CommentResponse> items, String nextCursor, int commentCount) {
}
