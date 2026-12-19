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
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.api.dto.response.ForumResponse;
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

/**
 * Yönetim paneli Community bölümünü gerçek PostgreSQL üzerinde çalıştırır: yetki, içerik görünümü, forum yönetimi ve
 * forum denetim kaydı. Rapor kararları Admin Service'tedir ({@code ModerationActionTaken}, InboundEventService testleri).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ CommunityAdminService.class, ForumMapper.class, ForumViewAssembler.class, ClockConfig.class })
class CommunityAdminServiceIntegrationTest extends PostgreSqlIntegrationTest {

	private static final Instant NOW = Instant.parse("2026-10-21T10:00:00Z");
	private static final UUID MODERATOR = UUID.randomUUID();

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

		assertThatThrownBy(() -> admin.target(ReportTarget.POST, id)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.forums(allForums)).isInstanceOf(ModeratorRequiredException.class);
		assertThatThrownBy(() -> admin.moderateForum(id, hide)).isInstanceOf(ModeratorRequiredException.class);
	}

	@Test
	void aModeratorSeesAHiddenPostWithItsReports() {
		Post post = post("rahatsız edici");
		report(ReportTarget.POST, post.getId(), post.getAuthorId(), ReportReason.HARASSMENT, NOW);
		post.hide(NOW.plusSeconds(1));
		postRepository.saveAndFlush(post);

		AdminTargetResponse view = admin.target(ReportTarget.POST, post.getId());

		assertThat(view.status()).isEqualTo("HIDDEN");
		assertThat(view.body()).isEqualTo("rahatsız edici");
		assertThat(view.postId()).isEqualTo(post.getId());
		assertThat(view.reports()).singleElement().satisfies(report -> {
			assertThat(report.reason()).isEqualTo(ReportReason.HARASSMENT);
			assertThat(report.status()).isEqualTo(ReportStatus.OPEN);
		});
		assertThat(view.history()).isEmpty();
	}

	@Test
	void aCommentTargetCarriesItsPostSoTheModeratorCanOpenIt() {
		Post post = post("gönderi");
		Comment comment = comment(post, "tartışmalı");
		report(ReportTarget.COMMENT, comment.getId(), comment.getAuthorId(), ReportReason.OTHER, NOW);

		AdminTargetResponse view = admin.target(ReportTarget.COMMENT, comment.getId());

		assertThat(view.targetType()).isEqualTo(ReportTarget.COMMENT);
		assertThat(view.postId()).isEqualTo(post.getId());
		assertThat(view.parentCommentId()).isNull();
		assertThat(view.authorId()).isEqualTo(comment.getAuthorId());
		assertThat(view.status()).isEqualTo("VISIBLE");
		assertThat(view.title()).isNull();
		assertThat(view.body()).isEqualTo("tartışmalı");
		assertThat(view.reports()).hasSize(1);
	}

	@Test
	void deletedContentIsShownWithoutItsText() {
		Post post = post("silinecek");
		post.markDeleted(NOW.plusSeconds(1));
		postRepository.saveAndFlush(post);

		AdminTargetResponse view = admin.target(ReportTarget.POST, post.getId());

		assertThat(view.status()).isEqualTo("DELETED");
		assertThat(view.body()).isNull();
		assertThat(view.title()).isNull();
	}

	@Test
	void unknownTargetsAreNotFound() {
		UUID unknown = UUID.randomUUID();
		ModerationActionRequest hide = act(ModerationAction.HIDE);

		assertThatThrownBy(() -> admin.target(ReportTarget.POST, unknown)).isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> admin.target(ReportTarget.COMMENT, unknown)).isInstanceOf(CommentNotFoundException.class);
		assertThatThrownBy(() -> admin.moderateForum(unknown, hide)).isInstanceOf(ForumNotFoundException.class);
	}

	@Test
	void forumsCanBeListedWithHiddenOnesAndHiddenOrRestoredWithAudit() {
		Forum forum = forumRepository.saveAndFlush(Forum.open(MODERATOR, null, "genel-" + UUID.randomUUID().toString()
				.substring(0, 8), "Genel", null, NOW));
		UUID forumId = forum.getId();
		ModerationActionRequest remove = act(ModerationAction.REMOVE);
		ModerationActionRequest hide = act(ModerationAction.HIDE);

		assertThat(admin.moderateForum(forumId, hide).status()).isEqualTo(ForumStatus.HIDDEN);
		assertThat(admin.forums(new AdminForumListRequest(ForumStatus.HIDDEN, null, null)).items())
				.extracting(ForumResponse::id).contains(forumId);
		assertThatThrownBy(() -> admin.moderateForum(forumId, hide)).isInstanceOf(ModerationNotApplicableException.class);
		assertThatThrownBy(() -> admin.moderateForum(forumId, remove)).isInstanceOf(ModerationNotApplicableException.class);
		assertThat(admin.moderateForum(forumId, act(ModerationAction.RESTORE)).status()).isEqualTo(ForumStatus.VISIBLE);
		assertThat(admin.forums(new AdminForumListRequest(null, 0, 50)).items()).extracting(ForumResponse::id)
				.contains(forumId);
		assertThat(auditRows(forumId)).isEqualTo(2);
	}

}
