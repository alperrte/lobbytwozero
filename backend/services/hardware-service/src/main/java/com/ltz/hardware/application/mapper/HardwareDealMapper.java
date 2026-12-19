package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.response.DealCommentResponse;
import com.ltz.hardware.api.dto.response.DealImageInfo;
import com.ltz.hardware.api.dto.response.DealPostResponse;
import com.ltz.hardware.api.dto.response.DealReportResponse;
import com.ltz.hardware.domain.entity.HardwareDealComment;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Kampanya gönderisi ve yorumlarını DTO'ya çevirir. {@code mine} görüntüleyiciden, {@code expired} anlık
 * zamandan hesaplanır; gizlenen veya silinen yorumun yazar ve metni dönmez, {@code deleted=true} olur.
 */
@Component
public class HardwareDealMapper {
    public DealPostResponse toResponse(HardwareDealPost post, UUID viewer, DealVoteDirection vote, DealImageInfo image) {
        return new DealPostResponse(post.getId(), post.getCategory(), post.getTitle(), post.getBody(),
                post.getSourceName(), post.getSourceUrl(), post.getOldPrice(), post.getNewPrice(), post.getCurrency(),
                post.getEndsAt(), post.expired(Instant.now()), post.getStatus(), post.getUpvoteCount(),
                post.getDownvoteCount(), post.getCommentCount(), vote == DealVoteDirection.UP, vote,
                viewer.equals(post.getAuthorId()), post.getVersion(),
                post.getCreatedAt(), post.getUpdatedAt(), image);
    }

    public DealCommentResponse toResponse(HardwareDealComment comment, UUID viewer, List<DealCommentResponse> replies) {
        boolean visible = comment.getStatus() == DealContentStatus.VISIBLE;
        return new DealCommentResponse(comment.getId(), comment.getParentId(), visible ? comment.getAuthorId() : null,
                visible ? comment.getBody() : null, !visible, visible && viewer.equals(comment.getAuthorId()),
                comment.getVersion(), comment.getCreatedAt(), replies);
    }

    public DealReportResponse toResponse(HardwareDealReport report) {
        return new DealReportResponse(report.getId(), report.getReason(), report.getStatus(), report.getCreatedAt());
    }
}
