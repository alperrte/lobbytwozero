package com.ltz.hardware.application.service;

import com.ltz.hardware.api.dto.response.HardwareDealModerationDetailResponse;
import com.ltz.hardware.application.mapper.HardwareDealMapper;
import com.ltz.hardware.application.port.HardwareReviewModerationAccess;
import com.ltz.hardware.domain.exception.HardwareNotFoundException;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealJdbcRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealPostRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareDealReportRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Moderatörün kampanya gönderisini ve raporlarını incelemesi; gizlenen ve silinen gönderi de döner. */
@Service
@RequiredArgsConstructor
public class HardwareDealModerationService {
    private final HardwareDealPostRepository posts;
    private final HardwareDealReportRepository reports;
    private final HardwareDealJdbcRepository jdbc;
    private final HardwareReviewModerationAccess access;
    private final HardwareDealMapper mapper;

    /** Yalnız gönderinin kendi raporları listelenir; yorum raporları dahil değildir. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HardwareDealModerationDetailResponse detail(UUID postId, int page, int size) {
        access.requireModeratorId();
        var post = posts.findById(postId).orElseThrow(HardwareNotFoundException::new);
        var rows = reports.findAllByPostIdAndCommentIdIsNull(postId,
                PageRequest.of(page, size, Sort.by("createdAt", "id")));
        return mapper.toModerationDetail(post, jdbc.imagesAmong(List.of(postId)).get(postId), rows);
    }
}
