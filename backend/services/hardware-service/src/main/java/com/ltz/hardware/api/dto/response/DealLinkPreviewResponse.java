package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealLinkPreviewStatus;

/**
 * Form ön doldurma önerisi; hiçbir alan kaydedilmez. {@code status} OK değilse diğer alanlar null'dır.
 * {@code image.base64}, sunucuda doğrulanıp yeniden kodlanmış JPEG/PNG baytlarıdır.
 */
public record DealLinkPreviewResponse(DealLinkPreviewStatus status, String title, String description, PreviewImage image) {
    public record PreviewImage(String mimeType, String base64) { }

    public static DealLinkPreviewResponse empty(DealLinkPreviewStatus status) {
        return new DealLinkPreviewResponse(status, null, null, null);
    }
}
