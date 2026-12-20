package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.CreateReportRequest;
import com.ltz.content.api.dto.response.ReportResponse;
import com.ltz.content.application.port.ContentReportPort;
import com.ltz.content.application.port.ContentReportPort.NewReport;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.port.DomainEventPublisher;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentComment;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;
import com.ltz.content.domain.exception.AlreadyReportedException;
import com.ltz.content.domain.exception.CommentNotFoundException;
import com.ltz.content.domain.exception.InteractionNotAllowedException;
import com.ltz.content.domain.exception.OwnContentReportException;
import com.ltz.content.domain.exception.TooManyReportsException;
import com.ltz.content.infrastructure.persistence.repository.ContentCommentRepository;

/**
 * Haber ve haber yorumu raporu. Kullanıcı yalnız yayımlanmış bir haberi ya da o haberdeki görünür bir yorumu raporlar; kendi
 * içeriğini raporlayamaz (422), aynı hedefi ikinci kez raporlayamaz (409) ve saatte en çok {@value #HOURLY_LIMIT} rapor
 * gönderir (429). Rapor aynı transaction'da {@code ContentReported} olayı olarak outbox'a yazılır ve admin-service
 * moderasyon kuyruğuna gider; karar {@code ModerationActionTaken} ile geri gelir ({@link InboundEventService}).
 */
@Service
public class ContentReportService {

	public static final String EVENT_CONTENT_REPORTED = "ContentReported";
	static final String AGGREGATE_REPORT = "REPORT";
	static final int HOURLY_LIMIT = 20;

	private final ContentAccess contentAccess;
	private final ContentCommentRepository commentRepository;
	private final ContentReportPort reports;
	private final DomainEventPublisher eventPublisher;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentReportService(ContentAccess contentAccess, ContentCommentRepository commentRepository,
			ContentReportPort reports, DomainEventPublisher eventPublisher, CurrentUserPort currentUser, Clock clock) {
		this.contentAccess = contentAccess;
		this.commentRepository = commentRepository;
		this.reports = reports;
		this.eventPublisher = eventPublisher;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	@Transactional
	public ReportResponse reportContent(UUID contentId, CreateReportRequest request) {
		UUID reporterId = currentUser.requireUserId();
		Content content = loadPublished(contentId, reporterId);
		if (content.isOwnedBy(reporterId)) {
			throw new OwnContentReportException();
		}
		return save(ReportTargetType.NEWS, contentId, contentId, content.getAuthorId(), reporterId, request);
	}

	@Transactional
	public ReportResponse reportComment(UUID contentId, UUID commentId, CreateReportRequest request) {
		UUID reporterId = currentUser.requireUserId();
		loadPublished(contentId, reporterId);
		ContentComment comment = commentRepository.findByIdAndContentId(commentId, contentId)
				.filter(ContentComment::isVisible)
				.orElseThrow(CommentNotFoundException::new);
		if (comment.isOwnedBy(reporterId)) {
			throw new OwnContentReportException();
		}
		return save(ReportTargetType.NEWS_COMMENT, commentId, contentId, comment.getAuthorId(), reporterId, request);
	}

	private Content loadPublished(UUID contentId, UUID reporterId) {
		Content content = contentAccess.loadViewable(contentId, reporterId);
		if (!content.isPublished()) {
			throw new InteractionNotAllowedException();
		}
		return content;
	}

	private ReportResponse save(ReportTargetType targetType, UUID targetId, UUID contentId, UUID targetAuthorId,
			UUID reporterId, CreateReportRequest request) {
		Instant now = Instant.now(clock);
		reports.lockReporter(reporterId);
		if (reports.countSince(reporterId, now.minus(Duration.ofHours(1))) >= HOURLY_LIMIT) {
			throw new TooManyReportsException();
		}
		NewReport report = new NewReport(UUID.randomUUID(), targetType, targetId, contentId, reporterId, targetAuthorId,
				request.reason(), cleanDetail(request.detail()), now);
		if (!reports.insert(report)) {
			throw new AlreadyReportedException();
		}
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("reportId", report.id());
		payload.put("targetType", targetType.name());
		payload.put("targetId", targetId);
		payload.put("contentId", contentId);
		payload.put("targetAuthorId", targetAuthorId);
		payload.put("reporterId", reporterId);
		payload.put("reason", request.reason().name());
		payload.put("detail", report.detail());
		payload.put("reportedAt", now.toString());
		eventPublisher.publish(AGGREGATE_REPORT, report.id(), EVENT_CONTENT_REPORTED, payload);
		return new ReportResponse(report.id(), targetType, targetId, contentId, request.reason(), ReportStatus.OPEN, now);
	}

	private static String cleanDetail(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		return raw.strip();
	}
}
