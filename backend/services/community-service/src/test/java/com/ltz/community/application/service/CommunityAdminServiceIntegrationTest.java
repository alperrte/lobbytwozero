package com.ltz.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.ltz.community.api.dto.request.AdminForumListRequest;
import com.ltz.community.api.dto.request.AdminReportQueueRequest;
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminReportGroupResponse;
import com.ltz.community.api.dto.response.AdminReportQueueResponse;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.application.mapper.ForumMapper;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Comment;
import com.ltz.community.domain.entity.Forum;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.entity.Report;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.ModerationAction;
import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportStatus;
import com.ltz.community.domain.enums.ReportTarget;
import com.ltz.community.domain.exception.CommentNotFoundException;
import com.ltz.community.domain.exception.ForumNotFoundException;
import com.ltz.community.domain.exception.ModerationNotApplicableException;
import com.ltz.community.domain.exception.ModeratorRequiredException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.config.ClockConfig;
import com.ltz.community.infrastructure.persistence.PostgreSqlIntegrationTest;
import com.ltz.community.infrastructure.persistence.repository.CommentRepository;
import com.ltz.community.infrastructure.persistence.repository.ForumRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;
import com.ltz.community.infrastructure.persistence.repository.ReportRepository;

import jakarta.persistence.EntityManager;

/** Yönetim paneli Community bölümünü gerçek PostgreSQL üzerinde çalıştırır: yetki, kuyruk, moderasyon ve denetim kaydı. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ CommunityAdminService.class, ModerationService.class, ForumMapper.class, ForumViewAssembler.class, ClockConfig.class })
class CommunityAdminServiceIntegrationTest extends PostgreSqlIntegrationTest {

	private static final Instant NOW = Instant.parse("2026-10-21T10:00:00Z");
	private static final UUID MODERATOR = UUID.randomUUID();
	private static final AdminReportQueueRequest OPEN_QUEUE = new AdminReportQueueRequest(null, null, null, null);

	@MockitoBean
	private CurrentUserPort currentUser;

	@Autowired
	private CommunityAdminService admin;

	@Autowired
	private PostRepository postRepository;

	@Autowired
	private CommentRepository commentRepository;

	@Autowired
	private ReportRepository reportRepository;

	@Autowired
	private ForumRepository forumRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	@BeforeEach
	void actAsModerator() {
		when(currentUser.requireUserId()).thenReturn(MODERATOR);
		when(currentUser.hasModeratorRole()).thenReturn(true);
	}

	private Post post(String body) {
		return postRepository.saveAndFlush(Post.publish(UUID.randomUUID(), body, NOW));
	}

	private Comment comment(Post post, String body) {
		return commentRepository.saveAndFlush(Comment.write(post.getId(), UUID.randomUUID(), null, body, NOW));
	}

	private void report(ReportTarget type, UUID targetId, UUID authorId, ReportReason reason, Instant at) {
		reportRepository.saveAndFlush(Report.open(type, targetId, authorId, UUID.randomUUID(), reason, "ayrıntı", at));
	}

	private static ModerationActionRequest act(ModerationAction action) {
		return new ModerationActionRequest(action, "  kurallara aykırı  ");
	}

	private int auditRows(UUID targetId) {
		return jdbcTemplate.queryForObject("select count(*) from community_moderation_actions where target_id = ?",
				Integer.class, targetId);
	}

	@Test
	void everyOperationRequiresTheModeratorRole() {
		when(currentUser.hasModeratorRole()).thenReturn(false);
		UUID id = UUID.randomUUID();
		ModerationActionRequest hide = act(ModerationAction.HIDE);
		AdminForumListRequest allForums = new AdminForumListRequest(null, null, null);

		assertThatThrownBy(() -> admin.reportQueue(OPEN_QUEUE)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.target(ReportTarget.POST, id)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.moderate(ReportTarget.POST, id, hide)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.forums(allForums)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.moderateForum(id, hide)).isInstanceOf(ModeratorRequiredException.class);
	}

	@Test
	void queueGroupsOpenReportsPerTargetWithReasonsAndPreviewNewestFirst() {
		Post older = post("eski gönderi");
		Post newer = post("x".repeat(400));
		Comment comment = comment(older, "kaba yorum");
		report(ReportTarget.POST, older.getId(), older.getAuthorId(), ReportReason.SPAM, NOW);
		report(ReportTarget.POST, older.getId(), older.getAuthorId(), ReportReason.SPAM, NOW.plusSeconds(1));
		report(ReportTarget.POST, older.getId(), older.getAuthorId(), ReportReason.HARASSMENT, NOW.plusSeconds(2));
		report(ReportTarget.POST, newer.getId(), newer.getAuthorId(), ReportReason.OTHER, NOW.plusSeconds(10));
		report(ReportTarget.COMMENT, comment.getId(), comment.getAuthorId(), ReportReason.HATE_SPEECH, NOW.plusSeconds(5));

		AdminReportQueueResponse queue = admin.reportQueue(OPEN_QUEUE);

		assertThat(queue.items()).extracting(AdminReportGroupResponse::targetId)
				.containsExactly(newer.getId(), comment.getId(), older.getId());
		AdminReportGroupResponse olderGroup = queue.items().get(2);
		assertThat(olderGroup.reportCount()).isEqualTo(3);
		assertThat(olderGroup.reasons()).containsEntry(ReportReason.SPAM, 2L).containsEntry(ReportReason.HARASSMENT, 1L);
		assertThat(olderGroup.targetStatus()).isEqualTo("VISIBLE");
		assertThat(olderGroup.preview()).isEqualTo("eski gönderi");
		assertThat(queue.items().getFirst().preview()).hasSize(161).endsWith("…");
		AdminReportGroupResponse commentGroup = queue.items().get(1);
		assertThat(commentGroup.postId()).isEqualTo(older.getId());
		assertThat(commentGroup.authorId()).isEqualTo(comment.getAuthorId());
		assertThat(queue.hasMore()).isFalse();

		AdminReportQueueResponse commentsOnly = admin.reportQueue(
				new AdminReportQueueRequest(ReportStatus.OPEN, ReportTarget.COMMENT, 0, 1));
		assertThat(commentsOnly.items()).extracting(AdminReportGroupResponse::targetId).containsExactly(comment.getId());
		AdminReportQueueResponse firstPage = admin.reportQueue(new AdminReportQueueRequest(null, null, 0, 2));
		assertThat(firstPage.items()).hasSize(2);
		assertThat(firstPage.hasMore()).isTrue();
	}

	@Test
	void hidingAPostClosesItsReportsWritesTheAuditAndKeepsTheContentVisibleToModerators() {
		Post post = post("rahatsız edici");
		report(ReportTarget.POST, post.getId(), post.getAuthorId(), ReportReason.HARASSMENT, NOW);

		AdminTargetResponse hidden = admin.moderate(ReportTarget.POST, post.getId(), act(ModerationAction.HIDE));

		assertThat(hidden.status()).isEqualTo("HIDDEN");
		assertThat(hidden.body()).isEqualTo("rahatsız edici");
		assertThat(hidden.reports()).singleElement().extracting(report -> report.status()).isEqualTo(ReportStatus.RESOLVED);
		assertThat(hidden.history()).singleElement().satisfies(entry -> {
			assertThat(entry.action()).isEqualTo(ModerationAction.HIDE);
			assertThat(entry.reason()).isEqualTo("kurallara aykırı");
		});
		assertThat(jdbcTemplate.queryForObject(
				"select actor_id from community_moderation_actions where target_id = ?", UUID.class, post.getId()))
				.isEqualTo(MODERATOR);
		assertThat(admin.reportQueue(OPEN_QUEUE).items()).isEmpty();
		assertThat(admin.reportQueue(new AdminReportQueueRequest(ReportStatus.RESOLVED, null, null, null)).items())
				.extracting(AdminReportGroupResponse::targetStatus).containsExactly("HIDDEN");

		AdminTargetResponse restored = admin.moderate(ReportTarget.POST, post.getId(), act(ModerationAction.RESTORE));
		assertThat(restored.status()).isEqualTo("VISIBLE");
		assertThat(restored.history()).hasSize(2);
	}

	@Test
	void actionsThatDoNotFitTheCurrentStateAreRejectedWithoutAudit() {
		Post post = post("gönderi");
		UUID postId = post.getId();
		ModerationActionRequest restore = act(ModerationAction.RESTORE);
		ModerationActionRequest dismiss = act(ModerationAction.DISMISS);
		ModerationActionRequest hide = act(ModerationAction.HIDE);

		assertThatThrownBy(() -> admin.moderate(ReportTarget.POST, postId, restore))
				.isInstanceOf(ModerationNotApplicableException.class);
		assertThatThrownBy(() -> admin.moderate(ReportTarget.POST, postId, dismiss))
				.isInstanceOf(ModerationNotApplicableException.class);
		admin.moderate(ReportTarget.POST, postId, act(ModerationAction.REMOVE));
		assertThatThrownBy(() -> admin.moderate(ReportTarget.POST, postId, hide))
				.isInstanceOf(ModerationNotApplicableException.class);
		assertThatThrownBy(() -> admin.moderate(ReportTarget.POST, postId, act(ModerationAction.REMOVE)))
				.isInstanceOf(ModerationNotApplicableException.class);
		assertThat(auditRows(postId)).isEqualTo(1);
		// Silinmiş içeriğin metni moderatöre de gösterilmez.
		assertThat(admin.target(ReportTarget.POST, postId).body()).isNull();
	}

	@Test
	void dismissKeepsTheCommentAndClosesItsReports() {
		Post post = post("gönderi");
		Comment comment = comment(post, "tartışmalı");
		report(ReportTarget.COMMENT, comment.getId(), comment.getAuthorId(), ReportReason.OTHER, NOW);

		AdminTargetResponse view = admin.moderate(ReportTarget.COMMENT, comment.getId(), act(ModerationAction.DISMISS));

		assertThat(view.status()).isEqualTo("VISIBLE");
		assertThat(view.postId()).isEqualTo(post.getId());
		assertThat(view.reports()).singleElement().extracting(report -> report.status()).isEqualTo(ReportStatus.DISMISSED);
		assertThat(auditRows(comment.getId())).isEqualTo(1);
	}

	@Test
	void hidingACommentUpdatesThePostCounter() {
		Post post = post("gönderi");
		Comment comment = comment(post, "yorum");
		jdbcTemplate.update("update posts set comment_count = 1 where id = ?", post.getId());
		entityManager.clear();

		admin.moderate(ReportTarget.COMMENT, comment.getId(), act(ModerationAction.HIDE));
		entityManager.clear();

		assertThat(postRepository.findById(post.getId()).orElseThrow().getCommentCount()).isZero();
	}

	@Test
	void unknownTargetsAreNotFound() {
		UUID unknown = UUID.randomUUID();
		ModerationActionRequest hide = act(ModerationAction.HIDE);

		assertThatThrownBy(() -> admin.target(ReportTarget.POST, unknown)).isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> admin.target(ReportTarget.COMMENT, unknown)).isInstanceOf(CommentNotFoundException.class);
		assertThatThrownBy(() -> admin.moderate(ReportTarget.COMMENT, unknown, hide))
				.isInstanceOf(CommentNotFoundException.class);
		assertThatThrownBy(() -> admin.moderateForum(unknown, hide)).isInstanceOf(ForumNotFoundException.class);
	}

	@Test
	void forumsCanBeListedWithHiddenOnesAndHiddenOrRestoredWithAudit() {
		Forum forum = forumRepository.saveAndFlush(Forum.open(MODERATOR, null, "genel-" + UUID.randomUUID().toString()
				.substring(0, 8), "Genel", null, NOW));
		UUID forumId = forum.getId();
		ModerationActionRequest remove = act(ModerationAction.REMOVE);

		assertThat(admin.moderateForum(forumId, act(ModerationAction.HIDE)).status()).isEqualTo(ForumStatus.HIDDEN);
		assertThat(admin.forums(new AdminForumListRequest(ForumStatus.HIDDEN, null, null)).items())
				.extracting(item -> item.id()).contains(forumId);
		assertThatThrownBy(() -> admin.moderateForum(forumId, act(ModerationAction.HIDE)))
				.isInstanceOf(ModerationNotApplicableException.class);
		assertThatThrownBy(() -> admin.moderateForum(forumId, remove)).isInstanceOf(ModerationNotApplicableException.class);
		assertThat(admin.moderateForum(forumId, act(ModerationAction.RESTORE)).status()).isEqualTo(ForumStatus.VISIBLE);
		assertThat(admin.forums(new AdminForumListRequest(null, 0, 50)).items()).extracting(item -> item.id())
				.contains(forumId);
		assertThat(auditRows(forumId)).isEqualTo(2);
	}

	@Test
	void previewCutsOnCodePointBoundaries() {
		assertThat(CommunityAdminService.preview(null)).isNull();
		assertThat(CommunityAdminService.preview("  çok\n\nsatırlı   metin ")).isEqualTo("çok satırlı metin");
		String emoji = "😀".repeat(200);
		String preview = CommunityAdminService.preview(emoji);
		assertThat(preview.codePointCount(0, preview.length())).isEqualTo(161);
	}
}
