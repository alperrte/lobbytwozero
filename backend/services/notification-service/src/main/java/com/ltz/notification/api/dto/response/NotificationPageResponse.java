package com.ltz.notification.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** {@code nextCursor} son sayfada gövdede yer almaz. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificationPageResponse(List<Item> items, String nextCursor) {

    /**
     * {@code event} yalnız etkinlik, {@code community} yalnız topluluk, {@code news} yalnız haber, {@code hardware} yalnız
     * donanım kaldırma bildirimlerinde gövdede yer alır. {@code actorId} aşağı oy bildiriminde (oyu verenin kimliği
     * gösterilmez) ve moderasyonla kaldırma bildiriminde {@code null} döner.
     */
    public record Item(UUID id, String type, UUID subjectId, String conversationType, UUID actorId, int count,
                       boolean read, Instant createdAt, Instant updatedAt,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Event event,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Community community,
                       @JsonInclude(JsonInclude.Include.NON_NULL) News news,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Hardware hardware) {
    }

    /**
     * Haber bildiriminin hedefi: haber ve (yorum bildiriminde) yorum. {@code reply} alıcının kendi yorumuna yanıt geldiğini
     * belirtir. Bağlantıyı istemci kurar (Topluluk → Haberler → haber detayı); boş alanlar gövdede yer almaz.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record News(UUID contentId, UUID commentId, Boolean reply) {
    }

    /** Kaldırılan donanım içeriğinin adı: ürün adı ya da indirim başlığı; boş alan gövdede yer almaz. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Hardware(String productName, String dealTitle) {
    }

    /**
     * Topluluk bildiriminin hedefi: gönderi ve (yorum bildiriminde) en son yorum. {@code reply} alıcının kendi yorumuna
     * yanıt geldiğini belirtir. Bağlantıyı istemci kurar; boş alanlar gövdede yer almaz.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Community(UUID postId, UUID commentId, Boolean reply) {
    }

    /** Etkinlik bildiriminin anlık görüntüsü; boş alanlar gövdede yer almaz. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Event(String title, Instant startsAt, Instant endsAt, Integer minutesUntilStart,
                        Boolean scheduleChanged) {
    }
}
