package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.request.CreateDealCommentRequest;
import com.ltz.hardware.api.dto.response.DealCommentPageResponse;
import com.ltz.hardware.api.dto.response.DealCommentResponse;
import com.ltz.hardware.application.mapper.HardwareDealMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.domain.entity.HardwareDealComment;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealCommentRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kampanya gönderisi yorumları. Yazma işlemleri kullanıcı başına hız sınırına tabidir. Yalnız görünür
 * gönderiye yorum yapılır; yanıt tek seviyedir (yanıta yanıt yok), görünür bir üst yoruma verilir ve üst yorum başına
 * en fazla {@code MAX_REPLIES} yanıt kabul edilir. Gönderinin yorum sayacı aynı işlemde güncellenir.
 */
@Service
public class HardwareDealCommentService {
    /** Bir üst yorumun alabileceği en fazla yanıt; aşılırsa {@code HardwareConflictException} fırlatılır. */
    static final int MAX_REPLIES = 100;

    private final HardwareDealCommentRepository comments;
    private final HardwareDealPostService postService;
    private final HardwareDealJdbcRepository jdbc;
    private final HardwareDealMapper mapper;
    private final HardwareReviewWriteRepository writes;
    private final CurrentActor actor;

    public HardwareDealCommentService(HardwareDealCommentRepository comments, HardwareDealPostService postService,
            HardwareDealJdbcRepository jdbc, HardwareDealMapper mapper, HardwareReviewWriteRepository writes,
            CurrentActor actor) {
        this.comments = comments;
        this.postService = postService;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.writes = writes;
        this.actor = actor;
    }

    /**
     * Gönderinin üst yorumlarını sayfalar; sayfadaki tüm yanıtlar tek sorguyla çekilip üst yoruma gruplanır (N+1 yok).
     * Yanıtların altında ayrıca yanıt listesi yoktur, çünkü yanıta yanıt verilemez. Gizli veya silinmiş gönderi 404'tür.
     */
    @Transactional(readOnly = true)
    public DealCommentPageResponse list(UUID postId, int page, int size) {
        var viewer = actor.requireUserId();
        postService.visiblePost(postId);
        var roots = comments.findRoots(postId, PageRequest.of(page, size));
        var ids = roots.map(HardwareDealComment::getId).getContent();
        Map<UUID, List<HardwareDealComment>> replies = ids.isEmpty() ? Map.of()
                : comments.findReplies(ids).stream().collect(Collectors.groupingBy(HardwareDealComment::getParentId));
        var items = roots.map(root -> mapper.toResponse(root, viewer,
                replies.getOrDefault(root.getId(), List.of()).stream()
                        .map(r -> mapper.toResponse(r, viewer, List.<DealCommentResponse>of())).toList())).getContent();
        return new DealCommentPageResponse(items, roots.getNumber(), roots.getSize(), roots.getTotalElements(),
                roots.getTotalPages());
    }

    /**
     * Yorum veya yanıt ekler. Sıra: hız sınırı, görünür gönderi, üst yorum denetimi (aynı gönderiye ait olmalı; yanıta
     * yanıt {@code IllegalArgumentException}, görünür olmayan üst yorum 404, {@link #MAX_REPLIES} aşımı çakışma).
     * Yorum, gönderi yorum sayacı ve denetim kaydı tek işlemde yazılır; hata olursa sayaç ile satır ayrışmaz.
     */
    @Transactional
    public DealCommentResponse create(UUID postId, CreateDealCommentRequest request, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        postService.visiblePost(postId);
        if (request.parentId() != null) {
            var parent = comments.findByIdAndPostId(request.parentId(), postId).orElseThrow(HardwareNotFoundException::new);
            if (parent.getParentId() != null) throw new IllegalArgumentException("Yanıtlara yanıt verilemez");
            if (parent.getStatus() != DealContentStatus.VISIBLE) throw new HardwareNotFoundException();
            if (comments.countByParentId(parent.getId()) >= MAX_REPLIES) throw new HardwareConflictException();
        }
        var comment = comments.saveAndFlush(new HardwareDealComment(postId, request.parentId(), viewer, request.body()));
        jdbc.adjustComments(postId, 1);
        jdbc.audit(viewer, "CREATE_COMMENT", comment.getId(), "USER_DEAL_COMMENT_CREATED");
        return mapper.toResponse(comment, viewer, List.of());
    }

    /**
     * Yorumu yalnız sahibi siler ({@code findOwnedForUpdate}; başkasının veya olmayan yorum 404, IDOR yok). Sürüm doğrulanır,
     * silme mantıksaldır ve gönderi yorum sayacı aynı işlemde bir azaltılır.
     */
    @Transactional
    public void delete(UUID postId, UUID commentId, long version, String peer) {
        var viewer = actor.requireUserId();
        writes.limit(viewer, peer, false);
        var comment = comments.findOwnedForUpdate(commentId, postId, viewer).orElseThrow(HardwareNotFoundException::new);
        comment.requireVersion(version);
        comment.delete();
        comments.flush();
        jdbc.adjustComments(postId, -1);
        jdbc.audit(viewer, "DELETE_COMMENT", commentId, "USER_DEAL_COMMENT_DELETED");
    }
}
