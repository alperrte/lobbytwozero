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

	/** Rapor sınırının kayan penceresi: {@link #HOURLY_LIMIT} bu süre içinde sayılır. */
	private static final Duration REPORT_LIMIT_WINDOW = Duration.ofHours(1);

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

	/**
	 * Yayımlanmış haberi raporlar.
	 *
	 * @throws OwnContentReportException kişi kendi haberini raporlarsa (422)
	 * @throws InteractionNotAllowedException haber yayımlanmamışsa (409)
	 * @throws AlreadyReportedException aynı kişi aynı haberi daha önce raporladıysa (409)
	 * @throws TooManyReportsException saatlik rapor sınırı dolmuşsa (429)
	 */
	@Transactional
	public ReportResponse reportContent(UUID contentId, CreateReportRequest request) {
		UUID reporterId = currentUser.requireUserId();
		Content content = loadPublished(contentId, reporterId);
		if (content.isOwnedBy(reporterId)) {
			throw new OwnContentReportException();
		}
		return save(ReportTargetType.NEWS, contentId, contentId, content.getAuthorId(), reporterId, request);
	}

	/**
	 * Yayımlanmış haberdeki görünür bir yorumu raporlar. Silinmiş ya da kaldırılmış yorum görünmez olduğundan bulunamaz
	 * (404) sayılır; böylece raporlanan şey, kullanıcının gördüğü şeydir.
	 *
	 * @throws CommentNotFoundException yorum o haberde yoksa ya da görünür değilse (404)
	 * @throws OwnContentReportException kişi kendi yorumunu raporlarsa (422)
	 */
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

	/** Haber çağıran için görünür ve yayımlanmış olmalıdır; taslak ve kaldırılmış içerik raporlanamaz. */
	private Content loadPublished(UUID contentId, UUID reporterId) {
		Content content = contentAccess.loadViewable(contentId, reporterId);
		if (!content.isPublished()) {
			throw new InteractionNotAllowedException();
		}
		return content;
	}

	/**
	 * Sınırı denetler, raporu yazar ve {@code ContentReported} olayını outbox'a bırakır. Aynı kişinin eşzamanlı raporları
	 * önce kilitlenerek sıraya sokulur; kilit olmadan iki istek de sayımı geçip saatlik sınırı aşabilirdi. Tekrar eden
	 * rapor, {@code insert}'ün {@code false} dönmesiyle yakalanır.
	 */
	private ReportResponse save(ReportTargetType targetType, UUID targetId, UUID contentId, UUID targetAuthorId,
			UUID reporterId, CreateReportRequest request) {
		Instant now = Instant.now(clock);
		reports.lockReporter(reporterId);
		if (reports.countSince(reporterId, now.minus(REPORT_LIMIT_WINDOW)) >= HOURLY_LIMIT) {
			throw new TooManyReportsException();
		}
		NewReport report = new NewReport(UUID.randomUUID(), targetType, targetId, contentId, reporterId, targetAuthorId,
				request.reason(), cleanDetail(request.detail()), now);
		if (!reports.insert(report)) {
			throw new AlreadyReportedException();
		}
		// Olay rapor satırıyla aynı transaction'da outbox'a yazılır: rapor geri alınırsa olay da yazılmamış olur.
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

	/** İsteğe bağlı açıklama: boş ya da yalnız boşluktan oluşuyorsa {@code null}, değilse kırpılmış metin. */
	private static String cleanDetail(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		return raw.strip();
	}
}
