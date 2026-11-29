package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.response.DealImageContent;
import com.ltz.hardware.api.dto.response.DealImageInfo;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealPostRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gönderi başına tek isteğe bağlı görsel. Yazma yalnız gönderi sahibine açıktır (başkasının gönderisi 404 döner, IDOR yok);
 * okuma gönderi ile aynı görünürlüğü izler. Baytlar hardware_db'dedir; silme/değiştirme aynı transaction'da yapılır,
 * böylece yetim bayt kalmaz.
 */
@Service
public class HardwareDealImageService {
    static final int DAILY_IMAGE_WRITE_LIMIT = 30;

    private final HardwareDealPostRepository posts;
    private final HardwareDealJdbcRepository jdbc;
    private final HardwareReviewWriteRepository writes;
    private final DealImageSanitizer sanitizer;
    private final CurrentActor actor;

    public HardwareDealImageService(HardwareDealPostRepository posts, HardwareDealJdbcRepository jdbc,
            HardwareReviewWriteRepository writes, DealImageSanitizer sanitizer, CurrentActor actor) {
        this.posts = posts;
        this.jdbc = jdbc;
        this.writes = writes;
        this.sanitizer = sanitizer;
        this.actor = actor;
    }

    @Transactional
    public DealImageInfo put(UUID postId, byte[] upload, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var post = posts.findOwnedForUpdate(postId, viewer).orElseThrow(HardwareNotFoundException::new);
        if (post.getStatus() != DealContentStatus.VISIBLE) throw new HardwareNotFoundException();
        if (jdbc.imageWritesSince(viewer, Instant.now().minus(Duration.ofDays(1))) >= DAILY_IMAGE_WRITE_LIMIT) {
            throw new HardwareRateLimitException();
        }
        var image = sanitizer.sanitize(upload);
        jdbc.upsertImage(postId, image.mimeType(), image.width(), image.height(), image.content());
        jdbc.audit(viewer, "PUT_POST_IMAGE", postId, "USER_DEAL_IMAGE_SAVED");
        return jdbc.imagesAmong(Set.of(postId)).get(postId);
    }

    @Transactional
    public void delete(UUID postId, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        posts.findOwnedForUpdate(postId, viewer).orElseThrow(HardwareNotFoundException::new);
        if (jdbc.deleteImage(postId)) jdbc.audit(viewer, "DELETE_POST_IMAGE", postId, "USER_DEAL_IMAGE_DELETED");
    }

    @Transactional(readOnly = true)
    public DealImageContent content(UUID postId) {
        var viewer = actor.requireUserId();
        var post = posts.findByIdAndStatusNot(postId, DealContentStatus.DELETED).orElseThrow(HardwareNotFoundException::new);
        if (post.getStatus() != DealContentStatus.VISIBLE && !viewer.equals(post.getAuthorId())) {
            throw new HardwareNotFoundException();
        }
        return jdbc.imageContent(postId).orElseThrow(HardwareNotFoundException::new);
    }
}
