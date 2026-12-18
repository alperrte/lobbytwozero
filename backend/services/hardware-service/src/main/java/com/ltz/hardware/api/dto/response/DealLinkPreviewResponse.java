package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealLinkPreviewStatus;

/**
 * Form ön doldurma önerisi; hiçbir alan kaydedilmez. {@code status} OK değilse diğer alanlar null'dır.
 * {@code image.base64}, sunucuda doğrulanıp yeniden kodlanmış JPEG/PNG baytlarıdır.
 */
public record DealLinkPreviewResponse(DealLinkPreviewStatus status, String title, String description, PreviewImage image) {
    /** Önerilen görsel: sunucuda doğrulanmış MIME türü ve Base64 kodlu baytlar. */
    public record PreviewImage(String mimeType, String base64) { }

    /** Yalnız durumu taşıyan boş öneri; başlık, açıklama ve görsel null kalır. */
    public static DealLinkPreviewResponse empty(DealLinkPreviewStatus status) {
        return new DealLinkPreviewResponse(status, null, null, null);
    }
}
