package com.ltz.hardware.application.mapper;

import com.ltz.hardware.api.dto.response.DealCommentResponse;
import com.ltz.hardware.api.dto.response.DealImageInfo;
import com.ltz.hardware.api.dto.response.DealPostResponse;
import com.ltz.hardware.api.dto.response.DealReportResponse;
import com.ltz.hardware.api.dto.response.HardwareDealModerationDetailResponse;
import com.ltz.hardware.api.dto.response.HardwareModerationReportResponse;
import com.ltz.hardware.domain.entity.HardwareDealComment;
import com.ltz.hardware.domain.entity.HardwareDealPost;
import com.ltz.hardware.domain.entity.HardwareDealReport;
import com.ltz.hardware.domain.enums.DealContentStatus;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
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

    /** Moderatör görünümü: yazar ve raporlayan kimlikleri dahil. */
    public HardwareDealModerationDetailResponse toModerationDetail(HardwareDealPost post, DealImageInfo image,
            Page<HardwareDealReport> reports) {
        return new HardwareDealModerationDetailResponse(post.getId(), post.getCategory(), post.getTitle(),
                post.getBody(), post.getSourceName(), post.getSourceUrl(), post.getOldPrice(), post.getNewPrice(),
                post.getCurrency(), post.getEndsAt(), post.getStatus(), post.getAuthorId(), image,
                post.getCreatedAt(), post.getUpdatedAt(), post.getVersion(),
                reports.stream().map(report -> new HardwareModerationReportResponse(report.getId(),
                        report.getReporterId(), report.getReason().name(), report.getDetails(),
                        report.getStatus().name(), report.getCreatedAt())).toList(),
                reports.getNumber(), reports.getSize(), reports.getTotalElements(), reports.getTotalPages());
    }

    public DealReportResponse toResponse(HardwareDealReport report) {
        return new DealReportResponse(report.getId(), report.getReason(), report.getStatus(), report.getCreatedAt());
    }
}
