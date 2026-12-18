package com.ltz.community.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.community.api.dto.request.AdminForumListRequest;
import com.ltz.community.api.dto.request.AdminReportQueueRequest;
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminForumPageResponse;
import com.ltz.community.api.dto.response.AdminModerationEntryResponse;
import com.ltz.community.api.dto.response.AdminReportGroupResponse;
import com.ltz.community.api.dto.response.AdminReportQueueResponse;
import com.ltz.community.api.dto.response.AdminReportResponse;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Comment;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.ModerationAuditEntry;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.ModerationAction;
import com.ltz.community.domain.enums.ModerationTargetType;
import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportStatus;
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
 * (yetki sunucu tarafında, her çağrıda denetlenir). İçerik moderasyonu mevcut {@link ModerationService} kurallarıyla
 * uygulanır (gizle/geri aç/kaldır/raporu reddet; açık raporlar kapanır). Her işlem zorunlu gerekçeyle aynı transaction
 * içinde değiştirilemez denetim kaydına yazılır. Yanıtlar raporlayanların ve işlemi yapan moderatörün kimliğini taşımaz.
 */
@Service
public class CommunityAdminService {

	static final int DEFAULT_PAGE_SIZE = 20;
	static final int PREVIEW_MAX_CODE_POINTS = 160;

	private final ReportRepository reportRepository;
	private final PostRepository postRepository;
	private final CommentRepository commentRepository;
	private final ForumRepository forumRepository;
	private final ModerationAuditRepository auditRepository;
	private final ModerationService moderationService;
	private final ForumViewAssembler forumViews;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public CommunityAdminService(ReportRepository reportRepository, PostRepository postRepository,
			CommentRepository commentRepository, ForumRepository forumRepository, ModerationAuditRepository auditRepository,
			ModerationService moderationService, ForumViewAssembler forumViews, CurrentUserPort currentUser, Clock clock) {
		this.reportRepository = reportRepository;
		this.postRepository = postRepository;
		this.commentRepository = commentRepository;
		this.forumRepository = forumRepository;
		this.auditRepository = auditRepository;
		this.moderationService = moderationService;
		this.forumViews = forumViews;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** Moderasyon kuyruğu: raporlar içerik bazında gruplanır, en son raporlanan önce. */
	@Transactional(readOnly = true)
	public AdminReportQueueResponse reportQueue(AdminReportQueueRequest request) {
		requireModerator();
		ReportStatus status = request.status() == null ? ReportStatus.OPEN : request.status();
		int page = request.page() == null ? 0 : request.page();
		int size = request.size() == null ? DEFAULT_PAGE_SIZE : request.size();
		EnumSet<ReportTarget> types = request.targetType() == null ? EnumSet.allOf(ReportTarget.class)
				: EnumSet.of(request.targetType());
		Slice<ReportRepository.ReportGroup> groups = reportRepository.findGroups(status, types, PageRequest.of(page, size));
		List<UUID> targetIds = groups.stream().map(ReportRepository.ReportGroup::getTargetId).toList();
		if (targetIds.isEmpty()) {
			return new AdminReportQueueResponse(List.of(), page, false);
		}
		Map<UUID, Post> posts = postRepository.findAllById(idsOf(groups, ReportTarget.POST)).stream()
				.collect(Collectors.toMap(Post::getId, Function.identity()));
		Map<UUID, Comment> comments = commentRepository.findAllById(idsOf(groups, ReportTarget.COMMENT)).stream()
				.collect(Collectors.toMap(Comment::getId, Function.identity()));
		Map<UUID, Map<ReportReason, Long>> reasons = new HashMap<>();
		for (ReportRepository.ReasonCount count : reportRepository.countReasons(status, targetIds)) {
			reasons.computeIfAbsent(count.getTargetId(), id -> new EnumMap<>(ReportReason.class))
					.put(count.getReason(), count.getTotal());
		}
		List<AdminReportGroupResponse> items = new ArrayList<>();
		for (ReportRepository.ReportGroup group : groups) {
			Snapshot target = group.getTargetType() == ReportTarget.POST
					? Snapshot.of(posts.get(group.getTargetId()))
					: Snapshot.of(comments.get(group.getTargetId()));
			items.add(new AdminReportGroupResponse(group.getTargetType(), group.getTargetId(), target.postId(),
					target.authorId(), target.status(), preview(target.visibleText()), group.getReportCount(),
					reasons.getOrDefault(group.getTargetId(), Map.of()), group.getFirstReportedAt(),
					group.getLastReportedAt()));
		}
		return new AdminReportQueueResponse(items, page, groups.hasNext());
	}

	/** Moderatörün içerik görünümü: içerik (gizli olsa da), raporları ve moderasyon geçmişi. */
	@Transactional(readOnly = true)
	public AdminTargetResponse target(ReportTarget targetType, UUID targetId) {
		requireModerator();
		return view(targetType, targetId);
	}

	/**
	 * Moderasyon işlemi uygular. İşlem içeriğin güncel durumuna uymuyorsa (zaten gizli içeriği gizlemek, gizli olmayanı
	 * geri açmak, silinmişi kaldırmak, açık raporu olmayan içerikte raporu reddetmek) 409 döner ve hiçbir şey yazılmaz.
	 */
	@Transactional
	public AdminTargetResponse moderate(ReportTarget targetType, UUID targetId, ModerationActionRequest request) {
		UUID actorId = currentUser.requireUserId();
		requireModerator();
		String status = targetType == ReportTarget.POST
				? postRepository.findByIdForUpdate(targetId).orElseThrow(PostNotFoundException::new).getStatus().name()
				: commentRepository.findById(targetId).orElseThrow(CommentNotFoundException::new).getStatus().name();
		if (!applicable(request.action(), status, targetType, targetId)) {
			throw new ModerationNotApplicableException();
		}
		moderationService.apply(targetType, targetId, request.action(), null);
		auditRepository.save(ModerationAuditEntry.record(actorId, ModerationTargetType.valueOf(targetType.name()),
				targetId, request.action(), request.reason().strip(), Instant.now(clock)));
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
		auditRepository.save(ModerationAuditEntry.record(actorId, ModerationTargetType.FORUM, forumId, request.action(),
				request.reason().strip(), now));
		return forumViews.assemble(saved, actorId);
	}

	private boolean applicable(ModerationAction action, String status, ReportTarget targetType, UUID targetId) {
		return switch (action) {
			case HIDE -> "VISIBLE".equals(status);
			case RESTORE -> "HIDDEN".equals(status);
			case REMOVE -> !"DELETED".equals(status);
			case DISMISS -> reportRepository.existsByTargetTypeAndTargetIdAndStatus(targetType, targetId, ReportStatus.OPEN);
		};
	}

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

	private static List<UUID> idsOf(Slice<ReportRepository.ReportGroup> groups, ReportTarget type) {
		return groups.stream().filter(group -> group.getTargetType() == type)
				.map(ReportRepository.ReportGroup::getTargetId).toList();
	}

	/** Kısa önizleme; kod noktası sınırında kesilir (vekil çiftleri bölünmez). */
	static String preview(String text) {
		if (text == null) {
			return null;
		}
		String flat = text.strip().replaceAll("\\s+", " ");
		if (flat.codePointCount(0, flat.length()) <= PREVIEW_MAX_CODE_POINTS) {
			return flat;
		}
		return flat.substring(0, flat.offsetByCodePoints(0, PREVIEW_MAX_CODE_POINTS)) + "…";
	}

	private void requireModerator() {
		if (!currentUser.hasModeratorRole()) {
			throw new ModeratorRequiredException();
		}
	}

	/** Gönderi ya da yorumun moderatöre gösterilen ortak görünümü; silinmiş içeriğin metni taşınmaz. */
	private record Snapshot(UUID postId, UUID parentCommentId, UUID authorId, String status, String title, String body,
			Instant createdAt, Instant updatedAt) {

		static final Snapshot MISSING = new Snapshot(null, null, null, null, null, null, null, null);

		static Snapshot of(Post post) {
			return post == null ? MISSING
					: new Snapshot(post.getId(), null, post.getAuthorId(), post.getStatus().name(), post.getTitle(),
							post.getBody(), post.getCreatedAt(), post.getUpdatedAt());
		}

		static Snapshot of(Comment comment) {
			return comment == null ? MISSING
					: new Snapshot(comment.getPostId(), comment.getParentCommentId(), comment.getAuthorId(),
							comment.getStatus().name(), null, comment.getBody(), comment.getCreatedAt(),
							comment.getUpdatedAt());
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
