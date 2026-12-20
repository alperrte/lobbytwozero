package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.request.AdminForumListRequest;
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminForumPageResponse;
import com.ltz.community.api.dto.response.AdminModerationEntryResponse;
import com.ltz.community.api.dto.response.AdminReportResponse;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Comment;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.ModerationAuditEntry;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.ModerationTargetType;
import com.ltz.community.domain.enums.ReportTarget;
import com.ltz.community.domain.exception.CommentNotFoundException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ModerationNotApplicableException;
import com.ltz.community.domain.exception.ModeratorRequiredException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.CommentRepository;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.ModerationAuditRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;
import com.ltz.community.infrastructure.persistence.repository.ReportRepository;

/**
 * Ortak yönetim panelinin Community bölümü (COM-16/COM-17/COM-19). Yalnız MODERATOR veya ADMIN rolü kullanabilir
 * (yetki sunucu tarafında, her çağrıda denetlenir). Rapor kararları Admin Service'te verilir ve
 * {@link ModerationService} ile uygulanır; burada raporlanan içeriğin moderatör görünümü ve forum yönetimi vardır. Forum
 * işlemi zorunlu gerekçeyle aynı transaction içinde değiştirilemez denetim kaydına yazılır. Yanıtlar raporlayanların ve
 * işlemi yapan moderatörün kimliğini taşımaz.
 */
@Service
public class CommunityAdminService {

	static final int DEFAULT_PAGE_SIZE = 20;

	private final ReportRepository reportRepository;
	private final PostRepository postRepository;
	private final CommentRepository commentRepository;
	private final ForumRepository forumRepository;
	private final ModerationAuditRepository auditRepository;
	private final ForumViewAssembler forumViews;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public CommunityAdminService(ReportRepository reportRepository, PostRepository postRepository,
			CommentRepository commentRepository, ForumRepository forumRepository, ModerationAuditRepository auditRepository,
			ForumViewAssembler forumViews, CurrentUserPort currentUser, Clock clock) {
		this.reportRepository = reportRepository;
		this.postRepository = postRepository;
		this.commentRepository = commentRepository;
		this.forumRepository = forumRepository;
		this.auditRepository = auditRepository;
		this.forumViews = forumViews;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** Moderatörün içerik görünümü: içerik (gizli olsa da), raporları ve moderasyon geçmişi. */
	@Transactional(readOnly = true)
	public AdminTargetResponse target(ReportTarget targetType, UUID targetId) {
		requireModerator();
		return view(targetType, targetId);
	}

	/** Yönetim paneli forum listesi; gizli forumlar dahil. */
	@Transactional(readOnly = true)
	public AdminForumPageResponse forums(AdminForumListRequest request) {
		requireModerator();
		int page = request.page() == null ? 0 : request.page();
		int size = request.size() == null ? DEFAULT_PAGE_SIZE : request.size();
		EnumSet<ForumStatus> statuses = request.status() == null ? EnumSet.allOf(ForumStatus.class)
				: EnumSet.of(request.status());
		Slice<Forum> forums = forumRepository.findByStatusInOrderByCreatedAtDescIdDesc(statuses,
				PageRequest.of(page, size));
		UUID viewerId = currentUser.findUserId().orElse(null);
		return new AdminForumPageResponse(forumViews.assemble(forums.getContent(), viewerId), page,
				forums.hasNext());
	}

	/** Forumu gizler (HIDE) ya da yeniden açar (RESTORE); gerekçe denetim kaydına yazılır. Diğer işlemler 409'dur. */
	@Transactional
	public ForumResponse moderateForum(UUID forumId, ModerationActionRequest request) {
		UUID actorId = currentUser.requireUserId();
		requireModerator();
		Forum forum = forumRepository.findById(forumId).orElseThrow(ForumNotFoundException::new);
		ForumStatus next = switch (request.action()) {
			case HIDE -> forum.isVisible() ? ForumStatus.HIDDEN : null;
			case RESTORE -> forum.isVisible() ? null : ForumStatus.VISIBLE;
			case REMOVE, DISMISS -> null;
		};
		if (next == null) {
			throw new ModerationNotApplicableException();
		}
		Instant now = Instant.now(clock);
		forum.update(null, null, next, now);
		Forum saved = forumRepository.save(forum);
		auditRepository.save(ModerationAuditEntry.of(actorId, ModerationTargetType.FORUM, forumId, request.action(),
				request.reason().strip(), now));
		return forumViews.assemble(saved, actorId);
	}

	/**
	 * İçeriği (VISIBLE olmasa da) okur; en çok 100 rapor (gerekçe ve durum, raporlayan kimliği olmadan) ve en çok 50
	 * moderasyon geçmişi kaydı ekler. İçerik yoksa 404.
	 */
	private AdminTargetResponse view(ReportTarget targetType, UUID targetId) {
		Snapshot target = targetType == ReportTarget.POST
				? Snapshot.of(postRepository.findById(targetId).orElseThrow(PostNotFoundException::new))
				: Snapshot.of(commentRepository.findById(targetId).orElseThrow(CommentNotFoundException::new));
		List<AdminReportResponse> reports = reportRepository
				.findTop100ByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId).stream()
				.map(report -> new AdminReportResponse(report.getId(), report.getReason(), report.getDetail(),
						report.getStatus(), report.getCreatedAt()))
				.toList();
		List<AdminModerationEntryResponse> history = auditRepository
				.findTop50ByTargetTypeAndTargetIdOrderByCreatedAtDesc(ModerationTargetType.valueOf(targetType.name()),
						targetId)
				.stream().map(entry -> new AdminModerationEntryResponse(entry.getAction(), entry.getReason(),
						entry.getCreatedAt()))
				.toList();
		return new AdminTargetResponse(targetType, targetId, target.postId(), target.parentCommentId(),
				target.authorId(), target.status(), target.visibleTitle(), target.visibleText(), target.createdAt(),
				target.updatedAt(), reports, history);
	}

	/** Çağıran MODERATOR ya da ADMIN değilse 403 ({@link ModeratorRequiredException}). */
	private void requireModerator() {
		if (!currentUser.hasModeratorRole()) {
			throw new ModeratorRequiredException();
		}
	}

	/** Gönderi ya da yorumun moderatöre gösterilen ortak görünümü; silinmiş içeriğin metni taşınmaz. */
	private record Snapshot(UUID postId, UUID parentCommentId, UUID authorId, String status, String title, String body,
			Instant createdAt, Instant updatedAt) {

		static Snapshot of(Post post) {
			return new Snapshot(post.getId(), null, post.getAuthorId(), post.getStatus().name(), post.getTitle(),
					post.getBody(), post.getCreatedAt(), post.getUpdatedAt());
		}

		static Snapshot of(Comment comment) {
			return new Snapshot(comment.getPostId(), comment.getParentCommentId(), comment.getAuthorId(),
					comment.getStatus().name(), null, comment.getBody(), comment.getCreatedAt(), comment.getUpdatedAt());
		}

		boolean deleted() {
			return "DELETED".equals(status);
		}

		String visibleText() {
			return deleted() ? null : body;
		}

		String visibleTitle() {
			return deleted() ? null : title;
		}
	}
}
